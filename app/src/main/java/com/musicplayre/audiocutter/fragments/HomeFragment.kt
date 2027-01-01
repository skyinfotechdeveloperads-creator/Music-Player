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
import android.view.inputmethod.EditorInfo
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import android.widget.FrameLayout
import com.musicplayre.audiocutter.activities.CutterActivity
import com.musicplayre.audiocutter.activities.EqualizerActivity
import com.musicplayre.audiocutter.activities.LanguageActivity
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.ui.components.HomeGridStyle
import com.musicplayre.audiocutter.adapters.HeaderAdapter
import com.musicplayre.audiocutter.adapters.HomeItemAdapter
import com.musicplayre.audiocutter.adapters.SongAdapter
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.Album
import com.musicplayre.audiocutter.models.Artist
import com.musicplayre.audiocutter.models.HomeAction
import com.musicplayre.audiocutter.models.HomeContent
import com.musicplayre.audiocutter.models.HomeData
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.components.BottomNavTab
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.dialogs.AlbumMenu
import com.musicplayre.audiocutter.ui.screens.DrawerScreen
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.focusSearch
import com.musicplayre.audiocutter.utils.hideKeyboard
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService

class HomeFragment : Fragment(R.layout.fragment_home), PlaybackListener {

    private val loadingPairs = mutableListOf<Pair<View, View>>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var executor: ExecutorService
    private lateinit var artwork: ArtworkLoader
    private lateinit var library: LibraryRepository
    private lateinit var favouritesObserver: SharedPreferences.OnSharedPreferenceChangeListener
    private lateinit var allSongsAdapter: SongAdapter

    private lateinit var list: RecyclerView
    private lateinit var search: EditText
    private lateinit var searchClear: View
    private lateinit var sections: View
    private lateinit var actionsList: View
    private lateinit var messageContainer: View
    private lateinit var message: TextView
    private lateinit var messageButton: TextView
    private lateinit var featuredTitle: TextView
    private lateinit var allSongsTitle: TextView
    private lateinit var allSongsCount: TextView
    private lateinit var homeAdWrap: View
    private var homeAd: NativeAdSlot? = null

    private var drawer: DrawerScreen? = null
    private var songs: List<Song>? = null
    private var content: HomeContent? = null
    private var playingSong: Song? = null
    private var isLoading = false
    private var reloadPending = false
    private var permissionDenied = false

    private val main get() = requireActivity() as MainActivity

    private val reload = Runnable { loadSongs(silent = true) }
    private val mediaObserver = object : ContentObserver(mainHandler) {
        override fun onChange(selfChange: Boolean) {
            mainHandler.removeCallbacks(reload)
            mainHandler.postDelayed(reload, RELOAD_DELAY_MS)
        }
    }

