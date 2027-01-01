package com.musicplayre.audiocutter.ui.screens

import android.graphics.Bitmap
import android.graphics.Outline
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.text.format.DateUtils
import android.view.animation.AnimationUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.adapters.AlbumSongAdapter
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.Album
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.dialogs.AlbumMenu
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Album page with its artwork, playback actions and numbered songs. */
class AlbumDetailScreen(
    private val activity: MainActivity,
    private val host: FrameLayout,
    val album: Album
) : PlaybackListener {

    private val root = LayoutInflater.from(activity).inflate(R.layout.view_album_detail, host, false)
    private val density = activity.resources.displayMetrics.density
    private val artwork = ArtworkLoader(activity)
    private val library = LibraryRepository(activity)
    private val art: SongArtworkView = root.findViewById(R.id.album_art)
    private val infoBar: View = root.findViewById(R.id.album_info_bar)
    private val blur: ImageView = root.findViewById(R.id.album_blur)
    private val tint: View = root.findViewById(R.id.album_info_tint)
    private val playButton: View = root.findViewById(R.id.album_play)
    private val playIcon: ImageView = root.findViewById(R.id.album_play_icon)
    private val list: RecyclerView = root.findViewById(R.id.album_songs)
    private val adapter = AlbumSongAdapter(album.songs, ::playSong, activity::showSongOptions)
    private var shownPlaying: Boolean? = null
    private var closed = false
    private val nativeAd: NativeAdSlot? =
        NativeAds.bind(null, root.findViewById(R.id.album_ad), NativeAdSize.MEDIUM, album.songs.isNotEmpty())

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = close()
    }

    init {
        art.cornerRadius = 16 * density
        art.alignTop = true
        val header: View = root.findViewById(R.id.album_header)
        val headerWidth = (360f - 18.5f) * density
        val available = host.height - host.paddingTop - host.paddingBottom
        val headerHeight = (if (available > 0) minOf(headerWidth, available * 0.5f) else headerWidth).toInt()
        header.updateLayoutParams { height = headerHeight }
        blur.updateLayoutParams { height = headerHeight }
        if (album.isArtist) {
            art.setPlaceholder(R.drawable.ic_artist_placeholder)
            art.recordScale = 127f / 683f
            art.recordOffsetY = -0.05f
            infoBar.updateLayoutParams { height = (55.5f * density).toInt() }
            playButton.updateLayoutParams<FrameLayout.LayoutParams> { bottomMargin = (38 * density).toInt() }
        } else {
            art.setPlaceholder(R.drawable.ic_album_placeholder)
            art.recordScale = 124f / 683f
            art.recordOffsetY = -0.065f
        }
        infoBar.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                val radius = 16 * density
                outline.setRoundRect(0, -radius.toInt(), view.width, view.height, radius)
            }
        }
        infoBar.clipToOutline = true

        root.findViewById<TextView>(R.id.album_title).text = album.title
        root.findViewById<TextView>(R.id.album_artist).apply {
            isVisible = !album.isArtist
            text = album.artists
            setOnClickListener { activity.showArtist(album.artist) }
        }
        if (album.isArtist) {
            (root.findViewById<View>(R.id.album_count).parent as View)
                .updateLayoutParams<LinearLayout.LayoutParams> { topMargin = (3 * density).toInt() }
        }
        val count = album.songs.size
        root.findViewById<TextView>(R.id.album_count).text =
            if (count == 1) activity.getString(R.string.album_song_count)
            else activity.getString(R.string.album_songs_count, count)
        root.findViewById<TextView>(R.id.album_time).text =
            activity.getString(R.string.album_time, DateUtils.formatElapsedTime(album.duration / 1000))

        artwork.loadFirst(art, album.artworkIds, ART_SIZE, ::showBlur)

        root.findViewById<View>(R.id.album_back).setOnClickListener { close() }
        root.findViewById<View>(R.id.album_more).setOnClickListener {
            AlbumMenu(activity, album).show(it, offsetX = -6.5f, offsetY = -11f)
        }
        playButton.setOnClickListener {
            if (isCurrentAlbum()) MusicPlayer.toggle() else MusicPlayer.playAll(activity, album.songs, false)
        }
        val shuffle: View = root.findViewById(R.id.album_shuffle)
        val shuffleIcon: View = root.findViewById(R.id.album_shuffle_icon)
        shuffle.setOnClickListener {
            shuffleIcon.animate().rotationBy(360f).setDuration(450).setInterpolator(Animations.smooth).start()
            MusicPlayer.playAll(activity, album.songs, true)
        }
        val playAll: View = root.findViewById(R.id.album_play_all)
        playAll.setOnClickListener { MusicPlayer.playAll(activity, album.songs, false) }
        listOf(playButton, shuffle, playAll).forEach { Animations.pressable(it, 0.92f) }

        list.layoutManager = LinearLayoutManager(activity)
        list.adapter = adapter
        list.itemAnimator = null
        list.layoutAnimation = AnimationUtils.loadLayoutAnimation(activity, R.anim.layout_rise)
    }

    fun show() {
        host.addView(root, host.indexOfChild(host.findViewById(R.id.bottom_panel)))
        activity.onBackPressedDispatcher.addCallback(activity, back)
        MusicPlayer.addListener(this)
        onPlaybackChanged()
        root.alpha = 0f
        root.translationX = 40 * density
        root.animate().alpha(1f).translationX(0f).setDuration(300).setInterpolator(Animations.smooth).start()
        list.scheduleLayoutAnimation()
    }

    fun close() {
        if (closed) return
        closed = true
        back.remove()
        nativeAd?.destroy()
        MusicPlayer.removeListener(this)
        activity.onAlbumClosed(this)
        root.animate().cancel()
        root.animate().alpha(0f).translationX(40 * density).setDuration(220).setInterpolator(Animations.smooth)
            .withEndAction {
                host.removeView(root)
                artwork.shutdown()
            }.start()
    }

    private fun showBlur(bitmap: Bitmap?) {
        val hasArt = bitmap != null
        tint.isVisible = hasArt
        if (!hasArt || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            blur.isVisible = false
            return
        }
        blur.setImageBitmap(bitmap)
        val header: View = root.findViewById(R.id.album_header)
        val width = header.width.takeIf { it > 0 } ?: ((360f - 18.5f) * density).toInt()
        val height = header.layoutParams.height
        val scale = maxOf(width.toFloat() / bitmap.width, height.toFloat() / bitmap.height)
        blur.scaleType = ImageView.ScaleType.MATRIX
        blur.imageMatrix = android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - bitmap.width * scale) / 2f, 0f)
        }
        blur.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
        blur.isVisible = true
    }

    private fun isCurrentAlbum() = MusicPlayer.current?.let(album::contains) == true

    private fun playSong(position: Int) {
        if (MusicPlayer.current?.id == album.songs[position].id) {
            MusicPlayer.toggle()
        } else {
            MusicPlayer.play(activity, album.songs, position)
        }
    }

    override fun onPlaybackChanged() {
        val current = MusicPlayer.current
        adapter.setPlayback(current?.id, MusicPlayer.isPlaying, library.waveformEnabled)
        val bottom = ((if (current != null) 92f else 16f) * density).toInt()
        if (list.paddingBottom != bottom) list.setPadding(0, list.paddingTop, 0, bottom)

        val playing = isCurrentAlbum() && MusicPlayer.isPlaying
        if (shownPlaying != playing) {
            val animate = shownPlaying != null
            shownPlaying = playing
            playIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            playButton.contentDescription =
                activity.getString(if (playing) R.string.player_pause else R.string.player_play)
            if (animate) Animations.pop(playIcon)
        }
    }

    private companion object {
        const val ART_SIZE = 800
    }
}
