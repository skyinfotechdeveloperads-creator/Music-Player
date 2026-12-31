package com.musicplayre.audiocutter.ui.components

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme

/** Pink playback bar that can be dragged to seek. */
class PlayerSeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.seek_track)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        strokeWidth = density
        strokeCap = Paint.Cap.ROUND
    }
    private var progress = 0f
    var isDragging = false
        private set
    var onSeek: ((Float, Boolean) -> Unit)? = null
    var thickness = 2f
    var showShine = true

    fun setProgress(value: Float) {
        if (isDragging) return
        progress = value.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fill.shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f, AppTheme.accent(context), AppTheme.accentLight(context), Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val half = (if (isDragging) thickness + 1f else thickness) * density
        val cy = height / 2f
        rect.set(0f, cy - half, width.toFloat(), cy + half)
        canvas.drawRoundRect(rect, half, half, track)
        val end = width * progress
        if (end <= 0f) return
        rect.right = end.coerceAtLeast(half * 2)
        canvas.drawRoundRect(rect, half, half, fill)
        if (!showShine) return
        val shineEnd = end - 2 * density
        val shineStart = (shineEnd - 104 * density).coerceAtLeast(2 * density)
        if (shineEnd > shineStart) {
            shine.shader = LinearGradient(shineStart, 0f, shineEnd, 0f, Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP)
            canvas.drawLine(shineStart, cy, shineEnd, cy, shine)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val value = (event.x / width).coerceIn(0f, 1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent.requestDisallowInterceptTouchEvent(true)
                isDragging = true
                progress = value
                onSeek?.invoke(value, false)
            }
            MotionEvent.ACTION_MOVE -> {
                progress = value
                onSeek?.invoke(value, false)
            }
            MotionEvent.ACTION_UP -> {
                progress = value
                isDragging = false
                onSeek?.invoke(value, true)
            }
            MotionEvent.ACTION_CANCEL -> isDragging = false
        }
        invalidate()
        return true
    }
}
