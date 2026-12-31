package com.musicplayre.audiocutter.models

import androidx.annotation.DrawableRes
import com.musicplayre.audiocutter.R

data class HomeAction(@param:DrawableRes val icon: Int, val label: String)

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val duration: Long,
    val dateAdded: Long,
    val isFavourite: Boolean,
    val track: Int = 0,
    /** Stream address for radio stations. */
    val streamUrl: String? = null
) {
    val isRadio: Boolean get() = streamUrl != null
}

data class HomeContent(
    val artists: List<Artist>,
    val albums: List<Album>,
    val featured: List<Song>,
    val showingFavourites: Boolean,
    val songs: List<Song>
)

object HomeData {
    const val UNKNOWN_ARTIST = "Unknown artist"
    const val UNKNOWN_ALBUM = "Unknown album"
    private const val RECENT_LIMIT = 20

    val actions = listOf(
        HomeAction(R.drawable.ic_action_songs, "Songs"),
        HomeAction(R.drawable.ic_action_last_added, "Last added"),
        HomeAction(R.drawable.ic_action_mp3_cutter, "Mp3 cutter"),
        HomeAction(R.drawable.ic_action_favourites, "Favourites")
    )

    fun build(allSongs: List<Song>, query: String = "", sort: SongSort = SongSort.TITLE): HomeContent {
        val text = query.trim()
        val songs = if (text.isEmpty()) allSongs else allSongs.filter {
            it.title.contains(text, true) || it.artist.contains(text, true) || it.album.contains(text, true)
        }

        // Keep whole artists and albums so opening or playing one includes every song.
        val artistNames = songs.mapTo(HashSet()) { it.artist }
        val albumIds = songs.mapTo(HashSet()) { it.albumId }

        val artists = ArtistSort.COUNT.apply(Artist.from(allSongs.filter { it.artist in artistNames }))
            .sortedBy { it.name == UNKNOWN_ARTIST }
        val albums = Album.from(allSongs.filter { it.albumId in albumIds }).sortedWith(
            compareBy<Album> { it.artist == UNKNOWN_ARTIST || it.title == UNKNOWN_ALBUM }
                .thenByDescending { it.songs.size }
        )

        val favourites = songs.filter { it.isFavourite }
        val featured = if (favourites.isNotEmpty()) SongSort.TITLE.apply(favourites)
        else SongSort.RECENT.apply(songs).sortedBy { it.artist == UNKNOWN_ARTIST }.take(RECENT_LIMIT)

        return HomeContent(
            artists = artists,
            albums = albums,
            featured = featured,
            showingFavourites = favourites.isNotEmpty(),
            songs = sort.apply(songs)
        )
    }
}
