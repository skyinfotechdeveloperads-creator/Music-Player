package com.musicplayre.audiocutter.ui.components

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.res.ColorStateList
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.animation.doOnEnd
import androidx.core.content.ContextCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Binds the mini player that sits above the bottom navigation. */
class MiniPlayer(
    private val panel: ViewGroup,
    private val root: View,
    private val onOpen: () -> Unit,
    private val onVisibilityChanged: (Boolean) -> Unit
) : PlaybackListener {

    private val context = root.context
    private val artwork = ArtworkLoader(context)
    private val library = LibraryRepository(context)
    private val image: SongArtworkView = root.findViewById(R.id.mini_image)
    private val info: View = root.findViewById(R.id.mini_info)
    private val title: TextView = root.findViewById(R.id.mini_title)
    private val artist: TextView = root.findViewById(R.id.mini_artist)
    private val favourite: ImageView = root.findViewById(R.id.mini_favourite)
    private val playButton: View = root.findViewById(R.id.mini_play)
    private val playIcon: ImageView = root.findViewById(R.id.mini_play_icon)
    private val progress: CircularProgressView = root.findViewById(R.id.mini_progress)

    private var shownSongId: Long? = null
    private var shownPlaying: Boolean? = null
    private var expanded = false
    private var docked = false
    private var heightAnimator: ValueAnimator? = null

    init {
        val previous: View = root.findViewById(R.id.mini_previous)
        val next: View = root.findViewById(R.id.mini_next)
        previous.setOnClickListener { MusicPlayer.previous() }
        next.setOnClickListener { MusicPlayer.next() }
        playButton.setOnClickListener { MusicPlayer.toggle() }
        favourite.setOnClickListener {
            val song = MusicPlayer.current ?: return@setOnClickListener
            library.toggleFavourite(song)
            refreshFavourite()
            Animations.pop(favourite)
        }
        listOf(previous, next, playButton).forEach { Animations.pressable(it, 0.85f) }
        image.playing = true
        setupDismissGesture()
        MusicPlayer.addListener(this)
        onPlaybackChanged()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupDismissGesture() {
        val handle: View = root.findViewById(R.id.mini_handle)
        val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onLongPress(e: MotionEvent) = MusicPlayer.stop()
            override fun onSingleTapUp(e: MotionEvent): Boolean {
                onOpen()
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                val dy = e2.rawY - (e1?.rawY ?: return false)
                val threshold = 20 * context.resources.displayMetrics.density
                if (dy > threshold) MusicPlayer.stop() else if (dy < -threshold) onOpen()
                return true
            }
        })
        listOf(handle, info, image).forEach { view ->
            view.setOnTouchListener { _, event -> detector.onTouchEvent(event) }
        }
    }

    fun release() {
        MusicPlayer.removeListener(this)
        heightAnimator?.cancel()
        artwork.shutdown()
    }

    override fun onPlaybackChanged() {
        val song = MusicPlayer.current
        if (song == null) {
            shownSongId = null
            setExpanded(false)
            return
        }
        setExpanded(true)
        if (shownSongId != song.id) {
            val animate = shownSongId != null
            shownSongId = song.id
            title.text = song.title
            artist.text = song.artist
            artwork.load(image, song.id)
            if (animate) {
                Animations.fadeIn(info, offsetDp = 6f)
                image.alpha = 0.3f
                image.animate().alpha(1f).setDuration(280).start()
            }
        }
        refreshFavourite()

        val playing = MusicPlayer.isPlaying
        if (shownPlaying != playing) {
            val animate = shownPlaying != null
            shownPlaying = playing
            playIcon.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
            playButton.contentDescription =
                context.getString(if (playing) R.string.player_pause else R.string.player_play)
            if (animate) Animations.pop(playIcon)
        }
    }

    override fun onPlaybackProgress(progress: Float) {
        this.progress.progress = progress
    }

    override fun onPlaybackError() {
        Toast.makeText(context, R.string.song_play_error, Toast.LENGTH_SHORT).show()
    }

    fun refreshFavourite() {
        val song = MusicPlayer.current ?: return
        val color = if (library.isFavourite(song)) R.color.favourite_yellow else R.color.icon_muted
        favourite.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, color))
    }

    /** Shows only the mini player docked to the bottom edge, without the navigation. */
    fun setDocked(docked: Boolean) {
        this.docked = docked
        panel.findViewById<View>(R.id.bottom_nav).isVisible = !docked
        root.findViewById<View>(R.id.mini_divider).isInvisible = docked
        panel.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            bottomMargin = if (docked) 0 else (8.5f * context.resources.displayMetrics.density).toInt()
        }
        panel.setBackgroundResource(panelBackground())
        panel.isVisible = !docked || expanded
    }

    private fun panelBackground() = when {
        docked -> R.drawable.bg_mini_player_docked
        expanded -> R.drawable.bg_player_panel
        else -> R.drawable.bg_bottom_nav
    }

    private fun setExpanded(show: Boolean) {
        if (expanded == show) return
        expanded = show
        onVisibilityChanged(show)
        heightAnimator?.cancel()

        val params = root.layoutParams
        val width = panel.width.takeIf { it > 0 } ?: context.resources.displayMetrics.widthPixels
        root.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val full = root.measuredHeight
        val from = if (root.isVisible) root.height else 0
        val to = if (show) full else 0
        root.isVisible = true
        panel.isVisible = true
        panel.setBackgroundResource(if (docked) R.drawable.bg_mini_player_docked else R.drawable.bg_player_panel)

        heightAnimator = ValueAnimator.ofInt(from, to).apply {
            duration = 340
            interpolator = Animations.smooth
            addUpdateListener {
                val value = it.animatedValue as Int
                params.height = value
                root.layoutParams = params
                root.alpha = if (full > 0) value.toFloat() / full else 1f
            }
            doOnEnd {
                params.height = ViewGroup.LayoutParams.WRAP_CONTENT
                root.layoutParams = params
                root.alpha = 1f
                if (!show) {
                    root.isVisible = false
                    panel.setBackgroundResource(panelBackground())
                    panel.isVisible = !docked
                }
            }
            start()
        }
    }
}
