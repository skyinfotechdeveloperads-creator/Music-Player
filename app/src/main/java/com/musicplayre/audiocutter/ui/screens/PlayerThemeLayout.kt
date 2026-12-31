package com.musicplayre.audiocutter.ui.screens

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.musicplayre.audiocutter.models.PlayerTheme
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.PlayerSeekBar
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.components.VolumeArcView
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme

/** Arranges the now playing views for one of the player themes. */
class PlayerThemeLayout(val root: View, val theme: PlayerTheme) {

    enum class Action(@param:DrawableRes val icon: Int, @param:StringRes val label: Int) {
        FAVOURITE(R.drawable.ic_heart, R.string.action_favourite),
        PLAYLIST(R.drawable.ic_add_playlist, R.string.action_add_playlist),
        EQUALIZER(R.drawable.ic_equalizer, R.string.action_equalizer),
        TIMER(R.drawable.ic_timer, R.string.action_timer),
        QUEUE(R.drawable.ic_queue, R.string.action_queue)
    }

    private val context: Context = root.context
    private val density = context.resources.displayMetrics.density
    private val accent = AppTheme.accent(context)
    private val white = ContextCompat.getColor(context, R.color.white)
    private val muted = ContextCompat.getColor(context, R.color.bottom_nav_inactive)

    val panel: LinearLayout = root.findViewById(R.id.player_panel)
    private val handle: FrameLayout = root.findViewById(R.id.player_handle)
    private val pages: View = root.findViewById(R.id.player_pages)
    private val artArea: FrameLayout = root.findViewById(R.id.player_art_area)
    private val artContainer: FrameLayout = root.findViewById(R.id.player_art_container)
    private val art: SongArtworkView = root.findViewById(R.id.player_art)
    private val prevArt: SongArtworkView = root.findViewById(R.id.player_prev_art)
    private val nextArt: SongArtworkView = root.findViewById(R.id.player_next_art)
    private val hole: View = root.findViewById(R.id.player_record_hole)
    private val volume: VolumeArcView = root.findViewById(R.id.player_volume)
    private val volumeDown: View = root.findViewById(R.id.player_volume_down)
    private val volumeUp: View = root.findViewById(R.id.player_volume_up)
    private val infoRow: LinearLayout = root.findViewById(R.id.player_info_row)
    private val title: TextView = root.findViewById(R.id.player_title)
    private val artist: TextView = root.findViewById(R.id.player_artist)
    private val more: ImageView = root.findViewById(R.id.player_more)
    private val seekGroup: View = root.findViewById(R.id.player_seek_group)
    private val seek: PlayerSeekBar = root.findViewById(R.id.player_seek)
    private val actions: LinearLayout = root.findViewById(R.id.player_actions)
    private val controls: LinearLayout = root.findViewById(R.id.player_controls)
    private val shuffle: View = root.findViewById(R.id.player_shuffle)
    private val repeat: View = root.findViewById(R.id.player_repeat)
    private val lyricsBackground: SongArtworkView = root.findViewById(R.id.lyrics_background)

    val actionIcons = mutableMapOf<Action, ImageView>()
    var onAction: ((Action, ImageView) -> Unit)? = null
    var background: SongArtworkView? = null
        private set
    var glow: SongArtworkView? = null
        private set
    var volumeBar: PlayerSeekBar? = null
        private set
    var presetChip: TextView? = null
        private set
    var onVolumeStep: ((Boolean) -> Unit)? = null

    val showsPeek get() = theme == PlayerTheme.NORMAL || theme == PlayerTheme.CIRCULAR
    val spins get() = theme == PlayerTheme.CIRCULAR
    val plainTabs get() = theme != PlayerTheme.NORMAL

    init {
        panel.clipToOutline = true
        artArea.clipChildren = false
        artContainer.clipChildren = false
        (pages as ViewGroup).clipChildren = false
        prevArt.placeholderColor = 0xFF84E7FF.toInt()
        nextArt.placeholderColor = 0xFFFFDE84.toInt()
        art.cornerRadius = 37 * density
        art.recordScale = 0.32f
        listOf(prevArt, nextArt).forEach {
            it.isVisible = showsPeek
            it.circular = theme == PlayerTheme.CIRCULAR
            it.cornerRadius = 34 * density
            it.recordScale = 0.3f
        }
        lyricsBackground.cornerRadius = 37 * density
        lyricsBackground.recordScale = 0.32f
        hole.isVisible = theme == PlayerTheme.CIRCULAR
        volume.isVisible = theme == PlayerTheme.CIRCULAR || theme == PlayerTheme.BLUR
        volumeDown.isVisible = theme == PlayerTheme.CIRCULAR
        volumeUp.isVisible = theme == PlayerTheme.CIRCULAR
        art.circular = theme == PlayerTheme.CIRCULAR || theme == PlayerTheme.BLUR || theme == PlayerTheme.CARD

        when (theme) {
            PlayerTheme.NORMAL -> addActions(Action.entries)
            PlayerTheme.CIRCULAR -> circular()
            PlayerTheme.FULL -> full()
            PlayerTheme.BLUR -> blur()
            PlayerTheme.CARD -> card()
        }
        if (plainTabs) plainTabBar()
    }

