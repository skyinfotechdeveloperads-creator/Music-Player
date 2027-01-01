package com.musicplayre.audiocutter.fragments

import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.animation.AnimationUtils
import android.view.animation.OvershootInterpolator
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
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.dialogs.SongsMenu
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.focusSearch
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService

class SongsFragment : Fragment(R.layout.fragment_songs), PlaybackListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var executor: ExecutorService
    private lateinit var artwork: ArtworkLoader
    private lateinit var library: LibraryRepository
    private lateinit var adapter: SongAdapter
    private lateinit var layoutManager: GridLayoutManager
    private lateinit var list: RecyclerView
    private lateinit var search: EditText
    private lateinit var shuffleButton: View
    private lateinit var messageContainer: View
    private lateinit var message: TextView
    private lateinit var permissionButton: View
    private lateinit var filterChip: View
    private lateinit var filterLabel: TextView
    private var nativeAd: NativeAdSlot? = null

    private var songs: List<Song>? = null
    private var visibleSongs: List<Song> = emptyList()
    private var filter: ((Song) -> Boolean)? = null
    private var filterSort: SongSort? = null
    private var isLoading = false
    private var reloadPending = false
    private var permissionDenied = false
    private var playerShown: Boolean? = null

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
            if (granted) loadSongs() else showMessage(R.string.home_permission_message, true)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        artwork = ArtworkLoader(requireContext())
        library = LibraryRepository(requireContext())
        adapter = SongAdapter(artwork, ::playSong, ::showSongOptions)

        list = view.findViewById(R.id.songs_list)
        layoutManager = GridLayoutManager(requireContext(), library.gridSize)
        list.layoutManager = layoutManager
        list.adapter = adapter
        list.itemAnimator = null
        list.layoutAnimation = AnimationUtils.loadLayoutAnimation(requireContext(), R.anim.layout_rise)

        search = view.findViewById(R.id.songs_search)
        search.doAfterTextChanged { if (songs != null) showSongs() }

        filterChip = view.findViewById(R.id.songs_filter)
        filterLabel = view.findViewById(R.id.songs_filter_label)
        filterChip.setOnClickListener { clearFilter() }

        messageContainer = view.findViewById(R.id.songs_message_container)
        message = view.findViewById(R.id.songs_message)
        permissionButton = view.findViewById(R.id.songs_permission_button)
        permissionButton.setOnClickListener { requestPermission() }

        shuffleButton = view.findViewById(R.id.songs_shuffle)
        Animations.pressable(shuffleButton)
        shuffleButton.setOnClickListener { shuffle() }
        nativeAd = NativeAds.bind(nativeAd, view.findViewById(R.id.songs_ad), NativeAdSize.SMALL, false)

        val searchBar = view.findViewById<View>(R.id.songs_search_bar)
        searchBar.setOnClickListener { focusSearch(search) }
        view.findViewById<View>(R.id.songs_sort).setOnClickListener {
            SongsMenu(
                searchBar, library,
                onLayoutChanged = { applyLayout(animate = true) },
                onSortChanged = {
                    songs = songs?.let(library.sort::apply)
                    showSongs(animate = true)
                    list.scrollToPosition(0)
                },
                onSettingsChanged = ::onPlaybackChanged
            ).show()
        }

        applyLayout(animate = false)
        MusicPlayer.addListener(this)
        onPlaybackChanged()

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
        requireContext().contentResolver.unregisterContentObserver(mediaObserver)
        executor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        artwork.shutdown()
        songs = null
        visibleSongs = emptyList()
        filter = null
        filterSort = null
        playerShown = null
        isLoading = false
        reloadPending = false
        super.onDestroyView()
    }

    override fun onPlaybackChanged() {
        if (view == null) return
        val current = MusicPlayer.current
        adapter.setPlayback(current?.id, MusicPlayer.isPlaying, library.waveformEnabled)
        val shown = current != null
        if (playerShown == shown) return
        val animate = playerShown != null
        playerShown = shown

        val offset = if (shown) -dp(MINI_PLAYER_HEIGHT - 5.5f) else 0f
        shuffleButton.animate().cancel()
        shuffleButton.scaleX = 1f
        shuffleButton.scaleY = 1f
        if (animate) {
            shuffleButton.animate().translationY(offset).setStartDelay(0).setDuration(340)
                .setInterpolator(Animations.smooth).start()
        } else {
            shuffleButton.translationY = offset
        }
        updateListPadding()
    }

    private fun applyLayout(animate: Boolean) {
        val first = layoutManager.findFirstVisibleItemPosition().coerceAtLeast(0)
        layoutManager.spanCount = library.gridSize
        adapter.setLayout(library.gridSize, library.gridStyle)
        updateListPadding()
        list.scrollToPosition(first)
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun updateListPadding() {
        val side = if (adapter.isList) 0 else dp(if (library.gridSize == 4) 5f else 4.5f).toInt()
        val top = if (adapter.isList) 0 else dp(9.5f).toInt()
        val bottom = dp(110f + if (playerShown == true) MINI_PLAYER_HEIGHT else 0f).toInt()
        list.setPadding(side, top, side, bottom)
    }

    private fun refresh() {
        if (AudioPermission.isGranted(requireContext())) {
            val loaded = songs
            if (loaded == null) {
                loadSongs()
            } else {
                val sorted = library.sort.apply(loaded)
                if (sorted != loaded) {
                    songs = sorted
                    showSongs()
                }
                onPlaybackChanged()
            }
        } else {
            showMessage(R.string.home_permission_message, true)
        }
    }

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
                songs = library.sort.apply(loaded)
                showSongs(animate = firstLoad)
                if (reloadPending) {
                    reloadPending = false
                    loadSongs()
                }
            }
        }
    }

    private fun showSongs(animate: Boolean = false) {
        val all = songs ?: return
        val query = search.text.toString().trim()
        val filtered = filter?.let { all.filter(it) } ?: all
        val scoped = filterSort?.apply(filtered) ?: filtered
        val visible = if (query.isEmpty()) scoped else scoped.filter {
            it.title.contains(query, true) || it.artist.contains(query, true) || it.album.contains(query, true)
        }
        visibleSongs = visible
        if (visible.isEmpty()) {
            showMessage(if (all.isEmpty()) R.string.home_no_songs else R.string.home_no_results, false)
            return
        }
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.songs_ad), NativeAdSize.SMALL, true)
        messageContainer.isVisible = false
        list.isVisible = true
        if (!shuffleButton.isVisible) {
            shuffleButton.isVisible = true
            shuffleButton.scaleX = 0f
            shuffleButton.scaleY = 0f
            shuffleButton.animate().scaleX(1f).scaleY(1f).setStartDelay(150).setDuration(380)
                .setInterpolator(OvershootInterpolator(1.6f))
                .withEndAction { shuffleButton.animate().setStartDelay(0) }
                .start()
        }
        adapter.submit(visible)
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun showMessage(@StringRes text: Int, showButton: Boolean) {
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.songs_ad), NativeAdSize.SMALL, false)
        list.isVisible = false
        shuffleButton.isVisible = false
        if (!messageContainer.isVisible) Animations.fadeIn(messageContainer)
        messageContainer.isVisible = true
        message.setText(text)
        permissionButton.isVisible = showButton
    }

    private fun playSong(song: Song) {
        if (MusicPlayer.current?.id == song.id) {
            MusicPlayer.toggle()
            return
        }
        MusicPlayer.play(requireContext(), visibleSongs, visibleSongs.indexOf(song))
    }

    private fun shuffle() {
        if (visibleSongs.isEmpty()) return
        shuffleButton.animate().rotationBy(360f).setStartDelay(0).setDuration(500)
            .setInterpolator(Animations.smooth).start()
        MusicPlayer.play(requireContext(), visibleSongs.shuffled(), 0)
    }

    private fun showSongOptions(song: Song) = (requireActivity() as MainActivity).showSongOptions(song)

    fun applyFilter(label: String, sort: SongSort?, predicate: (Song) -> Boolean) {
        if (view == null) return
        filter = predicate
        filterSort = sort
        filterLabel.text = label
        filterChip.isVisible = true
        Animations.fadeIn(filterChip, offsetDp = -6f)
        search.text.clear()
        showSongs(animate = true)
        list.scrollToPosition(0)
    }

    fun showAll(query: String = "") {
        if (view == null) return
        filter = null
        filterSort = null
        filterChip.isVisible = false
        search.setText(query)
        showSongs(animate = true)
        list.scrollToPosition(0)
    }

    private fun clearFilter() {
        filter = null
        filterSort = null
        filterChip.isVisible = false
        showSongs(animate = true)
        list.scrollToPosition(0)
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density
    private companion object {
        const val RELOAD_DELAY_MS = 500L
        const val MINI_PLAYER_HEIGHT = 81.5f
    }
}
