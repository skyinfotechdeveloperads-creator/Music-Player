package com.musicplayre.audiocutter.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.MusicPlayer
import java.util.concurrent.Executors

/** Keeps music playing in the background and shows the media controls in the notification panel. */
class PlaybackService : Service(), PlaybackListener {

    private lateinit var library: LibraryRepository
    private lateinit var manager: NotificationManager
    private lateinit var session: MediaSession
    private lateinit var favourites: SharedPreferences.OnSharedPreferenceChangeListener
    private val handler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var artworkId: Long? = null
    private var artwork: Bitmap? = null
    private var metadataKey: List<Any?>? = null
    private var foreground = false
    private var stopped = false
    private var lastStartId = 0

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (MusicPlayer.isPlaying) MusicPlayer.toggle()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        MusicPlayer.init(this)
        library = LibraryRepository(this)
        manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        session = MediaSession(this, "MusicPlayer").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { if (!MusicPlayer.isPlaying) MusicPlayer.toggle() }
                override fun onPause() { if (MusicPlayer.isPlaying) MusicPlayer.toggle() }
                override fun onSkipToNext() = MusicPlayer.next()
                override fun onSkipToPrevious() = MusicPlayer.previous()
                override fun onSeekTo(pos: Long) = MusicPlayer.seekTo(pos.toInt())
                override fun onStop() = MusicPlayer.stop()
                override fun onCustomAction(action: String, extras: Bundle?) = handle(action)
            }, handler)
            setSessionActivity(openPlayer())
            isActive = true
        }
        favourites = library.observeFavourites { if (!stopped) onPlaybackChanged() }
        ContextCompat.registerReceiver(
            this, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED
        )
        MusicPlayer.addListener(this)
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopped = false
        lastStartId = startId
        val song = MusicPlayer.current
        if (song == null) {
            // A foreground start must still be acknowledged before the service ends.
            if (intent?.action == ACTION_START) goForeground(placeholderNotification())
            shutdown()
            return START_NOT_STICKY
        }
        running = true
        if (intent?.action == ACTION_START) {
            updateSession(song)
            goForeground(buildNotification(song))
        }
        intent?.action?.let(::handle)
        if (!stopped) onPlaybackChanged()
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!MusicPlayer.isPlaying) MusicPlayer.stop()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (!stopped) running = false
        stopped = true
        MusicPlayer.removeListener(this)
        library.stopObserving(favourites)
        unregisterReceiver(noisy)
        executor.shutdownNow()
        handler.removeCallbacksAndMessages(null)
        session.isActive = false
        session.release()
        manager.cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    private fun handle(action: String) {
        when (action) {
            ACTION_TOGGLE -> MusicPlayer.toggle()
            ACTION_NEXT -> MusicPlayer.next()
            ACTION_PREVIOUS -> MusicPlayer.previous()
            ACTION_STOP -> MusicPlayer.stop()
            ACTION_FAVOURITE -> MusicPlayer.current?.let { library.toggleFavourite(it) }
        }
    }

    override fun onPlaybackChanged() {
        if (stopped) return
        val song = MusicPlayer.current
        if (song == null) {
            shutdown()
            return
        }
        loadArtwork(song)
        updateSession(song)
        val notification = buildNotification(song)
        if (MusicPlayer.isPlaying) {
            if (foreground) manager.notify(NOTIFICATION_ID, notification) else goForeground(notification)
        } else {
            if (foreground) {
                stopForeground(STOP_FOREGROUND_DETACH)
                foreground = false
            }
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    override fun onPlaybackSeek() {
        if (!stopped) MusicPlayer.current?.let(::updateSession)
    }

    private fun goForeground(notification: Notification) {
        try {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            foreground = true
        } catch (e: RuntimeException) {
            foreground = false
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun shutdown() {
        stopped = true
        running = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        foreground = false
        manager.cancel(NOTIFICATION_ID)
        stopSelf(lastStartId)
    }

    private fun loadArtwork(song: Song) {
        if (artworkId == song.id) return
        artworkId = song.id
        artwork = null
        if (song.isRadio || !library.artworkEnabled || executor.isShutdown) return
        val id = song.id
        executor.execute {
            val bitmap = try {
                contentResolver.loadThumbnail(
                    ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                    Size(ART_SIZE, ART_SIZE), null
                ).let { if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }
            } catch (e: Exception) {
                null
            }
            handler.post {
                if (stopped || artworkId != id || bitmap == null) return@post
                artwork = bitmap
                onPlaybackChanged()
            }
        }
    }

    private fun accent() = AppTheme.palette(this)[library.accent]

    private fun cover(): Bitmap = artwork ?: fallbackCover()

    private var fallback: Pair<Int, Bitmap>? = null

    private fun fallbackCover(): Bitmap {
        val color = accent()
        fallback?.takeIf { it.first == color }?.let { return it.second }
        val bitmap = createBitmap(ART_SIZE, ART_SIZE)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF2A2A2A.toInt())
        val icon = ContextCompat.getDrawable(this, R.drawable.ic_notif_music)!!.mutate()
        icon.setTint(color)
        val inset = ART_SIZE / 3
        icon.setBounds(inset, inset, ART_SIZE - inset, ART_SIZE - inset)
        icon.draw(canvas)
        fallback = color to bitmap
        return bitmap
    }

    private fun updateSession(song: Song) {
        val duration = if (song.isRadio) -1L else MusicPlayer.duration.toLong()
        val art = cover()
        val key = listOf(song.id, duration, art)
        if (key != metadataKey) {
            metadataKey = key
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, song.id.toString())
                    .putString(MediaMetadata.METADATA_KEY_TITLE, song.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, song.artist)
                    .putString(MediaMetadata.METADATA_KEY_ALBUM, song.album)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                    .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art)
                    .build()
            )
        }
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP
        if (!song.isRadio) actions = actions or PlaybackState.ACTION_SEEK_TO
        val playing = MusicPlayer.isPlaying
        val favourite = library.isFavourite(song)
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    MusicPlayer.position.toLong(),
                    if (playing) 1f else 0f,
                    SystemClock.elapsedRealtime()
                )
                .addCustomAction(
                    PlaybackState.CustomAction.Builder(
                        ACTION_FAVOURITE, favouriteLabel(favourite), favouriteIcon(favourite)
                    ).build()
                )
                .addCustomAction(
                    PlaybackState.CustomAction.Builder(ACTION_STOP, getString(R.string.close), R.drawable.ic_notif_close).build()
                )
                .build()
        )
    }

    private fun buildNotification(song: Song): Notification {
        val playing = MusicPlayer.isPlaying
        val favourite = library.isFavourite(song)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif_music)
            .setLargeIcon(cover())
            .setContentTitle(song.title)
            .setContentText(if (song.isRadio) "${getString(R.string.radio_live)} · ${song.artist}" else song.artist)
            .setSubText(song.album.takeUnless { song.isRadio })
            .setColor(accent())
            .setColorized(true)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setOngoing(playing)
            .setContentIntent(openPlayer())
            .setDeleteIntent(command(ACTION_STOP))
            .addAction(action(favouriteIcon(favourite), favouriteLabel(favourite), ACTION_FAVOURITE))
            .addAction(action(R.drawable.ic_notif_previous, getString(R.string.player_previous), ACTION_PREVIOUS))
            .addAction(
                action(
                    if (playing) R.drawable.ic_notif_pause else R.drawable.ic_notif_play,
                    getString(if (playing) R.string.player_pause else R.string.player_play),
                    ACTION_TOGGLE
                )
            )
            .addAction(action(R.drawable.ic_notif_next, getString(R.string.player_next), ACTION_NEXT))
            .addAction(action(R.drawable.ic_notif_close, getString(R.string.close), ACTION_STOP))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(1, 2, 3))
            .build()
    }

    private fun placeholderNotification(): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif_music)
            .setContentTitle(getString(R.string.app_name))
            .build()

    private fun action(icon: Int, label: String, command: String) =
        Notification.Action.Builder(Icon.createWithResource(this, icon), label, command(command)).build()

    private fun favouriteIcon(on: Boolean) = if (on) R.drawable.ic_notif_favourite else R.drawable.ic_notif_favourite_outline
    private fun favouriteLabel(on: Boolean) = getString(if (on) R.string.radio_unfavourite else R.string.player_favourite)

    private fun command(action: String): PendingIntent = PendingIntent.getService(
        this, action.hashCode(), Intent(this, PlaybackService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun openPlayer(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    companion object {
        private const val CHANNEL = "playback"
        private const val NOTIFICATION_ID = 1001
        private const val ART_SIZE = 512
        private const val ACTION_START = "com.musicplayre.audiocutter.START"
        private const val ACTION_TOGGLE = "com.musicplayre.audiocutter.TOGGLE"
        private const val ACTION_NEXT = "com.musicplayre.audiocutter.NEXT"
        private const val ACTION_PREVIOUS = "com.musicplayre.audiocutter.PREVIOUS"
        private const val ACTION_STOP = "com.musicplayre.audiocutter.STOP"
        private const val ACTION_FAVOURITE = "com.musicplayre.audiocutter.FAVOURITE"

        private var running = false

        /** Starts the notification service when music begins playing. */
        fun start(context: Context) {
            if (running) return
            try {
                ContextCompat.startForegroundService(
                    context, Intent(context, PlaybackService::class.java).setAction(ACTION_START)
                )
                running = true
            } catch (e: RuntimeException) {
                // Android refused a background start; playback continues without the notification.
            }
        }
    }
}