    private val clearSearchOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = clearSearch()
    }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (view == null) return@registerForActivityResult
            permissionDenied = !granted
            if (granted) loadSongs() else showPermissionMessage()
        }

    private val actionsAdapter = HomeItemAdapter<HomeAction>(R.layout.item_home_action, 4) { view, item ->
        view.findViewById<ImageView>(R.id.action_icon).setImageResource(item.icon)
        view.findViewById<TextView>(R.id.action_label).text = item.label
        clickable(view, { onAction(item) })
    }

    private lateinit var artistsAdapter: HomeItemAdapter<Artist>
    private lateinit var albumsAdapter: HomeItemAdapter<Album>

    private fun createArtistsAdapter(): HomeItemAdapter<Artist> {
        val style = library.homeArtistStyle
        if (style != GridStyle.NORMAL) {
            return HomeItemAdapter<Artist>(R.layout.item_home_styled, 4) { view, item ->
                artwork.loadFirst(view.findViewById(R.id.styled_image), item.artworkIds)
                view.findViewById<TextView>(R.id.styled_title).text = item.name
                val count = item.songs.size
                view.findViewById<TextView>(R.id.styled_subtitle).text =
                    if (count == 1) getString(R.string.album_song_count) else getString(R.string.album_songs_count, count)
                clickable(view, { main.openAlbum(item.asCollection()) }) { AlbumMenu(main, item.asCollection()).show(it) }
            }.apply {
                onCreate = { view ->
                    HomeGridStyle.apply(view, style, 96)
                    view.findViewById<SongArtworkView>(R.id.styled_image).setPlaceholder(R.drawable.ic_artist_placeholder)
                }
                bindPlayback = { view, item ->
                    highlight(view.findViewById(R.id.styled_title), MusicPlayer.current?.artist == item.name, style)
                }
            }
        }
        return HomeItemAdapter<Artist>(R.layout.item_home_artist, 4) { view, item ->
        val image = artworkView(view, R.id.artist_image, 0.32f)
        image.setPlaceholder(R.drawable.ic_artist_placeholder)
        artwork.loadFirst(image, item.artworkIds)
        view.findViewById<TextView>(R.id.artist_name).text = item.name
        clickable(view, { main.openAlbum(item.asCollection()) }) { AlbumMenu(main, item.asCollection()).show(it) }
    }.apply {
        bindPlayback = { view, item ->
            highlight(view.findViewById(R.id.artist_name), MusicPlayer.current?.artist == item.name)
        }
    }

    }

    private fun createAlbumsAdapter(): HomeItemAdapter<Album> {
        val style = library.homeAlbumStyle
        if (style != GridStyle.NORMAL) {
            return HomeItemAdapter<Album>(R.layout.item_home_styled, 3) { view, item ->
                artwork.loadFirst(view.findViewById(R.id.styled_image), item.artworkIds)
                view.findViewById<TextView>(R.id.styled_title).text = item.title
                view.findViewById<TextView>(R.id.styled_subtitle).text = item.artists
                clickable(view, { main.openAlbum(item) }) { AlbumMenu(main, item).show(it) }
                view.findViewById<View>(R.id.styled_play).setOnClickListener { toggleAlbum(item, it) }
            }.apply {
                onCreate = { view ->
                    HomeGridStyle.apply(view, style, 120)
                    view.findViewById<SongArtworkView>(R.id.styled_image).setPlaceholder(R.drawable.ic_album_placeholder)
                    view.findViewById<View>(R.id.styled_play).isVisible = style != GridStyle.CIRCULAR
                }
                bindPlayback = { view, item ->
                    bindAlbumPlay(view.findViewById(R.id.styled_play), item)
                    val current = MusicPlayer.current
                    highlight(view.findViewById(R.id.styled_title), current != null && item.contains(current), style)
                }
            }
        }
        return HomeItemAdapter<Album>(R.layout.item_home_album, 2) { view, item ->
        val image = artworkView(view, R.id.album_image, 0.18f)
        image.setPlaceholder(R.drawable.ic_album_placeholder)
        image.recordOffsetY = -0.14f
        artwork.loadFirst(image, item.artworkIds)
        view.findViewById<TextView>(R.id.album_title).text = item.title
        view.findViewById<TextView>(R.id.album_subtitle).text = item.artists
        clickable(view, { main.openAlbum(item) }) { AlbumMenu(main, item).show(it) }
        view.findViewById<View>(R.id.album_play).setOnClickListener { toggleAlbum(item, it) }
    }.apply {
        bindPlayback = { view, item -> bindAlbumPlay(view.findViewById(R.id.album_play), item) }
    }
    }

    private fun toggleAlbum(album: Album, button: View) {
        hideKeyboard(search)
        val current = MusicPlayer.current
        if (current != null && album.contains(current)) MusicPlayer.toggle()
        else MusicPlayer.playAll(requireContext(), album.songs, shuffled = false)
        Animations.pop(button)
    }

    private fun bindAlbumPlay(button: ImageView, album: Album) {
        val current = MusicPlayer.current
        val playing = MusicPlayer.isPlaying && current != null && album.contains(current)
        button.setImageResource(if (playing) R.drawable.ic_pause_circle else R.drawable.ic_play_circle)
        button.contentDescription = getString(if (playing) R.string.player_pause else R.string.home_play)
    }

    private val featuredAdapter = HomeItemAdapter<Song>(R.layout.item_home_favourite, 4) { view, item ->
        artwork.load(artworkView(view, R.id.song_image, 0.4f), item.id)
        view.findViewById<TextView>(R.id.song_title).text = item.title
        clickable(view, { playSong(item, content?.featured.orEmpty()) }) { main.showSongOptions(item) }
    }.apply {
        bindPlayback = { view, item ->
            val current = MusicPlayer.current?.id == item.id
            view.findViewById<SongArtworkView>(R.id.song_image).playing = current
            highlight(view.findViewById(R.id.song_title), current)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        executor = Executors.newSingleThreadExecutor()
        artwork = ArtworkLoader(requireContext())
        library = LibraryRepository(requireContext())

        list = view as RecyclerView
        list.layoutManager = LinearLayoutManager(requireContext())
        val header = LayoutInflater.from(list.context).inflate(R.layout.view_home_header, list, false)
        allSongsAdapter = SongAdapter(artwork, { playSong(it, content?.songs.orEmpty()) }, ::showSongOptions)
        list.adapter = ConcatAdapter(HeaderAdapter(header), allSongsAdapter)
        list.itemAnimator = null
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && search.hasFocus()) hideKeyboard(search)
            }
        })

        button(header, R.id.home_menu, 0.85f) { showDrawer() }
        button(header, R.id.home_settings, 0.85f) { main.openSettings() }

        search = header.findViewById(R.id.home_search)
        searchClear = header.findViewById(R.id.home_search_clear)
        header.findViewById<View>(R.id.search_content).setOnClickListener { focusSearch(search) }
        searchClear.setOnClickListener { clearSearch() }
        search.doAfterTextChanged { text ->
            val hasText = !text.isNullOrEmpty()
            if (hasText && !searchClear.isVisible) Animations.pop(searchClear)
            searchClear.isVisible = hasText
            clearSearchOnBack.isEnabled = hasText && !isHidden
            if (songs != null) showSongs()
        }
        search.setOnEditorActionListener { _, action, event ->
            val submit = action == EditorInfo.IME_ACTION_SEARCH || event?.keyCode == KeyEvent.KEYCODE_ENTER
            if (submit) hideKeyboard(search)
            submit
        }
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, clearSearchOnBack)

        sections = header.findViewById(R.id.home_sections)
        messageContainer = header.findViewById(R.id.home_message_container)
        message = header.findViewById(R.id.home_message)
        messageButton = header.findViewById(R.id.home_permission_button)
        Animations.pressable(messageButton)

        loadingPairs += header.findViewById<View>(R.id.header_content) to header.findViewById(R.id.header_shimmer)
        loadingPairs += header.findViewById<View>(R.id.search_content) to header.findViewById(R.id.search_shimmer)
        setupSectionTitle(header, R.id.artists_title, R.string.home_top_artists) { main.openTab(BottomNavTab.ARTIST) }
        setupSectionTitle(header, R.id.albums_title, R.string.home_top_album) { main.openTab(BottomNavTab.ALBUM) }
        featuredTitle = setupSectionTitle(header, R.id.favourites_title, R.string.home_favourites) {
            if (content?.showingFavourites == true) showFavourites() else showLastAdded()
        }
        allSongsTitle = setupSectionTitle(header, R.id.all_songs_title, R.string.home_all_songs) {
            main.showAllSongs(search.text.toString().trim())
        }

        allSongsCount = header.findViewById(R.id.all_songs_count)
        loadingPairs += header.findViewById<View>(R.id.all_songs_actions) to header.findViewById(R.id.all_songs_shimmer)
        button(header, R.id.home_shuffle) {
            header.findViewById<View>(R.id.home_shuffle_icon).animate().rotationBy(360f)
                .setDuration(500).setInterpolator(Animations.smooth).start()
            MusicPlayer.playAll(requireContext(), content?.songs.orEmpty(), shuffled = true)
        }
        button(header, R.id.home_play_all) {
            MusicPlayer.playAll(requireContext(), content?.songs.orEmpty(), shuffled = false)
        }

        actionsList = setupList(header, R.id.actions_list, GridLayoutManager(requireContext(), 4), actionsAdapter)
        artistsAdapter = createArtistsAdapter()
        albumsAdapter = createAlbumsAdapter()
        setupList(header, R.id.artists_list, horizontal(), artistsAdapter)
        setupList(header, R.id.albums_list, horizontal(), albumsAdapter)
        setupList(header, R.id.favourites_list, horizontal(), featuredAdapter)

        homeAdWrap = header.findViewById(R.id.home_ad_wrap)
        homeAd = NativeAds.bind(homeAd, header.findViewById(R.id.home_ad), NativeAdSize.MEDIUM, false)

        setPlayerVisible(MusicPlayer.current != null)
        setLoading(true)
        MusicPlayer.addListener(this)
        onPlaybackChanged()
        favouritesObserver = library.observeFavourites { refreshFavourites() }
        requireContext().contentResolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, mediaObserver
        )
        if (!AudioPermission.isGranted(requireContext())) permissionLauncher.launch(AudioPermission.name)
    }

    fun setPlayerVisible(shown: Boolean) {
        val scroll = view ?: return
        val extra = if (shown) 81.5f else 0f
        val bottom = ((64f + extra) * resources.displayMetrics.density).toInt()
        scroll.setPadding(scroll.paddingLeft, scroll.paddingTop, scroll.paddingRight, bottom)
    }

    fun scrollToTop() {
        if (view == null) return
        val manager = list.layoutManager as LinearLayoutManager
        if (manager.findFirstVisibleItemPosition() > SCROLL_JUMP) list.scrollToPosition(SCROLL_JUMP)
        list.smoothScrollToPosition(0)
    }

    override fun onStart() {
        super.onStart()
        if (AudioPermission.isGranted(requireContext()) && songs == null) loadSongs()
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (view == null) return
        clearSearchOnBack.isEnabled = !hidden && search.text.isNotEmpty()
        if (hidden || !AudioPermission.isGranted(requireContext())) return
        if (songs == null) {
            loadSongs()
        } else {
            refreshFavourites()
            onPlaybackChanged()
        }
    }

    fun refreshFavourites() {
        val loaded = songs ?: return
        if (view == null) return
        val updated = loaded.map { it.copy(isFavourite = library.isFavourite(it)) }
        if (updated != loaded) {
            songs = updated
            showSongs()
        }
    }

    override fun onPlaybackChanged() {
        if (view == null) return
        val current = MusicPlayer.current
        val previous = playingSong
        playingSong = current
        allSongsAdapter.setPlayback(current?.id, MusicPlayer.isPlaying, library.waveformEnabled)
        val changed = listOfNotNull(previous, current)
        if (changed.isEmpty()) return
        artistsAdapter.refreshPlayback { artist -> changed.any { it.artist == artist.name } }
        albumsAdapter.refreshPlayback { album -> changed.any(album::contains) }
        featuredAdapter.refreshPlayback { song -> changed.any { it.id == song.id } }
    }

    override fun onDestroyView() {
        drawer?.close()
        drawer = null
        homeAd?.destroy()
        homeAd = null
        MusicPlayer.removeListener(this)
        library.stopObserving(favouritesObserver)
        requireContext().contentResolver.unregisterContentObserver(mediaObserver)
        executor.shutdownNow()
        mainHandler.removeCallbacksAndMessages(null)
        artwork.shutdown()
        loadingPairs.clear()
        list.adapter = null
        songs = null
        content = null
        playingSong = null
        isLoading = false
        reloadPending = false
        super.onDestroyView()
    }

    private fun artworkView(root: View, @IdRes id: Int, scale: Float): SongArtworkView =
        root.findViewById<SongArtworkView>(id).apply {
            cornerRadius = 8 * resources.displayMetrics.density
            recordScale = scale
        }

    private fun highlight(text: TextView, active: Boolean, style: GridStyle = GridStyle.NORMAL) {
        val idle = if (style == GridStyle.GRADIENT) R.color.on_accent else R.color.white
        text.setTextColor(AppTheme.color(text.context, if (active) R.color.accent_pink else idle))
    }

    private fun clickable(root: View, onClick: () -> Unit, onLongClick: ((View) -> Unit)? = null) {
        val item = root.findViewById<View>(R.id.item_content)
        item.setOnClickListener {
            hideKeyboard(search)
            onClick()
        }
        if (onLongClick != null) {
            item.setOnLongClickListener {
                hideKeyboard(search)
                onLongClick(it)
                true
            }
        }
        Animations.pressable(item, 0.94f)
    }

    private fun button(root: View, @IdRes id: Int, scale: Float = 0.92f, onClick: () -> Unit) {
        root.findViewById<View>(id).apply {
            setOnClickListener {
                hideKeyboard(search)
                onClick()
            }
            Animations.pressable(this, scale)
        }
    }

    private fun playSong(song: Song, queue: List<Song>) {
        hideKeyboard(search)
        if (MusicPlayer.current?.id == song.id) {
            MusicPlayer.toggle()
            return
        }
        MusicPlayer.play(requireContext(), queue, queue.indexOfFirst { it.id == song.id })
    }

    private fun showSongOptions(song: Song) {
        hideKeyboard(search)
        main.showSongOptions(song)
    }

    private fun clearSearch() {
        search.text.clear()
        hideKeyboard(search)
    }

    private fun onAction(action: HomeAction) {
        if (!AudioPermission.isGranted(requireContext())) return requestPermission()
        when (action.icon) {
            R.drawable.ic_action_songs -> main.showAllSongs()
            R.drawable.ic_action_last_added -> showLastAdded()
            R.drawable.ic_action_mp3_cutter -> showCutter()
            R.drawable.ic_action_favourites -> showFavourites()
        }
    }

    private fun showCutter() {
        if (!AudioPermission.isGranted(requireContext())) return requestPermission()
        if (songs.isNullOrEmpty()) return toast(R.string.home_no_songs)
        CutterActivity.open(requireContext())
    }

    private fun showLastAdded() {
        if (songs.isNullOrEmpty()) return toast(R.string.home_no_songs)
        main.showFilteredSongs(getString(R.string.sort_recent), SongSort.RECENT) { true }
    }

    private fun showFavourites() {
        if (!AudioPermission.isGranted(requireContext())) return requestPermission()
        if (songs.orEmpty().none(library::isFavourite)) return toast(R.string.no_favourites)
        val repo = library
        main.showFilteredSongs(getString(R.string.home_favourites)) { repo.isFavourite(it) }
    }

    private fun showDrawer() {
        drawer = DrawerScreen(
            main,
            DrawerScreen.Actions(
                onHome = {
                    clearSearch()
                    scrollToTop()
                },
                onCutter = ::showCutter,
                onEqualizer = { EqualizerActivity.open(requireContext()) },
                onFavourite = ::showFavourites,
                onLanguage = {
                    startActivity(LanguageActivity.fromSettings(requireContext()))
                },
                onSettings = { main.openSettings() },
                onStartPlaying = {
                    val all = content?.songs.orEmpty()
                    if (all.isEmpty()) toast(R.string.home_no_songs)
                    else MusicPlayer.playAll(requireContext(), all, shuffled = false)
                }
            )
        ).also { it.show() }
    }

    fun onSettingsChanged() {
        if (view == null) return
        if (songs != null) showSongs()
        onPlaybackChanged()
    }

    private fun toast(@StringRes text: Int) = Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()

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

    private fun loadSongs(silent: Boolean = false) {
        val context = context ?: return
        if (!AudioPermission.isGranted(context)) return
        if (isLoading) {
            reloadPending = true
            return
        }
        isLoading = true
        if (!silent || songs == null) {
            messageContainer.isVisible = false
            sections.isVisible = true
            setLoading(true)
            actionsAdapter.showLoading()
            artistsAdapter.showLoading()
            albumsAdapter.showLoading()
            featuredAdapter.showLoading()
            allSongsAdapter.replace(null)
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
                val changed = loaded != songs || !silent
                songs = loaded
                if (changed) {
                    showHeader()
                    showSongs()
                }
                if (reloadPending) {
                    reloadPending = false
                    loadSongs(silent = true)
                }
            }
        }
    }

    private fun showHeader() {
        actionsAdapter.submit(HomeData.actions)
        setLoading(false)
    }

    private fun showSongs() {
        val all = songs ?: return
        val query = search.text.toString().trim()
        val result = HomeData.build(all, query, library.sort)
        actionsList.isVisible = query.isEmpty()
        val showAd = query.isEmpty() && result.songs.isNotEmpty()
        homeAdWrap.isVisible = showAd
        homeAd = NativeAds.bind(homeAd, homeAdWrap.findViewById(R.id.home_ad), NativeAdSize.MEDIUM, showAd)
        content = result
        if (result.songs.isEmpty()) {
            if (all.isEmpty()) showMessage(R.string.home_no_songs)
            else showMessage(R.string.home_no_results, R.string.home_search_clear, ::clearSearch)
            return
        }
        messageContainer.isVisible = false
        sections.isVisible = true
        featuredTitle.setText(if (result.showingFavourites) R.string.home_favourites else R.string.home_recently_added)
        allSongsTitle.setText(if (query.isEmpty()) R.string.home_all_songs else R.string.home_search_results)
        val count = result.songs.size
        allSongsCount.text = if (count == 1) getString(R.string.album_song_count)
        else getString(R.string.album_songs_count, count)
        artistsAdapter.submit(result.artists)
        albumsAdapter.submit(result.albums)
        featuredAdapter.submit(result.featured)
        allSongsAdapter.replace(result.songs)
    }

    private fun showPermissionMessage() {
        showHeader()
        showMessage(R.string.home_permission_message, R.string.home_permission_allow, ::requestPermission)
    }

    private fun showMessage(@StringRes text: Int, @StringRes action: Int? = null, onAction: () -> Unit = {}) {
        homeAdWrap.isVisible = false
        homeAd = NativeAds.bind(homeAd, homeAdWrap.findViewById(R.id.home_ad), NativeAdSize.MEDIUM, false)
        sections.isVisible = false
        allSongsAdapter.replace(emptyList())
        if (!messageContainer.isVisible) Animations.fadeIn(messageContainer)
        messageContainer.isVisible = true
        message.setText(text)
        messageButton.isVisible = action != null
        if (action != null) {
            messageButton.setText(action)
            messageButton.setOnClickListener { onAction() }
        }
    }

    private fun horizontal() = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)

    private fun setupList(
        root: View,
        @IdRes id: Int,
        manager: RecyclerView.LayoutManager,
        adapter: RecyclerView.Adapter<*>
    ): RecyclerView =
        root.findViewById<RecyclerView>(id).apply {
            layoutManager = manager
            this.adapter = adapter
            itemAnimator = null
            isNestedScrollingEnabled = false
        }

    private fun setupSectionTitle(root: View, @IdRes id: Int, @StringRes title: Int, onMore: () -> Unit): TextView {
        val section = root.findViewById<View>(id)
        val text = section.findViewById<TextView>(R.id.section_title)
        text.setText(title)
        button(section, R.id.section_content, 0.97f, onMore)
        loadingPairs += section.findViewById<View>(R.id.section_content) to section.findViewById(R.id.section_shimmer)
        return text
    }

    private fun setLoading(loading: Boolean) {
        if (loading && ::homeAdWrap.isInitialized) {
            homeAdWrap.isVisible = false
            homeAd = NativeAds.bind(homeAd, homeAdWrap.findViewById(R.id.home_ad), NativeAdSize.MEDIUM, false)
        }
        loadingPairs.forEach { (content, shimmer) ->
            content.isInvisible = loading
            shimmer.isVisible = loading
        }
    }

    private companion object {
        const val RELOAD_DELAY_MS = 500L
        const val SCROLL_JUMP = 12
    }
}
