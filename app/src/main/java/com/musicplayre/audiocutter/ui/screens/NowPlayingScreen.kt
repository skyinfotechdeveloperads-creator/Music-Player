package com.musicplayre.audiocutter.ui.screens

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.RenderEffect
import android.graphics.Shader
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.animation.LinearInterpolator
import android.view.GestureDetector
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.adapters.LyricsAdapter
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.activities.EqualizerActivity
import com.musicplayre.audiocutter.models.EqualizerPreset
import com.musicplayre.audiocutter.models.Lyrics
import com.musicplayre.audiocutter.models.PlayerTheme
import com.musicplayre.audiocutter.models.RepeatMode
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.network.TranslationService
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.repository.LyricsRepository
import com.musicplayre.audiocutter.ui.components.PlayerSeekBar
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.components.VolumeArcView
import com.musicplayre.audiocutter.ui.dialogs.PlayerDialogs
import com.musicplayre.audiocutter.ui.screens.PlayerThemeLayout.Action
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Full screen now playing view with the lyrics page. */
class NowPlayingScreen(private val activity: MainActivity, private val host: FrameLayout) : PlaybackListener {

    private val root = LayoutInflater.from(activity).inflate(R.layout.view_now_playing, host, false)
    private val density = activity.resources.displayMetrics.density
    private val library = LibraryRepository(activity)
    private val artwork = ArtworkLoader(activity)
    private val dialogs = PlayerDialogs(activity)
    private val lyricsRepository = LyricsRepository(activity.applicationContext)
    private val audio = activity.getSystemService(AudioManager::class.java)
    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())

    private val theme = library.playerTheme
    private val layout = PlayerThemeLayout(root, theme)
    private val panel: View = layout.sheet
    private val lyricsPage: View = root.findViewById(R.id.page_lyrics)
    private val artArea: FrameLayout = root.findViewById(R.id.player_art_area)
    private val artContainer: FrameLayout = root.findViewById(R.id.player_art_container)
    private val art: SongArtworkView = root.findViewById(R.id.player_art)
    private val prevArt: SongArtworkView = root.findViewById(R.id.player_prev_art)
    private val nextArt: SongArtworkView = root.findViewById(R.id.player_next_art)
    private val volume: VolumeArcView = root.findViewById(R.id.player_volume)
    private val volumeDown: View = root.findViewById(R.id.player_volume_down)
    private val volumeUp: View = root.findViewById(R.id.player_volume_up)
    private val info: View = root.findViewById(R.id.player_info)
    private val title: TextView = root.findViewById(R.id.player_title)
    private val artist: TextView = root.findViewById(R.id.player_artist)
    private val seek: PlayerSeekBar = root.findViewById(R.id.player_seek)
    private val elapsed: TextView = root.findViewById(R.id.player_elapsed)
    private val total: TextView = root.findViewById(R.id.player_duration)
    private val shuffle: ImageView = root.findViewById(R.id.player_shuffle)
    private val repeat: View = root.findViewById(R.id.player_repeat)
    private val repeatIcon: ImageView = root.findViewById(R.id.player_repeat_icon)
    private val repeatOne: View = root.findViewById(R.id.player_repeat_one)
    private val playButton: View = root.findViewById(R.id.player_play)
    private val playIcon: ImageView = root.findViewById(R.id.player_play_icon)
    private val tabs: View = root.findViewById(R.id.player_tabs)
    private val tabHighlight: View = root.findViewById(R.id.player_tab_highlight)
    private val tabNow: View = root.findViewById(R.id.tab_now_playing)
    private val tabLyrics: View = root.findViewById(R.id.tab_lyrics)
    private val tabNowLabel: TextView = root.findViewById(R.id.tab_now_playing_label)
    private val tabLyricsLabel: TextView = root.findViewById(R.id.tab_lyrics_label)
    private val tabNowIndicator: View = root.findViewById(R.id.tab_now_playing_indicator)
    private val tabLyricsIndicator: View = root.findViewById(R.id.tab_lyrics_indicator)
    private val lyricsList: RecyclerView = root.findViewById(R.id.lyrics_list)
    private val lyricsEmpty: View = root.findViewById(R.id.lyrics_empty)
    private val lyricsMessage: TextView = root.findViewById(R.id.lyrics_message)
    private val lyricsAdd: View = root.findViewById(R.id.lyrics_add)
    private val lyricsBackground: SongArtworkView = root.findViewById(R.id.lyrics_background)

    private val lyricsAdapter = LyricsAdapter { line -> if (line.timeMs >= 0) MusicPlayer.seekTo(line.timeMs) }
    private val lyricsManager = LinearLayoutManager(activity)

    private val favouriteIcon = layout.actionIcons.getValue(Action.FAVOURITE)
    private val equalizerIcon = layout.actionIcons.getValue(Action.EQUALIZER)
    private val timerIcon = layout.actionIcons.getValue(Action.TIMER)

    private var showingLyrics = false
    private var shownSongId: Long? = null
    private var shownPlaying: Boolean? = null
    private var lyrics = Lyrics(emptyList(), false)
    private var lyricsSongId: Long? = null
    private var lyricsRequest = 0
    private var closed = false

    private val spin = ObjectAnimator.ofFloat(art, View.ROTATION, 0f, 360f).apply {
        duration = 20_000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
    }

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            if (showingLyrics) showLyrics(false) else close()
        }
    }

    init {
        root.translationZ = 30 * density
        title.isSelected = true

        layout.onAction = { action, icon ->
            val song = MusicPlayer.current
            when (action) {
                Action.FAVOURITE -> if (song != null) {
                    val on = library.toggleFavourite(song)
                    toast(if (on) R.string.song_favourited else R.string.song_unfavourited)
                    activity.refreshMiniPlayer()
                    refreshActions()
                    Animations.pop(icon)
                }
                Action.PLAYLIST -> if (song != null && !song.isRadio) activity.songDialogs.showAddToPlaylist(song)
                Action.EQUALIZER -> EqualizerActivity.open(activity)
                Action.TIMER -> dialogs.showTimer()
                Action.QUEUE -> dialogs.showQueue()
            }
        }
        layout.presetChip?.setOnClickListener { choosePreset() }

        bindControls()
        bindArtwork()
        bindLyrics()
        tabNow.setOnClickListener { showLyrics(false) }
        tabLyrics.setOnClickListener { showLyrics(true) }
        tabs.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) tabs.post { placeTabHighlight(animate = false) }
        }
        syncVolume()
        updateTabs(animate = false)
    }

    fun show() {
        host.addView(root)
        activity.onBackPressedDispatcher.addCallback(activity, back)
        MusicPlayer.addListener(this)
        onPlaybackChanged()
        root.alpha = 0f
        root.animate().alpha(1f).setDuration(220).start()
        panel.translationY = host.height.toFloat()
        panel.animate().translationY(0f).setDuration(380).setInterpolator(Animations.smooth).start()
    }

    fun close() {
        if (closed) return
        closed = true
        back.remove()
        MusicPlayer.removeListener(this)
        spin.cancel()
        executor.shutdownNow()
        handler.removeCallbacksAndMessages(null)
        activity.onNowPlayingClosed()
        panel.animate().translationY(host.height.toFloat()).setDuration(300)
            .setInterpolator(Animations.smooth).start()
        root.animate().alpha(0f).setStartDelay(80).setDuration(240).withEndAction {
            host.removeView(root)
            artwork.shutdown()
        }.start()
    }

    private fun choosePreset() {
        if (MusicPlayer.equalizer == null) return toast(R.string.equalizer_unavailable)
        val current = library.equalizerPreset
        dialogs.showList(activity.getString(R.string.action_equalizer), EqualizerPreset.entries.map { preset ->
            PlayerDialogs.Item(activity.getString(preset.label), selected = preset == current) {
                library.equalizerEnabled = true
                MusicPlayer.usePreset(preset)
                refreshActions()
                layout.presetChip?.let(Animations::pop)
            }
        })
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindControls() {
        val previous: View = root.findViewById(R.id.player_previous)
        val next: View = root.findViewById(R.id.player_next)
        previous.setOnClickListener { MusicPlayer.previous() }
        next.setOnClickListener { MusicPlayer.next() }
        playButton.setOnClickListener { MusicPlayer.toggle() }
        shuffle.setOnClickListener {
            MusicPlayer.toggleShuffle()
            toast(if (MusicPlayer.isShuffled) R.string.shuffle_on else R.string.shuffle_off)
            Animations.pop(shuffle)
        }
        repeat.setOnClickListener {
            MusicPlayer.cycleRepeat()
            toast(MusicPlayer.repeatMode.label)
            repeatIcon.animate().rotationBy(360f).setDuration(400).setInterpolator(Animations.smooth).start()
        }
        listOf(previous, next, playButton, shuffle, repeat).forEach { Animations.pressable(it, 0.86f) }

        val showOptions = {
            if (showingLyrics) showLyricsOptions()
            else MusicPlayer.current?.let { song -> activity.showSongOptions(song) }
        }
        root.findViewById<View>(R.id.player_more).setOnClickListener { showOptions() }
        artist.setOnClickListener {
            MusicPlayer.current?.takeUnless { it.isRadio }?.let { song ->
                close()
                activity.showArtist(song.artist)
            }
        }

        seek.onSeek = { value, done ->
            val target = (MusicPlayer.duration * value).toInt()
            elapsed.text = format(target)
            if (done) MusicPlayer.seekTo(target)
        }

        val handle: View = root.findViewById(R.id.player_handle)
        val detector = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                close()
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                if (velocityY > 0) close()
                return true
            }
        })
        handle.setOnTouchListener { _, event -> detector.onTouchEvent(event) }
        root.setOnClickListener { close() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun bindArtwork() {
        prevArt.setOnClickListener { MusicPlayer.skipPrevious() }
        nextArt.setOnClickListener { MusicPlayer.next() }
        artArea.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
            if (bottom - top != oldBottom - oldTop) artArea.post { layout.sizeArtwork() }
        }
        val detector = GestureDetector(activity, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (theme != PlayerTheme.NORMAL && theme != PlayerTheme.CIRCULAR) return false
                library.playerTheme = if (theme == PlayerTheme.NORMAL) PlayerTheme.CIRCULAR else PlayerTheme.NORMAL
                activity.reopenNowPlaying()
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                val dx = e2.x - (e1?.x ?: return false)
                val dy = e2.y - e1.y
                if (abs(dx) > abs(dy) && abs(dx) > 40 * density) {
                    if (dx < 0) MusicPlayer.next() else MusicPlayer.skipPrevious()
                    return true
                }
                if (dy > 60 * density) {
                    close()
                    return true
                }
                return false
            }
        })
        val target: View = if (theme == PlayerTheme.FULL) artArea else art
        target.setOnTouchListener { _, event -> detector.onTouchEvent(event) }

        val setVolume = { value: Float ->
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, (value * max).roundToInt(), 0)
        }
        volume.onVolumeChanged = setVolume
        layout.volumeBar?.onSeek = { value, _ -> setVolume(value) }
        layout.onVolumeStep = { up -> adjustVolume(if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER) }
        volumeDown.setOnClickListener { adjustVolume(AudioManager.ADJUST_LOWER) }
        volumeUp.setOnClickListener { adjustVolume(AudioManager.ADJUST_RAISE) }
    }

    private fun adjustVolume(direction: Int) {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, 0)
        syncVolume()
    }

    private fun syncVolume() {
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val level = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
        volume.volume = level
        layout.volumeBar?.setProgress(level)
    }

    private fun updateSpin() {
        if (!layout.spins) return
        if (MusicPlayer.isPlaying) {
            if (!spin.isStarted) spin.start() else if (spin.isPaused) spin.resume()
        } else if (spin.isRunning) {
            spin.pause()
        }
    }

    private fun bindLyrics() {
        lyricsList.layoutManager = lyricsManager
        lyricsList.adapter = lyricsAdapter
        lyricsList.itemAnimator = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lyricsBackground.setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.DECAL))
        } else {
            lyricsBackground.alpha = 0.15f
        }
        lyricsAdd.setOnClickListener { editLyrics() }
        Animations.pressable(lyricsAdd)
    }

    private fun showLyricsOptions() {
        dialogs.showSheet(
            listOf(
                PlayerDialogs.Item(activity.getString(R.string.song_share)) { shareLyrics() },
                PlayerDialogs.Item(activity.getString(R.string.lyrics_language), arrow = true) { chooseLanguage() },
                PlayerDialogs.Item(
                    activity.getString(if (lyrics.isEmpty) R.string.lyrics_add else R.string.lyrics_edit)
                ) { editLyrics() }
            )
        )
    }

    private fun showLyrics(show: Boolean) {
        if (showingLyrics == show) return
        showingLyrics = show
        layout.background?.animate()?.alpha(if (show) 0.25f else 1f)?.setDuration(240)?.start()
        val incoming = if (show) lyricsPage else artArea
        val outgoing = if (show) artArea else lyricsPage
        incoming.animate().cancel()
        outgoing.animate().cancel()
        outgoing.animate().alpha(0f).setDuration(160).withEndAction {
            outgoing.isInvisible = true
            outgoing.alpha = 1f
        }.start()
        incoming.alpha = 0f
        incoming.isVisible = true
        incoming.animate().alpha(1f).setDuration(280).setInterpolator(Animations.smooth).withEndAction(null).start()
        updateTabs(animate = true)
        if (show) MusicPlayer.current?.let { loadLyrics(it) }
    }

    private fun updateTabs(animate: Boolean) {
        val muted = ContextCompat.getColor(activity, R.color.player_label)
        val active = ContextCompat.getColor(activity, R.color.white)
        tabNowLabel.setTextColor(if (showingLyrics) muted else active)
        tabLyricsLabel.setTextColor(if (showingLyrics) active else muted)
        tabNowIndicator.isInvisible = showingLyrics
        tabLyricsIndicator.isInvisible = !showingLyrics
        placeTabHighlight(animate)
    }

    private fun placeTabHighlight(animate: Boolean) {
        if (layout.plainTabs) return
        val half = tabs.width / 2
        if (half <= 0) return
        if (tabHighlight.layoutParams.width != half) tabHighlight.updateLayoutParams { width = half }
        tabHighlight.setBackgroundResource(if (showingLyrics) R.drawable.bg_player_tab_end else R.drawable.bg_player_tab)
        val target = if (showingLyrics) (tabs.width - half).toFloat() else 0f
        tabHighlight.animate().cancel()
        if (animate) {
            tabHighlight.animate().translationX(target).setDuration(280).setInterpolator(Animations.smooth).start()
        } else {
            tabHighlight.translationX = target
        }
    }

    private fun loadLyrics(song: Song, force: Boolean = false) {
        if (!force && lyricsSongId == song.id) return
        lyricsSongId = song.id
        val request = ++lyricsRequest
        artwork.load(lyricsBackground, song.id)
        lyricsAdapter.submit(emptyList())
        lyricsEmpty.isVisible = true
        lyricsAdd.isVisible = false
        lyricsMessage.setText(R.string.lyrics_loading)
        val language = library.lyricsLanguage
        executor.execute {
            val original = lyricsRepository.load(song)
            var failed = false
            val result = try {
                TranslationService.translate(original, language)
            } catch (e: Exception) {
                failed = true
                original
            }
            handler.post {
                if (closed || request != lyricsRequest) return@post
                lyrics = result
                if (failed) toast(R.string.lyrics_translate_error)
                lyricsAdapter.submit(result.lines)
                lyricsEmpty.isVisible = result.isEmpty
                lyricsAdd.isVisible = true
                lyricsMessage.setText(R.string.lyrics_empty)
                lyricsList.scrollToPosition(0)
                highlightLyric()
            }
        }
    }

    private fun highlightLyric() {
        if (!showingLyrics || lyrics.isEmpty) return
        val position = MusicPlayer.position
        val index = if (lyrics.synced) {
            lyrics.lines.indexOfLast { it.timeMs <= position }
        } else {
            val duration = MusicPlayer.duration.coerceAtLeast(1)
            (position.toLong() * lyrics.lines.size / duration).toInt().coerceIn(0, lyrics.lines.lastIndex)
        }
        if (lyricsAdapter.setActive(index) && index >= 0 && lyricsList.scrollState == RecyclerView.SCROLL_STATE_IDLE) {
            lyricsManager.scrollToPositionWithOffset(index, lyricsList.height / 4)
        }
    }

    private fun editLyrics() {
        val song = MusicPlayer.current ?: return
        val initial = library.customLyrics(song.id) ?: lyrics.toPlainText()
        dialogs.showLyricsEditor(initial) { text ->
            lyricsRepository.save(song, text)
            loadLyrics(song, force = true)
        }
    }

    private fun shareLyrics() {
        val song = MusicPlayer.current ?: return
        if (lyrics.isEmpty) {
            toast(R.string.lyrics_empty)
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "${song.title} - ${song.artist}\n\n${lyrics.toPlainText()}")
        }
        activity.startActivity(Intent.createChooser(intent, song.title))
    }

    private fun chooseLanguage() {
        val current = library.lyricsLanguage
        dialogs.showList(
            activity.getString(R.string.lyrics_language),
            TranslationService.languages.map { (code, name) ->
                PlayerDialogs.Item(name, selected = code == current) {
                    library.lyricsLanguage = code
                    MusicPlayer.current?.let { loadLyrics(it, force = true) }
                }
            }
        )
    }

    override fun onPlaybackChanged() {
        val song = MusicPlayer.current
        if (song == null) {
            close()
            return
        }
        if (shownSongId != song.id) {
            val animate = shownSongId != null
            shownSongId = song.id
            title.text = song.title
            artist.text = song.artist
            artwork.load(art, song.id)
            layout.background?.let { artwork.loadFirst(it, listOf(song.id), 900) }
            layout.glow?.let { artwork.load(it, song.id) }
            if (animate) {
                Animations.fadeIn(info, offsetDp = 8f)
                artContainer.alpha = 0.2f
                artContainer.scaleX = 0.92f
                artContainer.scaleY = 0.92f
                artContainer.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(340)
                    .setInterpolator(Animations.smooth).start()
            }
            if (showingLyrics) loadLyrics(song)
        }
        bindPeek(prevArt, MusicPlayer.previousSong)
        bindPeek(nextArt, MusicPlayer.nextSong)

        val playing = MusicPlayer.isPlaying
        if (shownPlaying != playing) {
            val animate = shownPlaying != null
            shownPlaying = playing
            playIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            playButton.contentDescription =
                activity.getString(if (playing) R.string.player_pause else R.string.player_play)
            if (animate) Animations.pop(playIcon)
        }
        updateSpin()

        tint(shuffle, if (MusicPlayer.isShuffled) R.color.accent_pink else R.color.white)
        val mode = MusicPlayer.repeatMode
        tint(repeatIcon, if (mode == RepeatMode.OFF) R.color.white else R.color.accent_pink)
        repeatOne.isVisible = mode == RepeatMode.ONE
        refreshActions()
        updateProgress()
    }

    private fun bindPeek(view: SongArtworkView, song: Song?) {
        view.isVisible = song != null && layout.showsPeek
        if (song != null && view.tag != song.id) artwork.load(view, song.id)
    }

    fun refreshActions() {
        val song = MusicPlayer.current ?: return
        tint(favouriteIcon, if (library.isFavourite(song)) R.color.favourite_yellow else R.color.bottom_nav_inactive)
        tint(equalizerIcon, if (library.equalizerEnabled) R.color.accent_pink else R.color.bottom_nav_inactive)
        val idle = if (theme == PlayerTheme.FULL) R.color.white else R.color.bottom_nav_inactive
        tint(timerIcon, if (MusicPlayer.hasSleepTimer) R.color.accent_pink else idle)
        layout.presetChip?.setText(library.equalizerPreset?.label ?: R.string.eq_custom)
    }

    override fun onPlaybackProgress(progress: Float) {
        updateProgress()
        highlightLyric()
    }

    private fun updateProgress() {
        val duration = MusicPlayer.duration
        if (MusicPlayer.current?.isRadio == true) {
            elapsed.text = format(MusicPlayer.position)
            total.setText(R.string.radio_live)
            seek.setProgress(1f)
            return
        }
        total.text = format(duration)
        if (seek.isDragging) return
        val position = MusicPlayer.position
        elapsed.text = format(position)
        seek.setProgress(if (duration > 0) position.toFloat() / duration else 0f)
    }

    private fun format(ms: Int): String {
        val seconds = ms / 1000
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun tint(view: ImageView, color: Int) {
        view.imageTintList = ColorStateList.valueOf(AppTheme.color(activity, color))
    }

    private fun toast(@StringRes text: Int) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()
}
