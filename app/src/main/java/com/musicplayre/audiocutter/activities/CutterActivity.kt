package com.musicplayre.audiocutter.activities

import android.annotation.SuppressLint
import android.app.RecoverableSecurityException
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.inputmethod.EditorInfo
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.ads.InterstitialAdManager
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.adapters.CutterAdapter
import com.musicplayre.audiocutter.adapters.CutterAdapter.Entry
import com.musicplayre.audiocutter.adapters.CutterAdapter.Mode
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.Album
import com.musicplayre.audiocutter.models.Artist
import com.musicplayre.audiocutter.models.ArtistSort
import com.musicplayre.audiocutter.models.PlaylistEntry
import com.musicplayre.audiocutter.models.PlaylistSort
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.AudioFileRepository
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.SongRepository
import com.musicplayre.audiocutter.ui.components.TrimWaveformView
import com.musicplayre.audiocutter.ui.dialogs.OverlayDialog
import com.musicplayre.audiocutter.ui.dialogs.PlayerDialogs
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.AudioPermission
import com.musicplayre.audiocutter.utils.focusSearch
import com.musicplayre.audiocutter.utils.MusicPlayer
import com.musicplayre.audiocutter.utils.WaveformLoader
import java.util.concurrent.Executors

/** Mp3 cutter flow: choose a song, trim it and manage saved clips. */
class CutterActivity : com.musicplayre.audiocutter.activities.BaseActivity(),
    com.musicplayre.audiocutter.listeners.PlaybackListener {

    private class Page(val title: String, val view: View, val onLeave: () -> Unit = {})

    private lateinit var library: com.musicplayre.audiocutter.repository.LibraryRepository
    private lateinit var files: com.musicplayre.audiocutter.repository.AudioFileRepository
    private lateinit var artwork: com.musicplayre.audiocutter.utils.ArtworkLoader
    private lateinit var dialogs: com.musicplayre.audiocutter.ui.dialogs.PlayerDialogs
    private lateinit var content: FrameLayout
    private lateinit var title: TextView
    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private val pages = mutableListOf<Page>()
    private var songs: List<com.musicplayre.audiocutter.models.Song>? = null
    private var creationsAdapter: com.musicplayre.audiocutter.adapters.CutterAdapter? = null
    private var creationsAd: NativeAdSlot? = null
    private var creations: List<com.musicplayre.audiocutter.models.Song> = emptyList()
    private var editor: Editor? = null

    private val deleteLauncher = registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        if (it.resultCode == RESULT_OK) toast(R.string.cutter_deleted)
        loadCreations()
    }

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = goBack()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cutter)
        library = LibraryRepository(this)
        files = AudioFileRepository(
            applicationContext
        )
        artwork = ArtworkLoader(this)
        dialogs = PlayerDialogs(this)
        MusicPlayer.init(this)
        content = findViewById(R.id.cutter_content)
        title = findViewById(R.id.toolbar_title)
        findViewById<View>(R.id.toolbar_back).setOnClickListener { goBack() }
        onBackPressedDispatcher.addCallback(this, back)
        MusicPlayer.addListener(this)
        showMenu()
        loadSongs()
        InterstitialAdManager.preload(this)
    }

    override fun onStop() {
        editor?.stopPreview()
        super.onStop()
    }

    override fun onDestroy() {
        _root_ide_package_.com.musicplayre.audiocutter.utils.MusicPlayer.removeListener(this)
        pages.forEach { it.onLeave() }
        executor.shutdownNow()
        handler.removeCallbacksAndMessages(null)
        artwork.shutdown()
        super.onDestroy()
    }

    override fun onPlaybackChanged() {
        val current = _root_ide_package_.com.musicplayre.audiocutter.utils.MusicPlayer.current?.id
        creationsAdapter?.setActive(creations.indexOfFirst { it.id == current })
    }

    private fun loadSongs(then: ((List<Song>) -> Unit)? = null) {
        songs?.let { then?.invoke(it); return }
        if (!AudioPermission.isGranted(this)) {
            songs = emptyList()
            then?.invoke(emptyList())
            return
        }
        val repository = SongRepository(
            applicationContext
        )
        executor.execute {
            val loaded = try { SongSort.TITLE.apply(repository.loadSongs()) } catch (e: SecurityException) { emptyList() }
            handler.post {
                songs = loaded
                then?.invoke(loaded)
            }
        }
    }

    private fun push(page: Page) {
        pages.lastOrNull()?.view?.isVisible = false
        pages += page
        content.addView(page.view)
        title.text = page.title
        Animations.fadeIn(page.view, offsetDp = 12f)
    }

    private fun goBack() {
        if (pages.size <= 1) {
            finish()
            return
        }
        val page = pages.removeAt(pages.lastIndex)
        page.onLeave()
        content.removeView(page.view)
        val previous = pages.last()
        previous.view.isVisible = true
        title.text = previous.title
        Animations.fadeIn(previous.view, offsetDp = -8f)
    }

    private fun inflate(layout: Int): View = layoutInflater.inflate(layout, content, false)

    private fun showMenu() {
        val view = inflate(R.layout.view_cutter_menu)
        val items = view.findViewById<LinearLayout>(R.id.cutter_menu_items)
        fun add(@DrawableRes icon: Int, @StringRes label: Int, action: (List<Song>) -> Unit) {
            val row = layoutInflater.inflate(R.layout.item_option, items, false)
            row.findViewById<ImageView>(R.id.option_icon).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.bottom_nav_inactive))
            }
            row.findViewById<TextView>(R.id.option_title).apply {
                setText(label)
                textSize = 13.5f
            }
            row.setOnClickListener { loadSongs(action) }
            items.addView(row)
            items.addView(View(this).apply {
                setBackgroundColor(ContextCompat.getColor(context, R.color.setting_divider))
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)).apply {
                marginStart = dp(16)
                marginEnd = dp(21)
            })
        }
        add(R.drawable.ic_nav_songs, R.string.nav_songs) { showSongs(it) }
        add(R.drawable.ic_nav_album, R.string.nav_album, ::showAlbums)
        add(R.drawable.ic_nav_playlist, R.string.nav_playlist, ::showPlaylists)
        add(R.drawable.ic_nav_artist, R.string.nav_artist, ::showArtists)
        view.findViewById<View>(R.id.cutter_creations).apply {
            setOnClickListener { showCreations() }
            Animations.pressable(this)
        }
        val ad = NativeAds.show(view.findViewById(R.id.cutter_menu_ad), NativeAdSize.MEDIUM)
        push(Page(getString(R.string.cutter_title), view) { ad?.destroy() })
    }

    private fun listPage(title: String, adapter: CutterAdapter, entries: List<Entry>, @StringRes empty: Int, onLeave: () -> Unit = {}): View {
        val view = inflate(R.layout.view_cutter_list)
        view.findViewById<RecyclerView>(R.id.cutter_list).apply {
            layoutManager = LinearLayoutManager(this@CutterActivity)
            this.adapter = adapter
            itemAnimator = null
        }
        adapter.submit(entries)
        view.findViewById<TextView>(R.id.cutter_empty).apply {
            setText(empty)
            isVisible = entries.isEmpty()
        }
        val ad = NativeAds.bind(null, view.findViewById(R.id.cutter_ad), NativeAdSize.SMALL, entries.isNotEmpty())
        push(Page(title, view) {
            ad?.destroy()
            onLeave()
        })
        return view
    }

    private fun showSongs(list: List<Song>) {
        val adapter = CutterAdapter(artwork, Mode.SONG, { showEditor(list, it) })
        listPage(getString(R.string.cutter_select_song), adapter, list.map { Entry(it.title, it.artist, listOf(it.id)) }, R.string.home_no_songs)
    }

    private fun showAlbums(all: List<Song>) {
        val albums = Album.sort(Album.from(all), SongSort.TITLE)
        val adapter = CutterAdapter(artwork, Mode.ALBUM, { showSongs(albums[it].songs) })
        listPage(getString(R.string.cutter_select_album), adapter, albums.map { Entry(it.title, it.artist, it.artworkIds) }, R.string.home_no_songs)
    }

    private fun showArtists(all: List<Song>) {
        val artists = ArtistSort.NAME.apply(Artist.from(all))
        val adapter = CutterAdapter(artwork, Mode.ARTIST, { showSongs(artists[it].songs) })
        listPage(getString(R.string.cutter_select_artist), adapter, artists.map { Entry(it.name, count(it.songs.size), it.artworkIds) }, R.string.home_no_songs)
    }

    private fun showPlaylists(all: List<Song>) {
        val byId = all.associateBy { it.id }
        val playlists = PlaylistSort.NAME.apply(
            library.playlists().mapIndexed { i, p -> PlaylistEntry(p.name, p.songIds.mapNotNull(byId::get), i) }
                .filter { it.songs.isNotEmpty() }
        )
        val adapter = CutterAdapter(artwork, Mode.PLAYLIST, { showSongs(playlists[it].songs) })
        listPage(getString(R.string.cutter_select_playlist), adapter, playlists.map { Entry(it.name, count(it.songs.size), emptyList()) }, R.string.cutter_no_playlists)
    }

    private fun count(n: Int) = if (n == 1) getString(R.string.album_song_count) else getString(R.string.album_songs_count, n)

    private fun showEditor(list: List<Song>, index: Int) {
        val next = Editor(list, index)
        editor = next
        push(Page(getString(R.string.cutter_title), next.view) {
            next.release()
            if (editor === next) editor = null
        })
    }

    private fun showCreations() {
        val adapter = CutterAdapter(artwork, Mode.CREATION, { index ->
            val song = creations[index]
            if (MusicPlayer.current?.id == song.id) MusicPlayer.toggle() else MusicPlayer.play(this, creations, index)
        }, ::showCreationOptions)
        creationsAdapter = adapter
        creations = emptyList()
        val view = listPage(getString(R.string.cutter_creations), adapter, emptyList(), R.string.cutter_no_creations) {
            creationsAdapter = null
            creationsAd?.destroy()
            creationsAd = null
        }
        view.findViewById<View>(R.id.cutter_empty).isVisible = false
        view.findViewById<View>(R.id.cutter_ad).isVisible = false
        loadCreations()
    }

    private fun loadCreations() {
        val adapter = creationsAdapter ?: return
        executor.execute {
            val loaded = files.creations(library.creations)
            handler.post {
                if (creationsAdapter !== adapter) return@post
                creations = loaded
                adapter.submit(loaded.map { Entry(it.title, null, listOf(it.id)) })
                val page = pages.lastOrNull()?.view
                page?.findViewById<View>(R.id.cutter_empty)?.isVisible = loaded.isEmpty()
                creationsAd = NativeAds.bind(
                    creationsAd,
                    page?.findViewById(R.id.cutter_ad),
                    NativeAdSize.SMALL,
                    loaded.isNotEmpty()
                )
                onPlaybackChanged()
            }
        }
    }

    private fun showCreationOptions(index: Int) {
        val song = creations.getOrNull(index) ?: return
        dialogs.showSheet(listOf(
            PlayerDialogs.Item(getString(R.string.song_share)) {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "audio/*"
                    putExtra(Intent.EXTRA_STREAM, files.uri(song))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, song.title))
            },
            PlayerDialogs.Item(getString(R.string.delete)) { deleteCreation(song) }
        ))
    }

    private fun deleteCreation(song: Song) {
        if (MusicPlayer.current?.id == song.id) MusicPlayer.stop()
        try {
            if (files.delete(song)) {
                library.creations = library.creations - song.id
                toast(R.string.cutter_deleted)
            } else {
                toast(R.string.cutter_delete_failed)
            }
            loadCreations()
        } catch (e: SecurityException) {
            val sender = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    MediaStore.createDeleteRequest(contentResolver, listOf(files.uri(song))).intentSender
                e is RecoverableSecurityException -> e.userAction.actionIntent.intentSender
                else -> null
            }
            if (sender != null) deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
            else toast(R.string.cutter_delete_failed)
        }
    }

    private inner class Editor(private val list: List<Song>, private var index: Int) {
        val view = inflate(R.layout.view_cutter_editor)
        private val wave: TrimWaveformView = view.findViewById(R.id.editor_wave)
        private val playIcon: ImageView = view.findViewById(R.id.editor_play_icon)
        private val play: View = view.findViewById(R.id.editor_play)
        private val done: TextView = view.findViewById(R.id.editor_done)
        private val music: View = view.findViewById(R.id.editor_music)
        private val ringtone: View = view.findViewById(R.id.editor_ringtone)
        private var asRingtone = false
        private var preview: MediaPlayer? = null
        private var prepared = false
        @Volatile private var request = 0
        private val song get() = list[index]

        private val ticker = object : Runnable {
            override fun run() {
                val media = preview ?: return
                if (!prepared) return
                val position = media.currentPosition
                if (position >= wave.end) {
                    stopPreview()
                    return
                }
                wave.playhead = position
                handler.postDelayed(this, 40)
            }
        }

        init {
            val start = view.findViewById<View>(R.id.editor_start)
            val end = view.findViewById<View>(R.id.editor_end)
            val startValue = start.findViewById<TextView>(R.id.step_value)
            val endValue = end.findViewById<TextView>(R.id.step_value)
            bindStep(start, R.string.cutter_start_label) { delta ->
                wave.setRange((wave.start + delta).coerceAtMost(wave.end - wave.minLength), wave.end)
            }
            bindStep(end, R.string.cutter_end_label) { delta -> wave.setRange(wave.start, wave.end + delta) }
            wave.onRangeChanged = { from, to ->
                startValue.text = TrimWaveformView.format(from)
                endValue.text = TrimWaveformView.format(to)
                if (preview != null) stopPreview()
            }

            val previous = view.findViewById<View>(R.id.editor_previous)
            val next = view.findViewById<View>(R.id.editor_next)
            previous.setOnClickListener { select((index - 1 + list.size) % list.size) }
            next.setOnClickListener { select((index + 1) % list.size) }
            play.setOnClickListener { if (preview != null) stopPreview() else startPreview() }
            listOf(previous, next, play).forEach { Animations.pressable(it, 0.86f) }

            bindOutput(music, R.drawable.ic_music_note, R.string.cutter_music, false)
            bindOutput(ringtone, R.drawable.ic_ringtone, R.string.cutter_ringtone, true)
            updateOutput()
            done.setOnClickListener { askName() }
            Animations.pressable(done)
            select(index)
        }

        private fun select(position: Int) {
            stopPreview()
            index = position
            val current = song
            view.findViewById<TextView>(R.id.editor_title).text = current.title
            view.findViewById<TextView>(R.id.editor_subtitle).text =
                getString(R.string.cutter_subtitle, current.artist, TrimWaveformView.format(current.duration.toInt()))
            wave.setDuration(current.duration.toInt())
            wave.setRange(wave.start, wave.end)
            wave.levels = FloatArray(TrimWaveformView.BARS) { 0.12f }
            val id = ++request
            val app = applicationContext
            Thread {
                val levels = WaveformLoader.load(app, current, TrimWaveformView.BARS) { id != request }
                handler.post {
                    if (id == request && levels != null) {
                        wave.levels = levels
                        Animations.fadeIn(wave, offsetDp = 0f)
                    }
                }
            }.start()
        }

        @SuppressLint("ClickableViewAccessibility")
        private fun bindStep(card: View, @StringRes label: Int, onStep: (Int) -> Unit) {
            card.findViewById<TextView>(R.id.step_label).setText(label)
            listOf(R.id.step_minus to -STEP_MS, R.id.step_plus to STEP_MS).forEach { (id, delta) ->
                val button = card.findViewById<View>(id)
                var count = 0
                val repeat = object : Runnable {
                    override fun run() {
                        count++
                        onStep(if (count > 12) delta * 5 else delta)
                        handler.postDelayed(this, 70)
                    }
                }
                button.setOnClickListener { onStep(delta) }
                button.setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            count = 0
                            v.isPressed = true
                            handler.postDelayed(repeat, 400)
                        }
                        MotionEvent.ACTION_UP -> {
                            v.isPressed = false
                            handler.removeCallbacks(repeat)
                            if (count == 0) v.performClick()
                        }
                        MotionEvent.ACTION_CANCEL -> {
                            v.isPressed = false
                            handler.removeCallbacks(repeat)
                        }
                    }
                    true
                }
            }
        }

        private fun bindOutput(chip: View, @DrawableRes icon: Int, @StringRes label: Int, isRingtone: Boolean) {
            chip.findViewById<ImageView>(R.id.output_icon).setImageResource(icon)
            chip.findViewById<TextView>(R.id.output_label).setText(label)
            chip.setOnClickListener {
                asRingtone = isRingtone
                updateOutput()
            }
            Animations.pressable(chip)
        }

        private fun updateOutput() {
            listOf(music to !asRingtone, ringtone to asRingtone).forEach { (chip, selected) ->
                chip.isSelected = selected
                val color = AppTheme.color(this@CutterActivity, if (selected) R.color.accent_pink else R.color.white)
                chip.findViewById<ImageView>(R.id.output_icon).imageTintList = ColorStateList.valueOf(color)
                chip.findViewById<TextView>(R.id.output_label).setTextColor(color)
            }
        }

        private fun startPreview() {
            if (MusicPlayer.isPlaying) MusicPlayer.toggle()
            val media = MediaPlayer()
            preview = media
            prepared = false
            try {
                media.setDataSource(this@CutterActivity, files.uri(song))
                media.setOnPreparedListener {
                    if (preview !== it) return@setOnPreparedListener
                    prepared = true
                    it.seekTo(wave.start.toLong(), MediaPlayer.SEEK_CLOSEST)
                }
                media.setOnSeekCompleteListener {
                    if (preview !== it) return@setOnSeekCompleteListener
                    it.start()
                    handler.post(ticker)
                }
                media.setOnCompletionListener { stopPreview() }
                media.setOnErrorListener { _, _, _ ->
                    stopPreview()
                    toast(R.string.song_play_error)
                    true
                }
                media.prepareAsync()
                setPlaying(true)
            } catch (e: Exception) {
                stopPreview()
                toast(R.string.song_play_error)
            }
        }

        fun stopPreview() {
            handler.removeCallbacks(ticker)
            val media = preview ?: return
            preview = null
            prepared = false
            media.release()
            wave.playhead = -1
            setPlaying(false)
        }

        private fun setPlaying(playing: Boolean) {
            playIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            play.contentDescription = getString(if (playing) R.string.player_pause else R.string.player_play)
            Animations.pop(playIcon)
        }

        private fun askName() {
            stopPreview()
            if (wave.end - wave.start < wave.minLength) return toast(R.string.cutter_too_short)
            val dialog = OverlayDialog(this@CutterActivity, R.layout.dialog_create_playlist)
            val box = dialog.content
            box.findViewById<TextView>(R.id.create_playlist_title).setText(R.string.cutter_save_file)
            val input = box.findViewById<EditText>(R.id.create_playlist_name)
            input.setHint(R.string.cutter_file_name)
            input.setText(song.title.take(36) + "_cut")
            input.setSelectAllOnFocus(true)
            val save = box.findViewById<TextView>(R.id.create_playlist_confirm)
            save.setText(R.string.save)
            box.findViewById<View>(R.id.create_playlist_cancel).setOnClickListener { dialog.dismiss() }
            val confirm = {
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    input.error = getString(R.string.cutter_file_name)
                } else {
                    dialog.dismiss()
                    saveClip(name)
                }
            }
            save.setOnClickListener { confirm() }
            input.setOnEditorActionListener { _, action, _ ->
                if (action == EditorInfo.IME_ACTION_DONE) confirm()
                action == EditorInfo.IME_ACTION_DONE
            }
            dialog.show()
            input.post { focusSearch(input) }
        }

        private fun saveClip(name: String) {
            done.isEnabled = false
            done.alpha = 0.5f
            toast(R.string.cutter_saving)
            val target = song
            val from = wave.start
            val to = wave.end
            val ring = asRingtone
            Thread {
                val id = files.cut(target, from, to, name, ring)
                if (id != null) library.creations = library.creations + id
                handler.post {
                    if (isDestroyed) return@post
                    done.isEnabled = true
                    done.alpha = 1f
                    if (id == null) {
                        toast(R.string.cutter_failed)
                        return@post
                    }
                    toast(if (ring) R.string.cutter_saved_ringtone else R.string.cutter_saved)
                    InterstitialAdManager.show(this@CutterActivity) {
                        if (isDestroyed) return@show
                        if (editor === this) {
                            while (pages.size > 1) {
                                val page = pages.removeAt(pages.lastIndex)
                                page.onLeave()
                                content.removeView(page.view)
                            }
                            pages.first().view.isVisible = true
                            showCreations()
                        }
                    }
                }
            }.start()
        }

        fun release() {
            request++
            stopPreview()
        }
    }

    private fun toast(@StringRes text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val STEP_MS = 100

        fun open(context: Context) = context.startActivity(Intent(context, CutterActivity::class.java))
    }
}
