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
import com.musicplayre.audiocutter.models.Artist
import com.musicplayre.audiocutter.models.GridStyle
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

class ArtistFragment : Fragment(R.layout.fragment_artist), PlaybackListener {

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

    private var artists: List<Artist>? = null
    private var byName: Map<String, Artist> = emptyMap()
    private var visibleArtists: List<Artist> = emptyList()
    private var isLoading = false
    private var reloadPending = false
    private var permissionDenied = false
    private var playerShown: Boolean? = null

    private val main get() = requireActivity() as MainActivity

    private val reload = Runnable { loadArtists() }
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
            if (granted) loadArtists() else showMessage(R.string.home_permission_message, true)
        }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        artwork = ArtworkLoader(requireContext())
        library = LibraryRepository(requireContext())
        adapter = SongAdapter(artwork, ::openArtist, ::showArtistOptions).apply {
            artists = true
            albumArtwork = { item -> byName[item.title]?.artworkIds ?: listOf(item.id) }
        }

        list = view.findViewById(R.id.artists_list)
        layoutManager = GridLayoutManager(requireContext(), library.artistGridSize)
        list.layoutManager = layoutManager
        list.adapter = adapter
        list.itemAnimator = null
        list.layoutAnimation = AnimationUtils.loadLayoutAnimation(requireContext(), R.anim.layout_rise)

        search = view.findViewById(R.id.artists_search)
        search.doAfterTextChanged { if (artists != null) showArtists() }
        nativeAd = NativeAds.bind(nativeAd, view.findViewById(R.id.artists_ad), NativeAdSize.MEDIUM, false)

        messageContainer = view.findViewById(R.id.artists_message_container)
        message = view.findViewById(R.id.artists_message)
        permissionButton = view.findViewById(R.id.artists_permission_button)
        permissionButton.setOnClickListener { requestPermission() }

        shuffleButton = view.findViewById(R.id.artists_shuffle)
        Animations.pressable(shuffleButton)
        shuffleButton.setOnClickListener { shuffle() }

        searchBar = view.findViewById(R.id.artists_search_bar)
        searchBar.setOnClickListener { focusSearch(search) }
        view.findViewById<View>(R.id.artists_sort).setOnClickListener {
            SongsMenu(
                searchBar, library,
                onLayoutChanged = { applyLayout(animate = true) },
                onSortChanged = {
                    showArtists(animate = true)
                    list.scrollToPosition(0)
                },
                onSettingsChanged = ::onPlaybackChanged,
                artists = true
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
        if (artists == null && AudioPermission.isGranted(requireContext())) loadArtists()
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
        artists = null
        byName = emptyMap()
        visibleArtists = emptyList()
        playerShown = null
        isLoading = false
        reloadPending = false
        super.onDestroyView()
    }

    override fun onPlaybackChanged() {
        if (view == null) return
        val current = MusicPlayer.current
        val playingItem = current?.let { byName[it.artist]?.songs?.first()?.id }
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
        layoutManager.spanCount = library.artistGridSize
        adapter.setLayout(library.artistGridSize, GridStyle.NORMAL)
        updateListPadding()
        list.scrollToPosition(first)
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun updateListPadding() {
        val side = if (adapter.isList) 0 else dp(4f).toInt()
        val top = if (adapter.isList) 0 else dp(9.5f).toInt()
        val bottom = dp(110f + if (playerShown == true) MINI_PLAYER_HEIGHT else 0f).toInt()
        list.setPadding(side, top, side, bottom)
    }

    private fun refresh() {
        if (AudioPermission.isGranted(requireContext())) {
            if (artists == null) loadArtists()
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

    private fun loadArtists() {
        val context = context ?: return
        if (!AudioPermission.isGranted(context)) return
        if (isLoading) {
            reloadPending = true
            return
        }
        isLoading = true
        if (artists == null) {
            messageContainer.isVisible = false
            list.isVisible = true
            adapter.showLoading()
        }

        val repository = SongRepository(context.applicationContext)
        executor.execute {
            val loaded = try {
                Artist.from(repository.loadSongs())
            } catch (e: SecurityException) {
                emptyList()
            }
            mainHandler.post {
                if (view == null) return@post
                isLoading = false
                val firstLoad = artists == null
                artists = loaded
                byName = loaded.associateBy { it.name }
                showArtists(animate = firstLoad)
                onPlaybackChanged()
                if (reloadPending) {
                    reloadPending = false
                    loadArtists()
                }
            }
        }
    }

    private fun showArtists(animate: Boolean = false) {
        val all = artists ?: return
        val query = search.text.toString().trim()
        val sorted = library.artistSort.apply(all)
        val visible = if (query.isEmpty()) sorted else sorted.filter { it.name.contains(query, true) }
        visibleArtists = visible
        if (visible.isEmpty()) {
            showMessage(if (all.isEmpty()) R.string.artists_empty else R.string.home_no_results, false)
            return
        }
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.artists_ad), NativeAdSize.MEDIUM, true)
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
        adapter.submit(visible.map { artist ->
            val count = artist.songs.size
            val label = if (count == 1) getString(R.string.album_song_count)
            else getString(R.string.album_songs_count, count)
            artist.songs.first().copy(title = artist.name, artist = label)
        })
        if (animate) list.scheduleLayoutAnimation()
    }

    private fun showMessage(@StringRes text: Int, showButton: Boolean) {
        nativeAd = NativeAds.bind(nativeAd, view?.findViewById(R.id.artists_ad), NativeAdSize.MEDIUM, false)
        list.isVisible = false
        shuffleButton.isVisible = false
        if (!messageContainer.isVisible) Animations.fadeIn(messageContainer)
        messageContainer.isVisible = true
        message.setText(text)
        permissionButton.isVisible = showButton
    }

    private fun openArtist(item: Song) {
        byName[item.title]?.let { main.openAlbum(it.asCollection()) }
    }

    private fun showArtistOptions(item: Song) {
        val artist = byName[item.title] ?: return
        val anchor = layoutManager.findViewByPosition(visibleArtists.indexOf(artist)) ?: searchBar
        AlbumMenu(main, artist.asCollection()).show(anchor)
    }

    private fun shuffle() {
        val songs = visibleArtists.flatMap { it.songs }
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
