package com.musicplayre.audiocutter.fragments

import android.content.Intent
import android.content.SharedPreferences
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.animation.AnimationUtils
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.adapters.SongAdapter
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.models.PlaylistEntry
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.dialogs.PlaylistDialogs
import com.musicplayre.audiocutter.ui.dialogs.SongsMenu
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.focusSearch
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService

class PlaylistFragment : Fragment(R.layout.fragment_playlist), PlaybackListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var executor: ExecutorService
    private lateinit var artwork: ArtworkLoader
    private lateinit var library: LibraryRepository
    private lateinit var dialogs: PlaylistDialogs
    private lateinit var adapter: SongAdapter
    private lateinit var layoutManager: GridLayoutManager
    private lateinit var list: RecyclerView
    private lateinit var search: EditText
    private lateinit var messageContainer: View
    private lateinit var message: TextView
    private lateinit var actionButton: TextView
    private lateinit var playlistObserver: SharedPreferences.OnSharedPreferenceChangeListener
    private var nativeAd: NativeAdSlot? = null

    private var songs: List<Song>? = null
    private var entries: Map<Long, PlaylistEntry> = emptyMap()
    private var isLoading = false
    private var reloadPending = false
    private var permissionDenied = false

    private val main get() = requireActivity() as MainActivity

    private val reload = Runnable { loadSongs() }
    private val mediaObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            mainHandler.removeCallbacks(reload)
            mainHandler.postDelayed(reload, RELOAD_DELAY_MS)
        }
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (view == null) return@registerForActivityResult
            permissionDenied = !granted
            if (granted) loadSongs() else showPermission()
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        artwork = ArtworkLoader(requireContext())
        library = LibraryRepository(requireContext())
        dialogs = PlaylistDialogs(main)
        adapter = SongAdapter(
            artwork,
            onSongClick = { item -> entries[item.id]?.let { main.openPlaylist(it.name, songs.orEmpty()) } },
            onMoreClick = { item -> entries[item.id]?.let { dialogs.showOptions(it, songs.orEmpty()) } }
        ).apply { playlists = true }

        list = view.findViewById(R.id.playlists_list)
        layoutManager = GridLayoutManager(requireContext(), library.playlistGridSize)
        list.layoutManager = layoutManager
        list.adapter = adapter
        list.itemAnimator = null
        list.layoutAnimation = AnimationUtils.loadLayoutAnimation(requireContext(), R.anim.layout_rise)

        search = view.findViewById(R.id.playlists_search)
        search.doAfterTextChanged { showPlaylists() }
        nativeAd = NativeAds.bind(nativeAd, view.findViewById(R.id.playlists_ad), NativeAdSize.SMALL, false)

        messageContainer = view.findViewById(R.id.playlists_message_container)
        message = view.findViewById(R.id.playlists_message)
        actionButton = view.findViewById(R.id.playlists_permission_button)
        Animations.pressable(actionButton)

        val searchBar = view.findViewById<View>(R.id.playlists_search_bar)
        searchBar.setOnClickListener { focusSearch(search) }
        view.findViewById<View>(R.id.playlists_sort).setOnClickListener {
            SongsMenu(
                searchBar, library,
                onLayoutChanged = { applyLayout(animate = true) },
                onSortChanged = {
                    showPlaylists(animate = true)
                    list.scrollToPosition(0)
                },
                onSettingsChanged = {},
                onNewPlaylist = ::createPlaylist
            ).show()
        }

        applyLayout(animate = false)
        playlistObserver = library.observePlaylists { if (this.view != null) showPlaylists() }
        MusicPlayer.addListener(this)
        requireContext().contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, mediaObserver
        )
        refresh()
    }

    override fun onStart() {
        super.onStart()
        if (songs == null && AudioPermission.isGranted(requireContext())) loadSongs()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && view != null) refresh()
    }

    override fun onDestroyView() {
        nativeAd?.destroy()
        nativeAd = null
        MusicPlayer.removeListener(this)
        library.stopObserving(playlistObserver)
        requireContext().contentResolver.unregisterContentObserver(mediaObserver)
        executor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        artwork.shutdown()
        songs = null
        entries = emptyMap()
        isLoading = false
        reloadPending = false
        super.onDestroyView()
    }

    override fun onPlaybackChanged() {
        if (view != null) updateListPadding()
    }

    private fun createPlaylist() {
        main.songDialogs.showCreatePlaylist { name ->
            if (view == null) return@showCreatePlaylist
            search.text.clear()
            val all = songs.orEmpty()
            main.openPlaylist(name, all)
            if (all.isNotEmpty()) dialogs.showAddSongs(name, all)
        }
    }

    private fun applyLayout(animate: Boolean) {
        layoutManager.spanCount = library.playlistGridSize
        adapter.setLayout(library.playlistGridSize, GridStyle.NORMAL)
        updateListPadding()
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun updateListPadding() {
        val side = if (adapter.isList) 0 else dp(4.5f)
        val top = if (adapter.isList) 0 else dp(9.5f)
        val bottom = dp(64f + if (MusicPlayer.current != null) MINI_PLAYER_HEIGHT else 0f)
        list.setPadding(side, top, side, bottom)
    }

    private fun refresh() {
        if (AudioPermission.isGranted(requireContext())) {
            if (songs == null) loadSongs() else showPlaylists()
        } else {
            showPermission()
        }
    }

    private fun showPermission() =
        showMessage(R.string.home_permission_message,   R.string.home_permission_allow) { requestPermission() }

    private fun requestPermission() {
        if (permissionDenied && !shouldShowRequestPermissionRationale(AudioPermission.name)) {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null)
                )
            )
        } else {
            permissionLauncher.launch(AudioPermission.name)
        }
    }

    private fun loadSongs() {
        val context = context ?: return
        if (!AudioPermission.isGranted(context)) return
        if (isLoading) {
            reloadPending = true
            return
        }
        isLoading = true
        if (songs == null) {
            messageContainer.isVisible = false
            list.isVisible = true
            adapter.showLoading()
        }
        val repository = SongRepository(context.applicationContext)
        executor.execute {
            val loaded = try {
                repository.loadSongs()
            } catch (e: SecurityException) {
                emptyList()
            }
            mainHandler.post {
                if (view == null) return@post
                isLoading = false
                val firstLoad = songs == null
                songs = loaded
                showPlaylists(animate = firstLoad)
                if (reloadPending) {
                    reloadPending = false
                    loadSongs()
                }
            }
        }
    }

    private fun showPlaylists(animate: Boolean = false) {
        val all = songs ?: return
        val byId = all.associateBy { it.id }
        val playlists = library.playlists().mapIndexed { i, playlist ->
            PlaylistEntry(playlist.name, playlist.songIds.mapNotNull { byId[it] }, i)
        }
        entries = playlists.associateBy { it.order.toLong() }
        if (playlists.isEmpty()) {
            showMessage(R.string.playlist_empty, R.string.playlist_new, ::createPlaylist)
            return
        }
        val query = search.text.toString().trim()
        val visible = library.playlistSort.apply(playlists).filter { query.isEmpty() || it.name.contains(query, true) }
        if (visible.isEmpty()) {
            showMessage(R.string.home_no_results)
            return
        }
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.playlists_ad), NativeAdSize.SMALL, true)
        messageContainer.isVisible = false
        list.isVisible = true
        adapter.submit(visible.map { entry ->
            val count = entry.songs.size
            val label = if (count == 1) getString(R.string.album_song_count) else getString(R.string.album_songs_count, count)
            Song(entry.order.toLong(), entry.name, label, entry.name, entry.order.toLong(), 0L, 0L, false)
        })
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun showMessage(@StringRes text: Int, @StringRes action: Int? = null, onAction: () -> Unit = {}) {
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.playlists_ad), NativeAdSize.SMALL, false)
        list.isVisible = false
        if (!messageContainer.isVisible) Animations.fadeIn(messageContainer)
        messageContainer.isVisible = true
        message.setText(text)
        actionButton.isVisible = action != null
        if (action != null) {
            actionButton.setText(action)
            actionButton.setOnClickListener { onAction() }
        }
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val RELOAD_DELAY_MS = 500L
        const val MINI_PLAYER_HEIGHT = 81.5f
    }
}
