package com.musicplayre.audiocutter.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme

/** Round playback progress ring around the mini player play button. */
class CircularProgressView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val stroke = 1.75f * resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.player_button)
    }
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = ContextCompat.getColor(context, R.color.player_track)
    }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = AppTheme.accent(context)
    }
    private val arc = RectF()

    var progress = 0f
        set(value) {
            val clamped = value.coerceIn(0f, 1f)
            if (clamped != field) {
                field = clamped
                invalidate()
            }
        }

    override fun onDraw(canvas: Canvas) {
        val inset = stroke / 2f
        arc.set(inset, inset, width - inset, height - inset)
        canvas.drawOval(arc, fill)
        canvas.drawOval(arc, track)
        if (progress > 0f) canvas.drawArc(arc, -90f, 360f * progress, false, bar)
    }
}
