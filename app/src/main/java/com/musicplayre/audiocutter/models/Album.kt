package com.musicplayre.audiocutter.models

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val songs: List<Song>,
    val isArtist: Boolean = false,
    /** Song ids to try when looking for the artwork. */
    val artworkIds: List<Long> = songs.take(MAX_ARTWORK_TRIES).map { it.id }
) {

    val duration: Long get() = songs.sumOf { it.duration }
    val dateAdded: Long get() = songs.maxOf { it.dateAdded }

    fun contains(song: Song): Boolean = if (isArtist) song.artist == title else song.albumId == id

    fun isSame(other: Album): Boolean =
        isArtist == other.isArtist && if (isArtist) title == other.title else id == other.id

    val artists: String
        get() = songs.map { it.artist }.filter { it != HomeData.UNKNOWN_ARTIST }.distinct()
            .take(3).joinToString(", ").ifEmpty { HomeData.UNKNOWN_ARTIST }

    /** A song-shaped entry so albums can share the grid adapter. */
    fun asItem(): Song = songs.first().copy(title = title, artist = artist, albumId = id)

    companion object {
        private const val MAX_ARTWORK_TRIES = 4

        fun from(songs: List<Song>): List<Album> = songs.groupBy { it.albumId }.map { (id, list) ->
            val ordered = list.sortedWith(
                compareBy<Song> { if (it.track > 0) it.track else Int.MAX_VALUE }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            val artist = ordered.firstOrNull { it.artist != HomeData.UNKNOWN_ARTIST }?.artist
                ?: HomeData.UNKNOWN_ARTIST
            Album(id, ordered.first().album, artist, ordered)
        }

        fun sort(albums: List<Album>, sort: SongSort): List<Album> = when (sort) {
            SongSort.TITLE -> albums.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            SongSort.ARTIST -> albums.sortedWith(
                compareBy<Album> { it.artist == HomeData.UNKNOWN_ARTIST }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.artist }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            )
            SongSort.RECENT -> albums.sortedByDescending { it.dateAdded }
        }
    }
}
