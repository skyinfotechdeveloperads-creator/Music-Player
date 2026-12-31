package com.musicplayre.audiocutter.utils

import android.content.ContentUris
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.audiofx.BassBoost
import android.media.audiofx.Virtualizer
import android.net.Uri
import com.musicplayre.audiocutter.models.EqualizerPreset
import com.musicplayre.audiocutter.repository.SongRepository
import android.media.AudioFocusRequest
import android.media.audiofx.Equalizer
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.RepeatMode
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.services.PlaybackService

/** Shared playback queue used by every screen. */
object MusicPlayer {

    private val handler = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<PlaybackListener>()
    private val queue = mutableListOf<Song>()
    private var originalOrder: List<Song> = emptyList()
    private var index = -1
    private var player: MediaPlayer? = null
    private var prepared = false
    private var context: Context? = null
    private var library: LibraryRepository? = null
    private var focusRequest: AudioFocusRequest? = null
    private var resumeOnFocus = false
    private var sessionId = 0

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    val current: Song? get() = queue.getOrNull(index)
    val songs: List<Song> get() = queue.toList()
    val currentIndex: Int get() = index
    val previousSong: Song? get() = if (queue.size > 1) queue[(index - 1 + queue.size) % queue.size] else null
    val nextSong: Song? get() = if (queue.size > 1) queue[(index + 1) % queue.size] else null

    var isPlaying = false
        private set
    var isShuffled = false
        private set
    var repeatMode = RepeatMode.ALL
        private set
    var equalizer: Equalizer? = null
        private set
    private var bassBoost: BassBoost? = null
    @Suppress("DEPRECATION")
    private var virtualizer: Virtualizer? = null
    var sleepTimerEnd = 0L
        private set
    var sleepAfterSong = false
        private set

    val position: Int get() = if (prepared) player?.currentPosition ?: 0 else 0
    val duration: Int
        get() = (if (prepared) player?.duration ?: 0 else 0).takeIf { it > 0 }
            ?: (current?.duration ?: 0L).toInt()

    private val ticker = object : Runnable {
        override fun run() {
            if (prepared && isPlaying) {
                notifyProgress()
                handler.postDelayed(this, TICK_MS)
            }
        }
    }

    private val sleepRunnable = Runnable {
        sleepTimerEnd = 0L
        if (isPlaying) pause() else notifyChanged()
    }

    fun init(context: Context) {
        if (this.context != null) return
        val app = context.applicationContext
        this.context = app
        val repo = LibraryRepository(app)
        library = repo
        repeatMode = repo.repeatMode
        sessionId = app.getSystemService(AudioManager::class.java).generateAudioSessionId()
        equalizer = try { Equalizer(0, sessionId) } catch (e: RuntimeException) { null }
        bassBoost = try { BassBoost(0, sessionId) } catch (e: RuntimeException) { null }
        virtualizer = createVirtualizer()
        applyAudioEffects()
        watchHeadphones(app)
    }

    @Suppress("DEPRECATION")
    private fun createVirtualizer(): Virtualizer? = try { Virtualizer(0, sessionId) } catch (e: RuntimeException) { null }

    /** Applies the stored equalizer, bass and virtualizer settings. */
    @Suppress("DEPRECATION")
    fun applyAudioEffects() {
        val repo = library ?: return
        val enabled = repo.equalizerEnabled
        try {
            equalizer?.let { eq ->
                val bands = repo.equalizerBands
                val range = eq.bandLevelRange
                for (band in 0 until eq.numberOfBands) {
                    val level = (bands.getOrNull(band) ?: 0).coerceIn(range[0], range[1])
                    eq.setBandLevel(band.toShort(), level)
                }
                eq.enabled = enabled
            }
            bassBoost?.let {
                if (it.strengthSupported) it.setStrength(repo.bassBoost.toShort())
                it.enabled = enabled && repo.bassBoost > 0
            }
            virtualizer?.let {
                if (it.strengthSupported) it.setStrength(repo.virtualizer.toShort())
                it.enabled = enabled && repo.virtualizer > 0
            }
        } catch (e: RuntimeException) {
            // The audio effect was taken over by the system.
        }
    }

