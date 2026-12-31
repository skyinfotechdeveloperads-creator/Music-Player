package com.musicplayre.audiocutter.models

import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R

enum class SongSort(@param:StringRes val label: Int) {
    TITLE(R.string.sort_title),
    ARTIST(R.string.sort_artist),
    RECENT(R.string.sort_recent);

    fun apply(songs: List<Song>): List<Song> = when (this) {
        TITLE -> songs.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        ARTIST -> songs.sortedWith(
            compareBy<Song> { it.artist == HomeData.UNKNOWN_ARTIST }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
                .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
        )
        RECENT -> songs.sortedByDescending { it.dateAdded }
    }
}
