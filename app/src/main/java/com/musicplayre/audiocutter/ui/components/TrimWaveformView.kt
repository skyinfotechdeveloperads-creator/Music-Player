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
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/** Waveform with draggable start and end handles for trimming a song. */
class TrimWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val accent = AppTheme.accent(context)
    private val textColor = ContextCompat.getColor(context, R.color.white)
    private val rect = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.bottom_nav_inactive)
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 1.2f * density
    }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f * density
        typeface = ResourcesCompat.getFont(context, R.font.jost_regular)
        textAlign = Paint.Align.CENTER
    }
    private val background = ContextCompat.getColor(context, R.color.surface_dark)
    private val border = ContextCompat.getColor(context, R.color.seek_track)

    var duration = 1000
        private set
    var start = 0
        private set
    var end = 1000
        private set
    var minLength = 1000
    var playhead = -1
        set(value) { field = value; invalidate() }
    var levels = FloatArray(BARS) { 0.15f + 0.1f * abs(sin(it * 0.4f)) }
        set(value) { field = value; invalidate() }
    var onRangeChanged: ((Int, Int) -> Unit)? = null

    private var dragging = NONE

    private val side get() = 18 * density
    private val top get() = 40 * density
    private val bottom get() = height - 18 * density

    fun setDuration(ms: Int) {
        duration = ms.coerceAtLeast(minLength)
        start = 0
        end = minOf(duration, DEFAULT_LENGTH)
        invalidate()
    }

    fun setRange(newStart: Int, newEnd: Int) {
        start = newStart.coerceIn(0, duration - minLength)
        end = newEnd.coerceIn(start + minLength, duration)
        invalidate()
        onRangeChanged?.invoke(start, end)
    }

    private fun x(ms: Int) = side + (width - 2 * side) * ms / duration.toFloat()
    private fun ms(x: Float) = (((x - side) / (width - 2 * side)) * duration).toInt().coerceIn(0, duration)

    override fun onDraw(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = background
        rect.set(0f, top, width.toFloat(), bottom)
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.25f * density
        paint.color = border
        canvas.drawRect(rect, paint)
        paint.style = Paint.Style.FILL

        val cy = (top + bottom) / 2
        val amplitude = (bottom - top) * 0.38f
        val step = (width - 2 * side) / levels.size
        levels.forEachIndexed { i, level ->
            val px = side + step * (i + 0.5f)
            val h = level * amplitude
            canvas.drawLine(px, cy - h, px, cy + h, wave)
        }

        val sx = x(start)
        val ex = x(end)
        paint.color = ColorUtils.setAlphaComponent(accent, 54)
        canvas.drawRect(sx, top, ex, bottom, paint)

        if (playhead in start..end) {
            paint.color = textColor
            val px = x(playhead)
            canvas.drawRect(px - 0.75f * density, top, px + 0.75f * density, bottom, paint)
        }

        paint.color = accent
        canvas.drawRect(sx - density, top, sx + density, bottom, paint)
        canvas.drawRect(ex - density, top, ex + density, bottom, paint)
        drawHandle(canvas, sx, top - 8 * density)
        drawHandle(canvas, ex, bottom + 8 * density)

        label.color = textColor
        val baseline = 12 * density
        val startText = format(start)
        val endText = format(end)
        val lengthText = format(end - start)
        val gap = 6 * density
        val startHalf = label.measureText(startText) / 2 + 4 * density
        val endHalf = label.measureText(endText) / 2 + 4 * density
        val lengthHalf = label.measureText(lengthText) / 2
        var startX = sx.coerceIn(startHalf, width - startHalf)
        var endX = ex.coerceIn(endHalf, width - endHalf)
        val spacing = startHalf + endHalf + gap
        if (endX - startX < spacing) {
            val center = ((startX + endX) / 2).coerceIn(startHalf + spacing / 2, width - endHalf - spacing / 2)
            startX = center - spacing / 2
            endX = center + spacing / 2
        }
        canvas.drawText(startText, startX, baseline, label)
        canvas.drawText(endText, endX, baseline, label)
        val middle = (startX + endX) / 2
        if (middle - lengthHalf > startX + startHalf && middle + lengthHalf < endX - endHalf) {
            label.color = accent
            canvas.drawText(lengthText, middle, baseline + 2 * density, label)
        }
    }

    private fun drawHandle(canvas: Canvas, cx: Float, cy: Float) {
        paint.color = accent
        canvas.drawCircle(cx, cy, 8 * density, paint)
        paint.color = ContextCompat.getColor(context, R.color.on_accent)
        for (i in -1..1) {
            val lx = cx + i * 2.5f * density
            canvas.drawRect(lx - 0.5f * density, cy - 3 * density, lx + 0.5f * density, cy + 3 * density, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val ds = abs(event.x - x(start))
                val de = abs(event.x - x(end))
                dragging = when {
                    ds == de -> if (event.y < (top + bottom) / 2) START else END
                    ds < de -> START
                    else -> END
                }
                parent.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = NONE
                return true
            }
        }
        val value = ms(event.x) / 100 * 100
        when (dragging) {
            START -> setRange(value.coerceAtMost(end - minLength), end)
            END -> setRange(start, value.coerceAtLeast(start + minLength))
        }
        return true
    }

    companion object {
        const val BARS = 140
        private const val NONE = 0
        private const val START = 1
        private const val END = 2
        private const val DEFAULT_LENGTH = 30_000

        fun format(ms: Int): String {
            val tenths = ms / 100
            return String.format(Locale.US, "%02d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10)
        }
    }
}
