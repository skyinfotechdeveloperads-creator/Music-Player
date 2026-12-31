package com.musicplayre.audiocutter.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.models.EqualizerPreset
import com.musicplayre.audiocutter.models.PlayerTheme
import com.musicplayre.audiocutter.models.Song
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.PlayerSeekBar
import com.musicplayre.audiocutter.ui.components.SongArtworkView
import com.musicplayre.audiocutter.ui.components.VolumeArcView

/** Renders a still image of a player theme for the theme picker. */
object PlayerThemePreview {

    fun render(context: Context, theme: PlayerTheme, song: Song?, artwork: Bitmap?): Bitmap {
        val density = context.resources.displayMetrics.density
        val width = (360 * density).toInt()
        val height = (640 * density).toInt()
        val root = LayoutInflater.from(context).inflate(R.layout.view_now_playing, FrameLayout(context), false)
        val layout = PlayerThemeLayout(root, theme)
        root.findViewById<TextView>(R.id.player_title).text = song?.title ?: context.getString(R.string.tab_now_playing)
        root.findViewById<TextView>(R.id.player_artist).text = song?.artist ?: context.getString(R.string.app_name)
        root.findViewById<TextView>(R.id.player_elapsed).text = "01:25"
        root.findViewById<TextView>(R.id.player_duration).text = "03:46"
        root.findViewById<PlayerSeekBar>(R.id.player_seek).setProgress(0.4f)
        root.findViewById<VolumeArcView>(R.id.player_volume).volume = 0.7f
        layout.volumeBar?.setProgress(0.7f)
        layout.presetChip?.setText(EqualizerPreset.CLASSICAL.label)
        val art = root.findViewById<SongArtworkView>(R.id.player_art)
        if (artwork != null) {
            art.setImageBitmap(artwork)
            layout.background?.setImageBitmap(artwork)
            layout.glow?.setImageBitmap(artwork)
        }
        layout.glow?.isVisible = artwork != null
        layout.glow?.alpha = 0.2f
        root.findViewById<View>(R.id.player_prev_art).isVisible = layout.showsPeek
        root.findViewById<View>(R.id.player_next_art).isVisible = layout.showsPeek

        fun measure() {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, width, height)
        }
        measure()
        layout.sizeArtwork()
        if (!layout.plainTabs) {
            val tabs = root.findViewById<View>(R.id.player_tabs)
            root.findViewById<View>(R.id.player_tab_highlight).layoutParams.width = tabs.width / 2
        }
        measure()

        val scale = 0.5f
        val bitmap = createBitmap((width * scale).toInt(), (height * scale).toInt())
        val canvas = Canvas(bitmap)
        canvas.scale(scale, scale)
        root.draw(canvas)
        return bitmap
    }
}