    private fun circular() {
        addGlow()
        centerInfo()
        addActions(Action.entries)
        margins(actions, 22, 0)
        margins(controls, 26, 14)
    }

    private fun full() {
        artContainer.isVisible = false
        val host = FrameLayout(context)
        val outer = root as FrameLayout
        val index = outer.indexOfChild(panel)
        val params = panel.layoutParams
        outer.removeView(panel)
        host.background = panel.background
        host.clipToOutline = true
        host.isClickable = true
        panel.background = null
        outer.addView(host, index, params)

        val surface = ContextCompat.getColor(context, R.color.player_surface)
        background = SongArtworkView(context).apply {
            cornerRadius = 0f
            recordScale = 0.28f
            recordOffsetY = -0.2f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            host.addView(this, FrameLayout.LayoutParams(MATCH, MATCH))
        }
        host.addView(View(context).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    ColorUtils.setAlphaComponent(surface, 0),
                    ColorUtils.setAlphaComponent(surface, 0),
                    ColorUtils.setAlphaComponent(surface, 60),
                    ColorUtils.setAlphaComponent(surface, 230),
                    surface, surface, surface
                )
            )
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        host.addView(panel, FrameLayout.LayoutParams(MATCH, MATCH))

        infoRow.removeView(more)
        more.background = ContextCompat.getDrawable(context, R.drawable.bg_more_circle)
        handle.updateLayoutParams { height = dp(40) }
        handle.addView(more, FrameLayout.LayoutParams(dp(22), dp(22), Gravity.END or Gravity.TOP).apply {
            topMargin = dp(12)
            marginEnd = dp(12)
        })
        infoRow.setPadding(dp(26), 0, dp(26), 0)
        title.textSize = 17.5f
        title.typeface = ResourcesCompat.getFont(context, R.font.jost_medium)

