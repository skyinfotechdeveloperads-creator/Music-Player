package com.musicplayre.audiocutter.activities

import android.Manifest
import android.content.ContentUris
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import com.musicplayre.audiocutter.listeners.PlaybackListener
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.MediaStore
import android.view.inputmethod.InputMethodManager
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.fragments.HomeFragment
import com.musicplayre.audiocutter.fragments.SongsFragment
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.models.Album
import com.musicplayre.audiocutter.models.Artist
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.components.BottomNavTab
import com.musicplayre.audiocutter.ui.components.MiniPlayer
import com.musicplayre.audiocutter.ui.dialogs.ExitDialog
import com.musicplayre.audiocutter.ui.dialogs.PlayerDialogs
import com.musicplayre.audiocutter.ui.dialogs.SongDialogs
import com.musicplayre.audiocutter.ui.screens.AlbumDetailScreen
import com.musicplayre.audiocutter.ui.screens.NowPlayingScreen
import com.musicplayre.audiocutter.ui.screens.PlaylistDetailScreen
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors

class MainActivity : BaseActivity(), PlaybackListener {

    private lateinit var favouritesObserver: SharedPreferences.OnSharedPreferenceChangeListener
    private val notificationLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private val navItems = mutableMapOf<BottomNavTab, View>()
    private var currentTab = BottomNavTab.HOME
    private var homeTab = BottomNavTab.HOME
    private var lookSignature = 0
    private lateinit var miniPlayer: MiniPlayer
    private lateinit var library: LibraryRepository
    lateinit var songDialogs: SongDialogs
        private set
    private var nowPlaying: NowPlayingScreen? = null
    private val details = mutableListOf<AlbumDetailScreen>()
    private var playlistDetail: PlaylistDetailScreen? = null
    private val loader = Executors.newSingleThreadExecutor()
    private val settingsLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == SettingsActivity.RESULT_RELOAD) {
            recreate()
        } else {
            refreshMiniPlayer()
            (supportFragmentManager.findFragmentByTag(BottomNavTab.HOME.name) as? HomeFragment)?.onSettingsChanged()
        }
    }

    private val backToHome = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = selectTab(homeTab)
    }
    private val exitOnBack = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = exitDialog.show()
    }
    private val exitDialog by lazy { ExitDialog(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        library = LibraryRepository(this)
        lookSignature = lookSignature()
        songDialogs = SongDialogs(this, library)
        MusicPlayer.init(this)
        onBackPressedDispatcher.addCallback(this, backToHome)
        onBackPressedDispatcher.addCallback(this, exitOnBack)
        setupBottomNav()

        val restored = savedInstanceState?.getString(KEY_TAB)?.let { name ->
            BottomNavTab.entries.firstOrNull { it.name == name }
        }
        selectTab(restored?.takeIf { it in navItems } ?: homeTab, animate = false)
        miniPlayer = MiniPlayer(findViewById(R.id.bottom_panel), findViewById(R.id.mini_player), ::openNowPlaying) { shown ->
            (supportFragmentManager.findFragmentByTag(BottomNavTab.HOME.name) as? HomeFragment)
                ?.setPlayerVisible(shown)
        }
        favouritesObserver = library.observeFavourites { refreshMiniPlayer() }
        MusicPlayer.addListener(this)
        if (savedInstanceState == null && intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) {
            findViewById<View>(R.id.main).post { if (!isDestroyed) openNowPlaying() }
        }
    }

    override fun onPlaybackChanged() {
        if (!MusicPlayer.isPlaying || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || library.notificationsAsked) return
        library.notificationsAsked = true
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) openNowPlaying()
    }

    override fun onResume() {
        super.onResume()
        if (lookSignature != lookSignature()) {
            recreate()
            return
        }
        refreshMiniPlayer()
    }

    private fun lookSignature() = listOf(
        library.themeMode, library.accent, library.homeArtistStyle, library.homeAlbumStyle,
        library.libraryCategories, library.artworkEnabled
    ).hashCode()

    override fun onDestroy() {
        MusicPlayer.removeListener(this)
        library.stopObserving(favouritesObserver)
        exitDialog.dismiss()
        nowPlaying?.close()
        closeDetails()
        playlistDetail?.close()
        loader.shutdownNow()
        miniPlayer.release()
        super.onDestroy()
    }

    fun refreshMiniPlayer() {
        miniPlayer.refreshFavourite()
        nowPlaying?.refreshActions()
        (supportFragmentManager.findFragmentByTag(BottomNavTab.HOME.name) as? HomeFragment)?.refreshFavourites()
    }

    fun openNowPlaying() {
        if (nowPlaying != null || MusicPlayer.current == null) return
        hideKeyboard()
        nowPlaying = NowPlayingScreen(this, findViewById(R.id.main)).also { it.show() }
    }

    fun reopenNowPlaying() {
        nowPlaying?.close()
        openNowPlaying()
    }

    fun onNowPlayingClosed() {
        nowPlaying = null
    }

    fun showSongOptions(song: Song) = showSongOptions(song, null)

    fun showSongOptions(song: Song, onRemove: (() -> Unit)?) {
        if (song.isRadio) return showRadioOptions(song)
        songDialogs.showOptions(song, onRemove) { option ->
            when (option) {
                SongDialogs.Option.QUEUE -> {
                    MusicPlayer.addToQueue(this, song)
                    toast(R.string.song_queued)
                }
                SongDialogs.Option.PLAYLIST -> songDialogs.showAddToPlaylist(song)
                SongDialogs.Option.ALBUM -> showAlbum(song.albumId)
                SongDialogs.Option.ARTIST -> showArtist(song.artist)
                SongDialogs.Option.FAVOURITE -> {
                    val favourite = library.toggleFavourite(song)
                    toast(if (favourite) R.string.song_favourited else R.string.song_unfavourited)
                    refreshMiniPlayer()
                }
                SongDialogs.Option.SHARE -> share(song)
                SongDialogs.Option.DETAILS -> songDialogs.showDetails(song)
            }
        }
    }

    fun showAlbum(albumId: Long) =
        loadCollection { songs -> Album.from(songs.filter { it.albumId == albumId }).firstOrNull() }

    fun showArtist(artist: String) =
        loadCollection { songs -> Artist.from(songs.filter { it.artist == artist }).firstOrNull()?.asCollection() }

    private fun loadCollection(build: (List<Song>) -> Album?) {
        nowPlaying?.close()
        val repository = SongRepository(applicationContext)
        loader.execute {
            val collection = try {
                build(repository.loadSongs())
            } catch (e: SecurityException) {
                null
            }
            runOnUiThread { if (!isDestroyed && collection != null) openAlbum(collection) }
        }
    }

    /** Opens an album or artist page on top of the current screen. */
    fun openAlbum(album: Album) {
        hideKeyboard()
        nowPlaying?.close()
        val existing = details.indexOfFirst { it.album.isSame(album) }
        if (existing >= 0) {
            while (details.lastIndex > existing) details.last().close()
            return
        }
        val screen = AlbumDetailScreen(this, findViewById(R.id.main), album)
        details += screen
        screen.show()
        miniPlayer.setDocked(true)
    }

    fun onAlbumClosed(screen: AlbumDetailScreen) {
        if (!details.remove(screen)) return
        miniPlayer.setDocked(details.isNotEmpty() || playlistDetail != null)
    }

    private fun closeDetails() = details.toList().asReversed().forEach { it.close() }

    fun openPlaylist(name: String, allSongs: List<Song>) {
        hideKeyboard()
        nowPlaying?.close()
        closeDetails()
        playlistDetail?.close()
        playlistDetail = PlaylistDetailScreen(this, findViewById(R.id.main), name, allSongs).also { it.show() }
        miniPlayer.setDocked(true)
    }

    fun onPlaylistClosed(screen: PlaylistDetailScreen) {
        if (playlistDetail !== screen) return
        playlistDetail = null
        miniPlayer.setDocked(details.isNotEmpty())
    }

    fun showFilteredSongs(label: String, sort: SongSort? = null, filter: (Song) -> Boolean) {
        nowPlaying?.close()
        closeDetails()
        playlistDetail?.close()
        selectTab(BottomNavTab.SONGS)
        (supportFragmentManager.findFragmentByTag(BottomNavTab.SONGS.name) as? SongsFragment)
            ?.applyFilter(label, sort, filter)
    }

    fun openSettings() {
        hideKeyboard()
        settingsLauncher.launch(Intent(this, SettingsActivity::class.java))
    }

    fun openTab(tab: BottomNavTab) {
        nowPlaying?.close()
        closeDetails()
        playlistDetail?.close()
        selectTab(tab)
    }

    fun showAllSongs(query: String = "") {
        openTab(BottomNavTab.SONGS)
        (supportFragmentManager.findFragmentByTag(BottomNavTab.SONGS.name) as? SongsFragment)?.showAll(query)
    }

    private fun showRadioOptions(station: Song) {
        val favourite = library.isFavourite(station)
        PlayerDialogs(this).showSheet(listOf(
            PlayerDialogs.Item(getString(if (favourite) R.string.radio_unfavourite else R.string.player_favourite)) {
                val on = library.toggleFavourite(station)
                toast(if (on) R.string.song_favourited else R.string.song_unfavourited)
                refreshMiniPlayer()
            },
            PlayerDialogs.Item(getString(R.string.song_share)) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, "${station.title} ${station.streamUrl}")
                }
                startActivity(Intent.createChooser(intent, station.title))
            }
        ))
    }

    private fun share(song: Song) {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, song.title))
    }

    private fun toast(text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun hideKeyboard() {
        currentFocus?.let { focused ->
            getSystemService(InputMethodManager::class.java)
                .hideSoftInputFromWindow(focused.windowToken, 0)
            focused.clearFocus()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TAB, currentTab.name)
    }

    private fun setupBottomNav() {
        val nav = findViewById<LinearLayout>(R.id.bottom_nav)
        val tabs = library.libraryCategories.filter { it.visible }.map { it.tab }
        homeTab = if (BottomNavTab.HOME in tabs) BottomNavTab.HOME else tabs.first()
        tabs.forEach { tab ->
            val item = layoutInflater.inflate(R.layout.view_bottom_nav_item, nav, false)
            item.findViewById<ImageView>(R.id.nav_icon).setImageResource(tab.icon)
            item.findViewById<TextView>(R.id.nav_label).setText(tab.label)
            item.contentDescription = getString(tab.label)
            item.setOnClickListener {
                if (tab == BottomNavTab.HOME && currentTab == tab) {
                    (supportFragmentManager.findFragmentByTag(tab.name) as? HomeFragment)?.scrollToTop()
                }
                selectTab(tab)
            }
            Animations.pressable(item, 0.88f)
            nav.addView(item)
            navItems[tab] = item
        }
    }

    private fun selectTab(tab: BottomNavTab, animate: Boolean = true) {
        hideKeyboard()
        val changed = tab != currentTab
        currentTab = tab
        val manager = supportFragmentManager
        val transaction = manager.beginTransaction().setReorderingAllowed(true)
        if (animate && changed) transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out)
        manager.fragments.filter { it.tag != tab.name && !it.isHidden }.forEach { transaction.hide(it) }
        val existing = manager.findFragmentByTag(tab.name)
        if (existing == null) {
            transaction.add(R.id.fragment_container, tab.createFragment(), tab.name)
        } else {
            transaction.show(existing)
        }
        transaction.commitNow()

        backToHome.isEnabled = tab != homeTab
        exitOnBack.isEnabled = tab == homeTab
        updateBottomNav(animate && changed)
    }

    private fun updateBottomNav(animate: Boolean) {
        val active = AppTheme.accent(this)
        val inactive = ContextCompat.getColor(this, R.color.bottom_nav_inactive)
        navItems.forEach { (tab, item) ->
            val selected = tab == currentTab
            item.isSelected = selected
            item.findViewById<ImageView>(R.id.nav_icon).imageTintList =
                ColorStateList.valueOf(if (selected) active else inactive)
            val label = item.findViewById<TextView>(R.id.nav_label)
            label.isVisible = selected
            if (selected && animate) {
                Animations.fadeIn(label, offsetDp = 4f)
                Animations.pop(item.findViewById(R.id.nav_icon))
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "open_player"
        private const val KEY_TAB = "current_tab"
    }
}
