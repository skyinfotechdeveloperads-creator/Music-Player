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
import com.musicplayre.audiocutter.models.Album
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.dialogs.AlbumMenu
import com.musicplayre.audiocutter.ui.dialogs.SongsMenu
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.focusSearch
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService

class AlbumFragment : Fragment(R.layout.fragment_album), PlaybackListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var executor: ExecutorService
    private lateinit var artwork: ArtworkLoader
    private lateinit var library: LibraryRepository
    private lateinit var adapter: SongAdapter
    private lateinit var layoutManager: GridLayoutManager
    private lateinit var list: RecyclerView
    private lateinit var search: EditText
    private lateinit var searchBar: View
    private lateinit var shuffleButton: View
    private lateinit var messageContainer: View
    private lateinit var message: TextView
    private lateinit var permissionButton: View
    private var nativeAd: NativeAdSlot? = null

    private var albums: List<Album>? = null
    private var byId: Map<Long, Album> = emptyMap()
    private var visibleAlbums: List<Album> = emptyList()
    private var isLoading = false
    private var reloadPending = false
    private var permissionDenied = false
    private var playerShown: Boolean? = null

    private val main get() = requireActivity() as MainActivity

    private val reload = Runnable { loadAlbums() }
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
            if (granted) loadAlbums() else showMessage(R.string.home_permission_message, true)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        artwork = ArtworkLoader(requireContext())
        library = LibraryRepository(requireContext())
        adapter = SongAdapter(artwork, ::openAlbum, ::showAlbumOptions).apply {
            albumArtwork = { item -> byId[item.albumId]?.artworkIds ?: listOf(item.id) }
        }

        list = view.findViewById(R.id.albums_list)
        layoutManager = GridLayoutManager(requireContext(), library.albumGridSize)
        list.layoutManager = layoutManager
        list.adapter = adapter
        list.itemAnimator = null
        list.layoutAnimation = AnimationUtils.loadLayoutAnimation(requireContext(), R.anim.layout_rise)

        search = view.findViewById(R.id.albums_search)
        search.doAfterTextChanged { if (albums != null) showAlbums() }
        nativeAd = NativeAds.bind(nativeAd, view.findViewById(R.id.albums_ad), NativeAdSize.MEDIUM, false)

        messageContainer = view.findViewById(R.id.albums_message_container)
        message = view.findViewById(R.id.albums_message)
        permissionButton = view.findViewById(R.id.albums_permission_button)
        permissionButton.setOnClickListener { requestPermission() }

        shuffleButton = view.findViewById(R.id.albums_shuffle)
        Animations.pressable(shuffleButton)
        shuffleButton.setOnClickListener { shuffle() }

        searchBar = view.findViewById(R.id.albums_search_bar)
        searchBar.setOnClickListener { focusSearch(search) }
        view.findViewById<View>(R.id.albums_sort).setOnClickListener {
            SongsMenu(
                searchBar, library,
                onLayoutChanged = { applyLayout(animate = true) },
                onSortChanged = {
                    showAlbums(animate = true)
                    list.scrollToPosition(0)
                },
                onSettingsChanged = ::onPlaybackChanged,
                albums = true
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
        if (albums == null && AudioPermission.isGranted(requireContext())) loadAlbums()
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
        albums = null
        byId = emptyMap()
        visibleAlbums = emptyList()
        playerShown = null
        isLoading = false
        reloadPending = false
        super.onDestroyView()
    }

    override fun onPlaybackChanged() {
        if (view == null) return
        val current = MusicPlayer.current
        val playingItem = current?.let { byId[it.albumId]?.songs?.first()?.id }
        adapter.setPlayback(playingItem, MusicPlayer.isPlaying, library.waveformEnabled)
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
        layoutManager.spanCount = library.albumGridSize
        adapter.setLayout(library.albumGridSize, library.albumGridStyle)
        updateListPadding()
        list.scrollToPosition(first)
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun updateListPadding() {
        val side = if (adapter.isList) 0 else dp(if (library.albumGridSize == 4) 5f else 4.5f).toInt()
        val top = if (adapter.isList) 0 else dp(8f).toInt()
        val bottom = dp(110f + if (playerShown == true) MINI_PLAYER_HEIGHT else 0f).toInt()
        list.setPadding(side, top, side, bottom)
    }

    private fun refresh() {
        if (AudioPermission.isGranted(requireContext())) {
            if (albums == null) loadAlbums()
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

    private fun loadAlbums() {
        val context = context ?: return
        if (!AudioPermission.isGranted(context)) return
        if (isLoading) {
            reloadPending = true
            return
        }
        isLoading = true
        if (albums == null) {
            messageContainer.isVisible = false
            list.isVisible = true
            adapter.showLoading()
        }

        val repository = SongRepository(context.applicationContext)
        executor.execute {
            val loaded = try {
                Album.from(repository.loadSongs())
            } catch (e: SecurityException) {
                emptyList()
            }
            mainHandler.post {
                if (view == null) return@post
                isLoading = false
                val firstLoad = albums == null
                albums = loaded
                byId = loaded.associateBy { it.id }
                showAlbums(animate = firstLoad)
                onPlaybackChanged()
                if (reloadPending) {
                    reloadPending = false
                    loadAlbums()
                }
            }
        }
    }

    private fun showAlbums(animate: Boolean = false) {
        val all = albums ?: return
        val query = search.text.toString().trim()
        val sorted = Album.sort(all, library.albumSort)
        val visible = if (query.isEmpty()) sorted else sorted.filter { album ->
            album.title.contains(query, true) || album.songs.any { it.artist.contains(query, true) }
        }
        visibleAlbums = visible
        if (visible.isEmpty()) {
            showMessage(if (all.isEmpty()) R.string.albums_empty else R.string.home_no_results, false)
            return
        }
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.albums_ad), NativeAdSize.MEDIUM, true)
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
        adapter.submit(visible.map { it.asItem() })
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun showMessage(@StringRes text: Int, showButton: Boolean) {
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.albums_ad), NativeAdSize.MEDIUM, false)
        list.isVisible = false
        shuffleButton.isVisible = false
        if (!messageContainer.isVisible) Animations.fadeIn(messageContainer)
        messageContainer.isVisible = true
        message.setText(text)
        permissionButton.isVisible = showButton
    }

    private fun openAlbum(item: Song) {
        byId[item.albumId]?.let { main.openAlbum(it) }
    }

    private fun showAlbumOptions(item: Song) {
        val album = byId[item.albumId] ?: return
        val position = visibleAlbums.indexOf(album)
        val anchor = layoutManager.findViewByPosition(position) ?: searchBar
        AlbumMenu(main, album).show(anchor)
    }

    private fun shuffle() {
        val songs = visibleAlbums.flatMap { it.songs }
        if (songs.isEmpty()) return
        shuffleButton.animate().rotationBy(360f).setStartDelay(0).setDuration(500)
            .setInterpolator(Animations.smooth).start()
        MusicPlayer.playAll(requireContext(), songs, shuffled = true)
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private companion object {
        const val RELOAD_DELAY_MS = 500L
        const val MINI_PLAYER_HEIGHT = 81.5f
    }
}