        controls.addView(iconAction(Action.TIMER), 0, LinearLayout.LayoutParams(dp(36), dp(40)))
        controls.addView(iconAction(Action.QUEUE), LinearLayout.LayoutParams(dp(36), dp(40)))
        listOf(shuffle, repeat).forEach { it.updateLayoutParams { width = dp(36) } }
        listOf(R.id.player_previous, R.id.player_next).forEach { id ->
            root.findViewById<View>(id).updateLayoutParams<LinearLayout.LayoutParams> {
                width = dp(36)
                marginStart = dp(4)
                marginEnd = dp(4)
            }
        }
        addActions(listOf(Action.PLAYLIST, Action.EQUALIZER, Action.FAVOURITE))
        actions.setPadding(dp(40), 0, dp(40), 0)
        reorder(handle, pages, infoRow, seekGroup, controls, actions, volumeSlider())
        margins(controls, 14, 0)
        margins(actions, 18, 0)
    }

    private fun blur() {
        addGlow()
        volume.ring = true
        art.elevation = 0f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            art.setRenderEffect(RenderEffect.createBlurEffect(28f, 28f, Shader.TileMode.CLAMP))
        }
        art.alpha = 0.55f
        controls.removeView(shuffle)
        controls.removeView(repeat)
        panel.removeView(controls)
        margins(controls, 0, 0)
        controls.elevation = 8 * density
        artContainer.addView(controls, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER))
        val label = TextView(context).apply {
            setText(R.string.player_volume)
            setTextColor(white)
            textSize = 15f
            typeface = ResourcesCompat.getFont(context, R.font.jost_medium)
            includeFontPadding = false
            elevation = 8 * density
        }
        artContainer.addView(label, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
            bottomMargin = dp(2)
        })

        centerInfo()
        infoRow.gravity = Gravity.CENTER_VERTICAL
        infoRow.setPadding(dp(14), 0, dp(14), 0)
        infoRow.addView(shuffle, 0)
        infoRow.addView(repeat, 2)
        (more.parent as ViewGroup).removeView(more)
        handle.addView(more, FrameLayout.LayoutParams(dp(32), dp(28), Gravity.END or Gravity.TOP).apply {
            marginEnd = dp(10)
        })

        addActions(listOf(Action.FAVOURITE, Action.EQUALIZER, Action.TIMER, Action.QUEUE))
        actions.setPadding(dp(10), 0, dp(10), 0)
        margins(actions, 22, 0)
        reorder(handle, pages, infoRow, seekGroup, actions, playlistPill())
    }

    private fun card() {
        addGlow()
        centerInfo()
        title.textSize = 17.5f
        artist.textSize = 14.5f
        addActions(Action.entries)
        seek.showShine = false
        presetChip = TextView(context).apply {
            setBackgroundResource(R.drawable.bg_eq_chip)
            setTextColor(ContextCompat.getColor(context, R.color.on_accent))
            textSize = 13f
            typeface = ResourcesCompat.getFont(context, R.font.jost_medium)
            includeFontPadding = false
            gravity = Gravity.CENTER
            minWidth = dp(74)
            setPadding(dp(10), 0, dp(10), 0)
            isClickable = true
            isFocusable = true
            elevation = 8 * density
            Animations.pressable(this)
            artArea.addView(this, FrameLayout.LayoutParams(WRAP, dp(28), Gravity.START or Gravity.CENTER_VERTICAL).apply {
                marginStart = dp(20)
            })
        }
        reorder(handle, infoRow, pages, actions, seekGroup, controls, volumeSlider())
        margins(infoRow, 6, 6)
        margins(actions, 12, 0)
        margins(seekGroup, 10, 0)
        margins(controls, 10, 0)
    }

    private fun addGlow() {
        glow = SongArtworkView(context).apply {
            circular = true
            recordScale = 0f
            alpha = 0.5f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRenderEffect(RenderEffect.createBlurEffect(40f, 40f, Shader.TileMode.DECAL))
            } else {
                alpha = 0.18f
            }
            artContainer.addView(this, 0, FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER))
        }
    }

    private fun centerInfo() {
        infoRow.setPadding(dp(26), 0, dp(26), 0)
        title.gravity = Gravity.CENTER_HORIZONTAL
        artist.gravity = Gravity.CENTER_HORIZONTAL
        title.setTextColor(accent)
        title.typeface = ResourcesCompat.getFont(context, R.font.jost_medium)
        artist.setTextColor(white)
        // Keep the options button reachable without shifting the centered title.
        infoRow.removeView(more)
        val wrapper = infoRow.getChildAt(0)
        infoRow.removeView(wrapper)
        val frame = FrameLayout(context)
        frame.addView(wrapper, FrameLayout.LayoutParams(MATCH, WRAP).apply {
            marginStart = dp(28)
            marginEnd = dp(28)
        })
        frame.addView(more, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.END or Gravity.TOP))
        infoRow.addView(frame, LinearLayout.LayoutParams(0, WRAP, 1f))
    }

    private fun plainTabBar() {
        root.findViewById<View>(R.id.player_tab_divider).isVisible = false
        root.findViewById<View>(R.id.player_tab_highlight).isVisible = false
        listOf(R.id.tab_now_playing, R.id.tab_lyrics).forEach { id ->
            root.findViewById<View>(id).updateLayoutParams<LinearLayout.LayoutParams> {
                width = WRAP
                weight = 0f
            }
            root.findViewById<View>(id).setPadding(dp(9), 0, dp(9), 0)
        }
    }

    private fun addActions(list: List<Action>) {
        val inflater = LayoutInflater.from(context)
        list.forEach { action ->
            val item = inflater.inflate(R.layout.view_player_action, actions, false)
            val image = item.findViewById<ImageView>(R.id.player_action_icon)
            image.setImageResource(action.icon)
            image.imageTintList = ColorStateList.valueOf(muted)
            item.findViewById<TextView>(R.id.player_action_label).setText(action.label)
            item.setOnClickListener { onAction?.invoke(action, image) }
            Animations.pressable(item)
            actions.addView(item)
            actionIcons[action] = image
        }
    }

    private fun iconAction(action: Action): ImageView = ImageView(context).apply {
        setImageResource(action.icon)
        scaleType = ImageView.ScaleType.CENTER
        imageTintList = ColorStateList.valueOf(white)
        contentDescription = context.getString(action.label)
        isClickable = true
        isFocusable = true
        setOnClickListener { onAction?.invoke(action, this) }
        Animations.pressable(this, 0.86f)
        actionIcons[action] = this
    }

    private fun playlistPill(): View {
        val pill = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_player_pill)
            setPadding(dp(7), 0, dp(16), 0)
            isClickable = true
            isFocusable = true
            Animations.pressable(this)
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_play)
            scaleType = ImageView.ScaleType.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(white) }
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.seek_track))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        pill.addView(icon, LinearLayout.LayoutParams(dp(21), dp(21)))
        pill.addView(TextView(context).apply {
            setText(R.string.action_add_playlist)
            setTextColor(white)
            textSize = 13f
            typeface = ResourcesCompat.getFont(context, R.font.jost_regular)
            includeFontPadding = false
        }, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginStart = dp(9) })
        pill.setOnClickListener { onAction?.invoke(Action.PLAYLIST, icon) }
        pill.layoutParams = LinearLayout.LayoutParams(WRAP, dp(35)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(18)
            bottomMargin = dp(10)
        }
        return pill
    }

    private fun volumeSlider(): View {
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(56), 0, dp(56), 0)
        }
        fun step(icon: Int, up: Boolean) = ImageView(context).apply {
            setImageResource(icon)
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = context.getString(if (up) R.string.volume_up else R.string.volume_down)
            isClickable = true
            isFocusable = true
            setOnClickListener { onVolumeStep?.invoke(up) }
            row.addView(this, LinearLayout.LayoutParams(dp(24), dp(26)))
        }
        step(R.drawable.ic_volume_low, false)
        volumeBar = PlayerSeekBar(context).apply {
            thickness = 1.5f
            showShine = false
            contentDescription = context.getString(R.string.player_volume)
            row.addView(this, LinearLayout.LayoutParams(0, dp(26), 1f).apply {
                marginStart = dp(4)
                marginEnd = dp(4)
            })
        }
        step(R.drawable.ic_volume_high, true)
        row.layoutParams = LinearLayout.LayoutParams(MATCH, WRAP).apply {
            topMargin = dp(12)
            bottomMargin = dp(4)
        }
        return row
    }

    private fun reorder(vararg views: View) {
        views.forEach { (it.parent as? ViewGroup)?.removeView(it) }
        views.forEachIndexed { i, view -> panel.addView(view, i) }
    }

    private fun margins(view: View, top: Int, bottom: Int) =
        view.updateLayoutParams<LinearLayout.LayoutParams> {
            topMargin = dp(top)
            bottomMargin = dp(bottom)
        }

    fun sizeArtwork() {
        val available = artArea.height
        if (available <= 0) return
        val side: Int
        val height: Int
        val artScale: Float
        when (theme) {
            PlayerTheme.NORMAL, PlayerTheme.FULL -> {
                height = minOf(dp(290), available - dp(12)).coerceAtLeast(dp(80))
                side = (height * 247f / 266f).toInt()
                artScale = 1f
            }
            PlayerTheme.CIRCULAR -> {
                side = minOf(dp(270), available)
                height = side
                artScale = 0.85f
            }
            PlayerTheme.BLUR -> {
                side = minOf(dp(240), available - dp(8)).coerceAtLeast(dp(150))
                height = side
                artScale = 0.86f
            }
            PlayerTheme.CARD -> {
                side = minOf(dp(260), available - dp(8)).coerceAtLeast(dp(120))
                height = side
                artScale = 0.9f
            }
        }
        artContainer.updateLayoutParams { width = side; this.height = height }
        lyricsBackground.updateLayoutParams { width = side; this.height = height }
        art.updateLayoutParams<FrameLayout.LayoutParams> {
            if (artScale < 1f) {
                width = (side * artScale).toInt()
                this.height = width
            } else {
                width = MATCH
                this.height = MATCH
            }
        }
        glow?.updateLayoutParams {
            width = (side * (artScale + 0.08f)).toInt().coerceAtMost(side)
            this.height = width
        }
        presetChip?.translationY = side * 0.18f
        if (!showsPeek) return
        val circular = theme == PlayerTheme.CIRCULAR
        val peekWidth = if (circular) (side * 0.85f).toInt() else dp(200)
        val peekHeight = if (circular) peekWidth else (height * 0.74f).toInt()
        val visible = dp(if (circular) 24 else 21)
        prevArt.updateLayoutParams { width = peekWidth; this.height = peekHeight }
        nextArt.updateLayoutParams { width = peekWidth; this.height = peekHeight }
        prevArt.translationX = -(peekWidth - visible).toFloat()
        nextArt.translationX = (peekWidth - visible).toFloat()
    }

    /** The view that slides in and out. */
    val sheet: View get() = if (background != null) panel.parent as View else panel

    private fun dp(value: Int) = (value * density).toInt()

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
