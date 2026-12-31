package com.musicplayre.audiocutter.repository

import android.content.Context
import android.os.Build
import android.provider.MediaStore
import com.musicplayre.audiocutter.models.HomeData
import com.musicplayre.audiocutter.models.Song

/** Reads the songs stored on the device. */
class SongRepository(private val context: Context) {

    fun loadSongs(): List<Song> {
        val columns = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.TRACK
        )
        val hasFavourite = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        if (hasFavourite) columns += MediaStore.Audio.Media.IS_FAVORITE

        val library = LibraryRepository(context)
        val songs = mutableListOf<Song>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            columns.toTypedArray(),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val title = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val album = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val duration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val dateAdded = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val favourite = if (hasFavourite) cursor.getColumnIndex(MediaStore.Audio.Media.IS_FAVORITE) else -1

            val path = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
            val track = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)

            while (cursor.moveToNext()) {
                val folder = cursor.getString(path).orEmpty().lowercase()
                if (RECORDING_FOLDERS.any { folder.contains(it) }) continue
                val song = Song(
                    id = cursor.getLong(id),
                    title = clean(cursor.getString(title), "Unknown song"),
                    artist = clean(cursor.getString(artist), HomeData.UNKNOWN_ARTIST),
                    album = clean(cursor.getString(album), HomeData.UNKNOWN_ALBUM),
                    albumId = cursor.getLong(albumId),
                    duration = cursor.getLong(duration),
                    dateAdded = cursor.getLong(dateAdded),
                    isFavourite = favourite >= 0 && cursor.getInt(favourite) == 1,
                    track = cursor.getInt(track)
                )
                songs += song.copy(isFavourite = library.isFavourite(song))
            }
        }

        // Skip very short clips such as notification sounds when longer songs exist.
        return songs.filter { it.duration >= MIN_DURATION_MS }.ifEmpty { songs }
    }

    private fun clean(value: String?, fallback: String): String {
        val text = value?.trim().orEmpty()
        return if (text.isEmpty() || text == MediaStore.UNKNOWN_STRING) fallback else text
    }

    private companion object {
        const val MIN_DURATION_MS = 30_000L
        val RECORDING_FOLDERS = listOf("recording", "recorder", "record/", "soundrecord", "voice recorder")
    }
}
