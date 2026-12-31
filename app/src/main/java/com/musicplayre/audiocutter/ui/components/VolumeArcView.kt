package com.musicplayre.audiocutter.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Arc shaped volume control drawn around the circular artwork. */
class VolumeArcView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val arc = RectF()
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.player_track)
    }
    private val fill = Paint(track).apply { color = AppTheme.accent(context) }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.white) }
    private var dragging = false

    /** When true the arc wraps most of the circle with a gap at the bottom. */
    var ring = false
        set(value) { field = value; invalidate() }

    private val startAngle get() = if (ring) 120f else 180f
    private val sweep get() = if (ring) 300f else 180f

    var volume = 0.5f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }
    var onVolumeChanged: ((Float) -> Unit)? = null

    private val cx get() = width / 2f
    private val cy get() = height / 2f
    private val radius get() = minOf(width, height) / 2f - 6 * density

    override fun onDraw(canvas: Canvas) {
        arc.set(cx - radius, cy - radius, cx + radius, cy + radius)
        canvas.drawArc(arc, startAngle, sweep, false, track)
        canvas.drawArc(arc, startAngle, sweep * volume, false, fill)
        val angle = Math.toRadians((startAngle + sweep * volume).toDouble())
        canvas.drawCircle(cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat(), 5 * density, knob)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = event.x - cx
        val dy = event.y - cy
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragging = (ring || dy < 12 * density) && abs(hypot(dx, dy) - radius) < 18 * density
                if (!dragging) return false
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        if (dragging) {
            val degrees = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
            var offset = (degrees - startAngle + 720f) % 360f
            if (offset > sweep) offset = if (offset - sweep < (360f - sweep) / 2) sweep else 0f
            volume = offset / sweep
            onVolumeChanged?.invoke(volume)
        }
        return true
    }
}
