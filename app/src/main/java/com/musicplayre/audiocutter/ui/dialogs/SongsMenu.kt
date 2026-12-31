package com.musicplayre.audiocutter.ui.dialogs

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.transition.ChangeBounds
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.models.ArtistSort
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.models.PlaylistSort
import com.musicplayre.audiocutter.models.PlayerTheme
import com.musicplayre.audiocutter.models.RepeatMode
import com.musicplayre.audiocutter.models.SongSort
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.MusicPlayer

/** Popup with grid size, grid style, sort order and settings for the songs screen. */
class SongsMenu(
    private val anchor: View,
    private val library: LibraryRepository,
    private val onLayoutChanged: () -> Unit,
    private val onSortChanged: () -> Unit,
    private val onSettingsChanged: () -> Unit,
    private val albums: Boolean = false,
    private val onNewPlaylist: (() -> Unit)? = null,
    private val artists: Boolean = false
) {
    private val playlists = onNewPlaylist != null
    private var gridSize: Int
        get() = when {
            artists -> library.artistGridSize
            playlists -> library.playlistGridSize
            albums -> library.albumGridSize
            else -> library.gridSize
        }
        set(value) {
            when {
                artists -> library.artistGridSize = value
                playlists -> library.playlistGridSize = value
                albums -> library.albumGridSize = value
                else -> library.gridSize = value
            }
        }
    private var gridStyle: GridStyle
        get() = if (albums) library.albumGridStyle else library.gridStyle
        set(value) { if (albums) library.albumGridStyle = value else library.gridStyle = value }
    private var sort: SongSort
        get() = if (albums) library.albumSort else library.sort
        set(value) { if (albums) library.albumSort = value else library.sort = value }

    private val context = anchor.context
    private val density = context.resources.displayMetrics.density
    private val inflater = LayoutInflater.from(context)
    private val container = FrameLayout(context)
    private val panel = inflater.inflate(R.layout.popup_songs_menu, container, false) as LinearLayout
    private val popup: PopupWindow

    init {
        panel.elevation = 6 * density
        panel.clipToOutline = true
        container.clipChildren = false
        container.clipToPadding = false
        container.setPadding(dp(8), dp(4), dp(8), dp(12))
        container.addView(panel, FrameLayout.LayoutParams(dp(110), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END))
        container.setOnClickListener { popup.dismiss() }
        popup = PopupWindow(container, dp(190), ViewGroup.LayoutParams.WRAP_CONTENT, true).apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            isOutsideTouchable = true
            animationStyle = R.style.MusicPopupAnimation
        }
    }

    fun show() {
        showMain()
        popup.showAsDropDown(anchor, dp(8), dp(3.5f), Gravity.END)
    }

    private fun showMain() {
        if (artists) {
            page(115) {
                action(R.string.menu_grid_size, arrow = true) { showGridSize() }
                action(R.string.menu_sort_order, arrow = true) { showSort() }
                action(R.string.playlist_settings, arrow = false) { showSettings() }
            }
            return
        }
        val newPlaylist = onNewPlaylist
        if (newPlaylist != null) {
            page(115) {
                action(R.string.menu_grid_size, arrow = true) { showGridSize() }
                action(R.string.menu_sort_order, arrow = true) { showSort() }
                action(R.string.playlist_new, arrow = false) {
                    popup.dismiss()
                    newPlaylist()
                }
                action(R.string.playlist_settings, arrow = false) { showSettings() }
            }
            return
        }
        page(110) {
            action(R.string.menu_grid_size, arrow = true) { showGridSize() }
            action(R.string.menu_grid_style, arrow = true) { showGridStyle() }
            action(R.string.menu_sort_order, arrow = false) { showSort() }
            action(R.string.menu_setting, arrow = false) { showSettings() }
        }
    }

    private fun showGridSize() = page(112, R.string.menu_grid_size) {
        (1..4).forEach { size ->
            choice(size.toString(), size == gridSize) {
                gridSize = size
                onLayoutChanged()
            }
        }
    }

    private fun showGridStyle() = page(140, R.string.menu_grid_style) {
        GridStyle.entries.forEach { style ->
            choice(context.getString(style.label), style == gridStyle) {
                gridStyle = style
                if (style != GridStyle.NORMAL && gridSize == 1) gridSize = 3
                onLayoutChanged()
            }
        }
    }

    private fun showSort() = page(140, R.string.menu_sort_order) {
        if (artists) {
            ArtistSort.entries.forEach { option ->
                choice(context.getString(option.label), option == library.artistSort) {
                    library.artistSort = option
                    onSortChanged()
                }
            }
            return@page
        }
        if (playlists) {
            PlaylistSort.entries.forEach { option ->
                choice(context.getString(option.label), option == library.playlistSort) {
                    library.playlistSort = option
                    onSortChanged()
                }
            }
            return@page
        }
        SongSort.entries.forEach { option ->
            choice(context.getString(option.label), option == sort) {
                sort = option
                onSortChanged()
            }
        }
    }

    private fun showSettings() = page(165, R.string.menu_setting) {
        toggle(R.string.setting_waveform, library.waveformEnabled) {
            library.waveformEnabled = it
            onSettingsChanged()
        }
        toggle(R.string.setting_repeat, MusicPlayer.repeatMode != RepeatMode.OFF) {
            MusicPlayer.updateRepeat(if (it) RepeatMode.ALL else RepeatMode.OFF)
        }
        toggle(R.string.setting_circular_player, library.playerTheme == PlayerTheme.CIRCULAR) {
            library.playerTheme = if (it) PlayerTheme.CIRCULAR else PlayerTheme.NORMAL
        }
        action(R.string.setting_reset, arrow = false) {
            when {
                artists -> library.resetArtistView()
                playlists -> library.resetPlaylistView()
                albums -> library.resetAlbumView()
                else -> library.resetView()
            }
            onLayoutChanged()
            onSortChanged()
            popup.dismiss()
        }
    }

    private fun page(width: Int, @StringRes title: Int? = null, build: () -> Unit) {
        if (popup.isShowing) {
            val transition = TransitionSet()
                .addTransition(ChangeBounds())
                .addTransition(Fade())
                .setDuration(240)
                .setInterpolator(Animations.smooth)
            TransitionManager.beginDelayedTransition(container, transition)
        }
        panel.removeAllViews()
        panel.layoutParams = panel.layoutParams.apply { this.width = dp(width) }
        if (title != null) {
            panel.addView(TextView(context).apply {
                setText(title)
                setTextColor(AppTheme.accent(context))
                typeface = ResourcesCompat.getFont(context, R.font.jost_medium)
                includeFontPadding = false
                textSize = 12.5f
                setPadding(dp(15), dp(2), dp(12), dp(6))
                setOnClickListener { showMain() }
            })
        }
        build()
    }

    private fun row(label: String): View {
        val row = inflater.inflate(R.layout.item_popup_option, panel, false)
        row.findViewById<TextView>(R.id.popup_label).text = label
        panel.addView(row)
        return row
    }

    private fun action(@StringRes label: Int, arrow: Boolean, onClick: () -> Unit) {
        val row = row(context.getString(label))
        row.findViewById<View>(R.id.popup_arrow).isVisible = arrow
        row.setOnClickListener { onClick() }
    }

    private fun choice(label: String, selected: Boolean, onSelect: () -> Unit) {
        val row = row(label)
        row.findViewById<TextView>(R.id.popup_label).textSize = 12.5f
        val radio = row.findViewById<View>(R.id.popup_radio)
        radio.isVisible = true
        radio.isSelected = selected
        row.setOnClickListener {
            for (i in 0 until panel.childCount) {
                panel.getChildAt(i).findViewById<View>(R.id.popup_radio)?.isSelected = false
            }
            radio.isSelected = true
            Animations.pop(radio)
            onSelect()
            panel.postDelayed({ if (popup.isShowing) popup.dismiss() }, 220)
        }
    }

    private fun toggle(@StringRes label: Int, initial: Boolean, onChange: (Boolean) -> Unit) {
        val row = row(context.getString(label))
        row.findViewById<TextView>(R.id.popup_label).textSize = 12.5f
        val radio = row.findViewById<View>(R.id.popup_radio)
        radio.isVisible = true
        radio.isSelected = initial
        row.setOnClickListener {
            radio.isSelected = !radio.isSelected
            Animations.pop(radio)
            onChange(radio.isSelected)
        }
    }

    private fun dp(value: Int) = (value * density).toInt()
    private fun dp(value: Float) = (value * density).toInt()
}
