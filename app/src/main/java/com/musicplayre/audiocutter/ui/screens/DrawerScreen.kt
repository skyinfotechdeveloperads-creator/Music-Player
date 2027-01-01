package com.musicplayre.audiocutter.ui.screens

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.listeners.PlaybackListener
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppActions
import com.musicplayre.audiocutter.utils.ArtworkLoader
import com.musicplayre.audiocutter.utils.MusicPlayer
import kotlin.math.abs

/** Side menu opened from the Home menu icon. */
class DrawerScreen(
    private val activity: MainActivity,
    private val actions: Actions
) : PlaybackListener {

    class Actions(
        val onHome: () -> Unit,
        val onCutter: () -> Unit,
        val onEqualizer: () -> Unit,
        val onFavourite: () -> Unit,
        val onLanguage: () -> Unit,
        val onSettings: () -> Unit,
        val onStartPlaying: () -> Unit
    )

    private val host: FrameLayout = activity.findViewById(R.id.main)
    private val inflater = LayoutInflater.from(activity)
    private val density = activity.resources.displayMetrics.density
    private val artwork = ArtworkLoader(activity)
    private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop

    private val scrim = object : FrameLayout(activity) {
        private var downX = 0f
        private var downY = 0f
        private var dragging = false

        override fun dispatchTouchEvent(ev: MotionEvent): Boolean = closed || super.dispatchTouchEvent(ev)

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.x
                    downY = ev.y
                    dragging = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = ev.x - downX
                    if (dx < -touchSlop && abs(dx) > abs(ev.y - downY)) {
                        dragging = true
                        panel.animate().cancel()
                        return true
                    }
                }
            }
            return false
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (!dragging) return super.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> panel.translationX = (ev.x - downX).coerceAtMost(0f)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = false
                    if (panel.translationX < -panelWidth / 3) close()
                    else panel.animate().translationX(0f).setDuration(200).setInterpolator(Animations.smooth).start()
                }
            }
            return true
        }
    }

    private val panel: View = inflater.inflate(R.layout.view_drawer, scrim, false)
    private val panelWidth = panel.layoutParams.width.toFloat()
    private val disc: View = panel.findViewById(R.id.drawer_player_disc)
    private val image: SongArtworkView = panel.findViewById(R.id.drawer_player_image)
    private val blur: ImageView = panel.findViewById(R.id.drawer_player_blur)
    private val title: TextView = panel.findViewById(R.id.drawer_player_title)
    private val artist: TextView = panel.findViewById(R.id.drawer_player_artist)
    private var shownSongId: Long? = null
    private var closed = false

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = close()
    }

    init {
        scrim.setBackgroundColor(Color.argb(90, 0, 0, 0))
        scrim.translationZ = 35 * density
        scrim.setOnClickListener { close() }
        val params = panel.layoutParams as FrameLayout.LayoutParams
        params.gravity = Gravity.START
        scrim.addView(panel, params)

        val items: LinearLayout = panel.findViewById(R.id.drawer_items)
        fun add(@DrawableRes icon: Int, @StringRes label: Int, action: () -> Unit) {
            val row = inflater.inflate(R.layout.item_drawer, items, false)
            row.findViewById<ImageView>(R.id.drawer_item_icon).setImageResource(icon)
            row.findViewById<TextView>(R.id.drawer_item_label).setText(label)
            row.setOnClickListener {
                close()
                action()
            }
            Animations.fadeIn(row, 60L + items.childCount * 25L, 8f)
            items.addView(row)
        }
        add(R.drawable.ic_drawer_home, R.string.nav_home, actions.onHome)
        add(R.drawable.ic_drawer_cutter, R.string.drawer_cutter, actions.onCutter)
        add(R.drawable.ic_drawer_equalizer, R.string.action_equalizer, actions.onEqualizer)
        add(R.drawable.ic_drawer_favourite, R.string.action_favourite, actions.onFavourite)
        add(R.drawable.ic_drawer_language, R.string.settings_language, actions.onLanguage)
        add(R.drawable.ic_drawer_privacy, R.string.drawer_privacy) { AppActions.showPrivacy(activity) }
        add(R.drawable.ic_drawer_rate, R.string.drawer_rate) { AppActions.rate(activity) }
        add(R.drawable.ic_drawer_share, R.string.drawer_share) { AppActions.share(activity) }
        add(R.drawable.ic_drawer_settings, R.string.settings_title, actions.onSettings)

        image.circular = true
        panel.findViewById<View>(R.id.drawer_player).setOnClickListener {
            close()
            if (MusicPlayer.current != null) activity.openNowPlaying() else actions.onStartPlaying()
        }
    }

    fun show() {
        val top = host.paddingTop
        val bottom = host.paddingBottom
        panel.findViewById<View>(R.id.drawer_header).updatePadding(top = top)
        val player: View = panel.findViewById(R.id.drawer_player)
        player.layoutParams.height += bottom
        player.updatePadding(bottom = bottom)

        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        params.topMargin = -top
        params.bottomMargin = -bottom
        host.clipToPadding = false
        host.addView(scrim, params)
        activity.onBackPressedDispatcher.addCallback(activity, back)
        MusicPlayer.addListener(this)
        bindPlayer()

        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(200).start()
        panel.translationX = -panelWidth
        panel.animate().translationX(0f).setDuration(320).setInterpolator(Animations.smooth).start()
    }

    fun close() {
        if (closed) return
        closed = true
        back.remove()
        MusicPlayer.removeListener(this)
        artwork.shutdown()
        panel.animate().translationX(-panelWidth).setDuration(240).setInterpolator(Animations.smooth).start()
        scrim.animate().alpha(0f).setDuration(240).withEndAction { host.removeView(scrim) }.start()
    }

    override fun onPlaybackChanged() = bindPlayer()

    private fun bindPlayer() {
        val song = MusicPlayer.current
        if (song == null) {
            shownSongId = null
            title.setText(R.string.drawer_nothing_playing)
            artist.setText(R.string.drawer_tap_to_play)
            image.tag = null
            showArtwork(false)
            return
        }
        if (shownSongId == song.id) return
        shownSongId = song.id
        title.text = song.title
        artist.text = song.artist
        showArtwork(false)
        artwork.loadFirst(image, listOf(song.id)) { bitmap ->
            showArtwork(bitmap != null)
            if (bitmap != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blur.setImageBitmap(bitmap)
                blur.setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.CLAMP))
                blur.isVisible = true
            }
        }
    }

    private fun showArtwork(show: Boolean) {
        image.isVisible = show
        disc.isVisible = !show
        if (!show) blur.isVisible = false
    }
}