    fun usePreset(preset: EqualizerPreset) {
        val eq = equalizer ?: return
        val repo = library ?: return
        val range = eq.bandLevelRange
        val count = eq.numberOfBands.toInt()
        repo.equalizerBands = List(count) { band ->
            (preset.gain(band, count) * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
        }
        repo.equalizerPreset = preset
        applyAudioEffects()
    }

    private fun watchHeadphones(app: Context) {
        var initial = true
        app.getSystemService(AudioManager::class.java).registerAudioDeviceCallback(object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (initial) {
                    initial = false
                    return
                }
                if (library?.autoPlay != true || isPlaying) return
                if (addedDevices.none { it.isSink && it.type in HEADPHONE_TYPES }) return
                if (current != null) {
                    resume()
                    return
                }
                if (!AudioPermission.isGranted(app)) return
                Thread {
                    val songs = try { SongRepository(app).loadSongs() } catch (e: SecurityException) { emptyList() }
                    handler.post { if (current == null && songs.isNotEmpty()) playAll(app, songs, shuffled = false) }
                }.start()
            }
        }, handler)
    }

    fun addListener(listener: PlaybackListener) {
        listeners += listener
    }

    fun removeListener(listener: PlaybackListener) {
        listeners -= listener
    }

    fun play(context: Context, songs: List<Song>, start: Int) {
        if (songs.isEmpty()) return
        init(context)
        if (library?.resetShuffle == true && songs.map { it.id } != originalOrder.map { it.id }) isShuffled = false
        startQueue(songs, start)
    }

    private fun startQueue(songs: List<Song>, start: Int) {
        originalOrder = songs.toList()
        queue.clear()
        queue += songs
        index = start.coerceIn(0, queue.lastIndex)
        if (isShuffled) shuffleQueue()
        startCurrent()
    }

    fun playAt(position: Int) {
        if (position !in queue.indices) return
        index = position
        startCurrent()
    }

    fun addToQueue(context: Context, song: Song) {
        if (current == null) {
            play(context, listOf(song), 0)
            return
        }
        val existing = queue.indexOfFirst { it.id == song.id }
        if (existing == index) return
        if (existing >= 0) {
            queue.removeAt(existing)
            if (existing < index) index--
        }
        queue.add(index + 1, song)
        if (originalOrder.none { it.id == song.id }) originalOrder = originalOrder + song
        notifyChanged()
    }

    /** Plays [songs] in order, or shuffled when [shuffled] is true. */
    fun playAll(context: Context, songs: List<Song>, shuffled: Boolean) {
        if (songs.isEmpty()) return
        init(context)
        isShuffled = shuffled
        startQueue(songs, if (shuffled) songs.indices.random() else 0)
    }

    /** Inserts [songs] right after the current song. */
    fun playNext(context: Context, songs: List<Song>) = enqueue(context, songs, next = true)

    /** Appends [songs] to the end of the queue. */
    fun appendToQueue(context: Context, songs: List<Song>) = enqueue(context, songs, next = false)

    private fun enqueue(context: Context, songs: List<Song>, next: Boolean) {
        if (songs.isEmpty()) return
        val playing = current
        if (playing == null) {
            play(context, songs, 0)
            return
        }
        val added = songs.filter { it.id != playing.id }.distinctBy { it.id }
        if (added.isEmpty()) return
        val ids = added.map { it.id }.toSet()
        queue.removeAll { it.id in ids }
        index = queue.indexOfFirst { it.id == playing.id }
        queue.addAll(if (next) index + 1 else queue.size, added)

        val order = originalOrder.filter { it.id !in ids }.toMutableList()
        val at = if (next) order.indexOfFirst { it.id == playing.id } + 1 else order.size
        order.addAll(at, added)
        originalOrder = order
        notifyChanged()
    }

    fun removeFromQueue(position: Int) {
        if (position !in queue.indices || position == index) return
        val removed = queue.removeAt(position)
        originalOrder = originalOrder.filter { it.id != removed.id }
        if (position < index) index--
        notifyChanged()
    }

    fun toggle() {
        if (current == null) return
        if (isPlaying) pause() else resume()
    }

    fun next() {
        if (queue.isEmpty()) return
        index = (index + 1) % queue.size
        startCurrent()
    }

    fun previous() {
        if (queue.isEmpty()) return
        val media = player
        if (media != null && prepared && current?.isRadio != true && media.currentPosition > RESTART_THRESHOLD_MS) {
            seekTo(0)
            return
        }
        skipPrevious()
    }

    fun skipPrevious() {
        if (queue.isEmpty()) return
        index = (index - 1 + queue.size) % queue.size
        startCurrent()
    }

    fun seekTo(millis: Int) {
        val media = player ?: return
        if (!prepared || current?.isRadio == true) return
        media.seekTo(millis.coerceIn(0, duration))
        notifyProgress()
        notifySeek()
    }

    fun toggleShuffle() {
        isShuffled = !isShuffled
        val song = current
        if (song != null) {
            if (isShuffled) {
                shuffleQueue()
            } else {
                queue.clear()
                queue += originalOrder
                index = queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
            }
        }
        notifyChanged()
    }

    private fun shuffleQueue() {
        val song = current ?: return
        val rest = queue.filterIndexed { i, _ -> i != index }.shuffled()
        queue.clear()
        queue += song
        queue += rest
        index = 0
    }

    fun cycleRepeat() {
        repeatMode = RepeatMode.entries[(repeatMode.ordinal + 1) % RepeatMode.entries.size]
        library?.repeatMode = repeatMode
        notifyChanged()
    }

    fun updateRepeat(mode: RepeatMode) {
        repeatMode = mode
        library?.repeatMode = mode
        notifyChanged()
    }

    fun setSleepTimer(minutes: Int) {
        handler.removeCallbacks(sleepRunnable)
        sleepAfterSong = false
        sleepTimerEnd = 0L
        if (minutes > 0) {
            val delay = minutes * 60_000L
            sleepTimerEnd = SystemClock.elapsedRealtime() + delay
            handler.postDelayed(sleepRunnable, delay)
        }
        notifyChanged()
    }

    fun sleepAtEndOfSong() {
        handler.removeCallbacks(sleepRunnable)
        sleepTimerEnd = 0L
        sleepAfterSong = true
        notifyChanged()
    }

    val hasSleepTimer: Boolean get() = sleepTimerEnd > 0L || sleepAfterSong

    fun stop() {
        releaseMedia()
        abandonFocus()
        handler.removeCallbacks(sleepRunnable)
        sleepTimerEnd = 0L
        sleepAfterSong = false
        queue.clear()
        originalOrder = emptyList()
        index = -1
        isPlaying = false
        notifyChanged()
    }

    private fun startCurrent() {
        val ctx = context ?: return
        val song = current ?: return
        releaseMedia()
        isPlaying = true
        listeners.toList().forEach { it.onPlaybackProgress(0f) }
        val media = MediaPlayer()
        player = media
        try {
            media.setAudioAttributes(attributes)
            media.audioSessionId = sessionId
            val source = song.streamUrl?.let(Uri::parse)
                ?: ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, song.id)
            media.setDataSource(ctx, source)
            media.setOnPreparedListener {
                if (player !== it) return@setOnPreparedListener
                prepared = true
                if (isPlaying) resume()
                notifyProgress()
                notifySeek()
            }
            media.setOnCompletionListener { onCompleted() }
            media.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            media.prepareAsync()
        } catch (e: Exception) {
            fail()
            return
        }
        notifyChanged()
    }

    private fun onCompleted() {
        if (sleepAfterSong) {
            sleepAfterSong = false
            finishPlayback()
            return
        }
        when {
            repeatMode == RepeatMode.ONE -> startCurrent()
            index == queue.lastIndex && repeatMode == RepeatMode.OFF -> finishPlayback()
            else -> next()
        }
    }

    private fun finishPlayback() {
        player?.seekTo(0)
        pause()
        notifyProgress()
        notifySeek()
    }

    private fun fail() {
        releaseMedia()
        isPlaying = false
        listeners.toList().forEach { it.onPlaybackError() }
        notifyChanged()
    }

    private fun resume() {
        val media = player
        if (media == null) {
            startCurrent()
            return
        }
        if (!requestFocus()) {
            isPlaying = false
            notifyChanged()
            return
        }
        isPlaying = true
        if (prepared) {
            media.start()
            handler.removeCallbacks(ticker)
            handler.post(ticker)
        }
        notifyChanged()
    }

    private fun pause() {
        if (prepared) player?.pause()
        isPlaying = false
        handler.removeCallbacks(ticker)
        notifyChanged()
    }

    private fun releaseMedia() {
        handler.removeCallbacks(ticker)
        player?.release()
        player = null
        prepared = false
    }

    private fun requestFocus(): Boolean {
        val audio = context?.getSystemService(AudioManager::class.java) ?: return false
        val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener({ change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> {
                        resumeOnFocus = false
                        if (isPlaying) pause()
                    }
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                        resumeOnFocus = isPlaying
                        if (isPlaying) pause()
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnFocus) {
                        resumeOnFocus = false
                        resume()
                    }
                }
            }, handler)
            .build()
            .also { focusRequest = it }
        return audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val request = focusRequest ?: return
        context?.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(request)
    }

    private fun notifyProgress() {
        val total = duration
        val progress = if (total > 0) position.toFloat() / total else 0f
        listeners.toList().forEach { it.onPlaybackProgress(progress) }
    }

    private fun notifySeek() = listeners.toList().forEach { it.onPlaybackSeek() }

    private fun notifyChanged() {
        if (isPlaying && current != null) context?.let(PlaybackService::start)
        listeners.toList().forEach { it.onPlaybackChanged() }
    }

    private val HEADPHONE_TYPES = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        26 // TYPE_BLE_HEADSET
    )
    private const val TICK_MS = 250L
    private const val RESTART_THRESHOLD_MS = 3000
}
