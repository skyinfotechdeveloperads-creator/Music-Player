package com.musicplayre.audiocutter.models

import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R

data class Artist(val name: String, val songs: List<Song>) {

    val dateAdded: Long get() = songs.maxOf { it.dateAdded }

    /** Song ids to try when looking for artwork, one per album first. */
    val artworkIds: List<Long>
        get() = (songs.distinctBy { it.albumId } + songs).map { it.id }.distinct().take(MAX_ARTWORK_TRIES)

    /** Presents the artist on the shared album-style detail page. */
    fun asCollection() = Album(songs.first().id, name, name, songs, isArtist = true, artworkIds = artworkIds)

    companion object {
        private const val MAX_ARTWORK_TRIES = 4

        fun from(songs: List<Song>): List<Artist> = songs.groupBy { it.artist }.map { (name, list) ->
            Artist(name, SongSort.TITLE.apply(list))
        }
    }
}

enum class ArtistSort(@param:StringRes val label: Int) {
    NAME(R.string.sort_name),
    COUNT(R.string.sort_song_count),
    RECENT(R.string.sort_recent);

    fun apply(artists: List<Artist>): List<Artist> {
        val byName = compareBy<Artist> { it.name == HomeData.UNKNOWN_ARTIST }
            .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
        return when (this) {
            NAME -> artists.sortedWith(byName)
            COUNT -> artists.sortedWith(compareByDescending<Artist> { it.songs.size }.then(byName))
            RECENT -> artists.sortedByDescending { it.dateAdded }
        }
    }
}
