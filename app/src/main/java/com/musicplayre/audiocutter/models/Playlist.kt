package com.musicplayre.audiocutter.models

import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R

data class Playlist(val name: String, val songIds: List<Long>)

/** A playlist with the songs that still exist on the device. */
data class PlaylistEntry(val name: String, val songs: List<Song>, val order: Int)

enum class PlaylistSort(@param:StringRes val label: Int) {
    NAME(R.string.sort_name),
    COUNT(R.string.sort_song_count),
    RECENT(R.string.sort_recent);

    fun apply(playlists: List<PlaylistEntry>): List<PlaylistEntry> = when (this) {
        NAME -> playlists.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        COUNT -> playlists.sortedWith(
            compareByDescending<PlaylistEntry> { it.songs.size }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        )
        RECENT -> playlists.sortedByDescending { it.order }
    }
}
