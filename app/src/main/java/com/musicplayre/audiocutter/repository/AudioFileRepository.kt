package com.musicplayre.audiocutter.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.musicplayre.audiocutter.models.HomeData
import com.musicplayre.audiocutter.models.Song
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

/** Imports and trims audio files into the device music folder. */
class AudioFileRepository(private val context: Context) {

    private val resolver = context.contentResolver

    fun import(uris: List<Uri>): Int = uris.count { uri ->
        try {
            val name = displayName(uri) ?: "Imported_${System.currentTimeMillis()}.mp3"
            val mime = resolver.getType(uri)?.takeIf { it.startsWith("audio/") } ?: "audio/mpeg"
            save(name, mime) { out ->
                resolver.openInputStream(uri)!!.use { it.copyTo(out) }
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Saves the selected part of [song]. Returns the new file id or null on failure. */
    fun cut(song: Song, startMs: Int, endMs: Int, name: String, ringtone: Boolean): Long? {
        val extractor = MediaExtractor()
        var temp: File? = null
        return try {
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            val startUs = startMs * 1000L
            val endUs = endMs * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            val buffer = ByteBuffer.allocate(256 * 1024)
            val base = name.replace(Regex("""[\\/:*?"<>|]"""), "_").trim().take(60).ifEmpty { "Cut" }
            val folder = if (ringtone) "${Environment.DIRECTORY_RINGTONES}/Music Player" else CREATIONS_FOLDER

            when (mime) {
                MediaFormat.MIMETYPE_AUDIO_MPEG -> {
                    temp = File.createTempFile("cut", ".mp3", context.cacheDir)
                    FileOutputStream(temp).use { out ->
                        val bytes = ByteArray(buffer.capacity())
                        while (true) {
                            buffer.clear()
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0 || extractor.sampleTime > endUs) break
                            buffer.get(bytes, 0, size)
                            out.write(bytes, 0, size)
                            extractor.advance()
                        }
                    }
                    saveFile(temp, "$base.mp3", "audio/mpeg", folder, ringtone)
                }
                MediaFormat.MIMETYPE_AUDIO_AAC -> {
                    temp = File.createTempFile("cut", ".m4a", context.cacheDir)
                    val muxer = MediaMuxer(temp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    try {
                        val out = muxer.addTrack(format)
                        muxer.start()
                        val info = MediaCodec.BufferInfo()
                        val origin = extractor.sampleTime
                        while (true) {
                            buffer.clear()
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0 || extractor.sampleTime > endUs) break
                            info.set(0, size, extractor.sampleTime - origin, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                            muxer.writeSampleData(out, buffer, info)
                            extractor.advance()
                        }
                        muxer.stop()
                    } finally {
                        muxer.release()
                    }
                    saveFile(temp, "$base.m4a", "audio/mp4", folder, ringtone)
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        } finally {
            extractor.release()
            temp?.delete()
        }
    }

    private fun saveFile(file: File, name: String, mime: String, folder: String, ringtone: Boolean): Long =
        ContentUris.parseId(save(name, mime, folder, ringtone) { out -> file.inputStream().use { it.copyTo(out) } })

    private fun save(
        name: String,
        mime: String,
        folder: String = IMPORT_FOLDER,
        ringtone: Boolean = false,
        write: (java.io.OutputStream) -> Unit
    ): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, name)
            put(MediaStore.Audio.Media.MIME_TYPE, mime)
            put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
            put(MediaStore.Audio.Media.IS_MUSIC, if (ringtone) 0 else 1)
            if (ringtone) put(MediaStore.Audio.Media.IS_RINGTONE, 1)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Insert failed")
        try {
            resolver.openOutputStream(target)!!.use(write)
            resolver.update(target, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
        return target
    }

    /** Files saved by the cutter, newest first. */
    fun creations(ids: List<Long>): List<Song> {
        val folders = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val args = mutableListOf("$CREATIONS_FOLDER%", "${Environment.DIRECTORY_RINGTONES}/Music Player%")
        val selection = if (ids.isEmpty()) folders
        else "$folders OR ${MediaStore.Audio.Media._ID} IN (${ids.joinToString(",")})"
        return query(selection, args.toTypedArray())
    }

    /** Files imported into the Music Player folder. */
    fun imported(): List<Song> =
        query("${MediaStore.Audio.Media.RELATIVE_PATH} = ?", arrayOf("$IMPORT_FOLDER/"))

    fun uri(song: Song): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)

    fun delete(song: Song): Boolean = resolver.delete(uri(song), null, null) > 0

    private fun query(selection: String, args: Array<String>): List<Song> {
        val columns = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED
        )
        val result = mutableListOf<Song>()
        try {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns, selection, args,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { c ->
                while (c.moveToNext()) {
                    val artist = c.getString(2)?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                    result += Song(
                        id = c.getLong(0),
                        title = c.getString(1).orEmpty().substringBeforeLast('.'),
                        artist = artist ?: HomeData.UNKNOWN_ARTIST,
                        album = c.getString(3) ?: HomeData.UNKNOWN_ALBUM,
                        albumId = c.getLong(4),
                        duration = c.getLong(5),
                        dateAdded = c.getLong(6),
                        isFavourite = false
                    )
                }
            }
        } catch (e: SecurityException) {
            return emptyList()
        }
        return result
    }

    companion object {
        private val IMPORT_FOLDER = "${Environment.DIRECTORY_MUSIC}/Music Player"
        private val CREATIONS_FOLDER = "$IMPORT_FOLDER/Creations"
    }

    private fun displayName(uri: Uri): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
}
