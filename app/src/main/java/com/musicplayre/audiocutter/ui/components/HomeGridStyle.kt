package com.musicplayre.audiocutter.ui.components

import android.graphics.drawable.GradientDrawable
import android.graphics.Outline
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import com.musicplayre.audiocutter.models.GridStyle
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme

/** Applies a grid style to a Home artist or album item. */
object HomeGridStyle {

    fun apply(root: View, style: GridStyle, widthDp: Int) {
        if (root.tag == style) return
        root.tag = style
        val context = root.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val size = dp(widthDp)
        val radius = 12 * density
        root.updateLayoutParams { width = size }
        val content = root.findViewById<View>(R.id.item_content)
        val image = root.findViewById<SongArtworkView>(R.id.styled_image)
        val gradient = root.findViewById<View>(R.id.styled_gradient)
        val text = root.findViewById<View>(R.id.styled_text)
        val title = root.findViewById<TextView>(R.id.styled_title)
        val subtitle = root.findViewById<TextView>(R.id.styled_subtitle)
        val shimmer = root.findViewById<View>(R.id.styled_shimmer)

        image.cornerRadius = radius
        image.recordScale = 0.3f
        image.updateLayoutParams { height = size }
        shimmer.updateLayoutParams { height = size }
        shimmer.background = GradientDrawable().apply {
            setColor(ContextCompat.getColor(context, R.color.shimmer_base))
            cornerRadius = if (style == GridStyle.CIRCULAR) size / 2f else radius
        }

        when (style) {
            GridStyle.CIRCULAR -> {
                image.circular = true
                title.gravity = Gravity.CENTER_HORIZONTAL
                subtitle.gravity = Gravity.CENTER_HORIZONTAL
                text.updateLayoutParams<FrameLayout.LayoutParams> { topMargin = size + dp(6) }
            }
            GridStyle.CARD, GridStyle.COLORED_CARD -> {
                image.roundBottom = false
                val footer = if (style == GridStyle.CARD) ContextCompat.getColor(context, R.color.card_footer)
                else ColorUtils.blendARGB(ContextCompat.getColor(context, R.color.surface_dark), AppTheme.accent(context), 0.28f)
                text.setBackgroundColor(footer)
                text.setPadding(dp(8), dp(7), dp(6), dp(7))
                text.updateLayoutParams<FrameLayout.LayoutParams> { topMargin = size }
                shimmer.updateLayoutParams { height = size + dp(38) }
                clip(content, radius)
            }
            GridStyle.GRADIENT -> {
                gradient.isVisible = true
                gradient.updateLayoutParams { height = size }
                title.setTextColor(ContextCompat.getColor(context, R.color.on_accent))
                subtitle.setTextColor(ContextCompat.getColor(context, R.color.on_overlay_muted))
                text.setPadding(dp(8), 0, dp(6), dp(7))
                text.updateLayoutParams<FrameLayout.LayoutParams> { gravity = Gravity.BOTTOM }
                clip(content, radius)
            }
            GridStyle.NORMAL -> Unit
        }
    }

    private fun clip(view: View, radius: Float) {
        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) = outline.setRoundRect(0, 0, v.width, v.height, radius)
        }
        view.clipToOutline = true
    }
}
