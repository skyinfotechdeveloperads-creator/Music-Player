package com.musicplayre.audiocutter.utils

import android.animation.ValueAnimator
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.widget.ImageView
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import java.io.IOException
import java.util.concurrent.Executors

/** Loads song artwork in the background and keeps recent images in memory. */
class ArtworkLoader(context: Context) {

    private val resolver = context.applicationContext.contentResolver
    private val library = LibraryRepository(context)
    private val executor = Executors.newFixedThreadPool(3)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val missing = mutableSetOf<Long>()
    private val cache = object : LruCache<Long, Bitmap>(CACHE_SIZE_KB) {
        override fun sizeOf(key: Long, value: Bitmap) = value.byteCount / 1024
    }

    fun load(view: ImageView, songId: Long) {
        view.tag = songId
        val cached = cache.get(songId)
        if (view.background == null) view.setBackgroundResource(R.drawable.img_artwork_placeholder)
        if (!library.artworkEnabled || songId < 0) {
            view.setImageDrawable(null)
            return
        }
        if (cached != null) {
            view.setImageBitmap(cached)
            return
        }
        view.setImageDrawable(null)
        if (songId in missing || executor.isShutdown) return

        executor.execute {
            val bitmap = try {
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, songId)
                resolver.loadThumbnail(uri, Size(ART_SIZE, ART_SIZE), null)
            } catch (e: IOException) {
                null
            } catch (e: RuntimeException) {
                null
            }
            mainHandler.post {
                if (bitmap == null) {
                    missing += songId
                } else {
                    cache.put(songId, bitmap)
                    if (view.tag == songId) {
                        view.setImageBitmap(bitmap)
                        view.drawable?.let { drawable ->
                            ValueAnimator.ofInt(0, 255).apply {
                                duration = 220
                                addUpdateListener { drawable.alpha = it.animatedValue as Int }
                                start()
                            }
                        }
                    }
                }
            }
        }
    }

    /** Loads the first available artwork among the given songs. */
    fun loadFirst(view: ImageView, songIds: List<Long>, size: Int = ART_SIZE, onResult: ((Bitmap?) -> Unit)? = null) {
        val key = songIds.firstOrNull() ?: return
        view.tag = key
        val cacheKey = if (size == ART_SIZE) key else -key - 1
        if (!library.artworkEnabled || key < 0) {
            view.setImageDrawable(null)
            onResult?.invoke(null)
            return
        }
        val cached = cache.get(cacheKey)
        if (cached != null) {
            view.setImageBitmap(cached)
            onResult?.invoke(cached)
            return
        }
        view.setImageDrawable(null)
        val candidates = songIds.filter { it !in missing }
        if (candidates.isEmpty() || executor.isShutdown) {
            onResult?.invoke(null)
            return
        }
        executor.execute {
            val failed = mutableListOf<Long>()
            var bitmap: Bitmap? = null
            for (id in candidates) {
                bitmap = try {
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    resolver.loadThumbnail(uri, Size(size, size), null)
                } catch (e: IOException) {
                    null
                } catch (e: RuntimeException) {
                    null
                }
                if (bitmap != null) break
                failed += id
            }
            mainHandler.post {
                missing += failed
                bitmap?.let { cache.put(cacheKey, it) }
                if (view.tag != key) return@post
                if (bitmap != null) {
                    view.setImageBitmap(bitmap)
                    view.drawable?.let { drawable ->
                        ValueAnimator.ofInt(0, 255).apply {
                            duration = 220
                            addUpdateListener { drawable.alpha = it.animatedValue as Int }
                            start()
                        }
                    }
                }
                onResult?.invoke(bitmap)
            }
        }
    }

    fun shutdown() {
        executor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
    }

    private companion object {
        const val ART_SIZE = 400
        const val CACHE_SIZE_KB = 24 * 1024
    }
}
