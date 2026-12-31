package com.musicplayre.audiocutter.ui.components

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.musicplayre.audiocutter.fragments.AlbumFragment
import com.musicplayre.audiocutter.fragments.ArtistFragment
import com.musicplayre.audiocutter.fragments.HomeFragment
import com.musicplayre.audiocutter.fragments.PlaylistFragment
import com.musicplayre.audiocutter.fragments.SongsFragment
import com.musicplayre.audiocutter.R

enum class BottomNavTab(
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
    val createFragment: () -> Fragment,
    val enabledByDefault: Boolean = true
) {
    HOME(R.drawable.ic_nav_home, R.string.nav_home, { HomeFragment() }),
    SONGS(R.drawable.ic_nav_songs, R.string.nav_songs, { SongsFragment() }),
    ALBUM(R.drawable.ic_nav_album, R.string.nav_album, { AlbumFragment() }),
    PLAYLIST(R.drawable.ic_nav_playlist, R.string.nav_playlist, { PlaylistFragment() }),
    ARTIST(R.drawable.ic_nav_artist, R.string.nav_artist, { ArtistFragment() })
}
