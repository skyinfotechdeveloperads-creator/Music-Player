package com.musicplayre.audiocutter.ui.components

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme

/** Vertical equalizer band slider. */
class VerticalSlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val rect = RectF()
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AppTheme.accent(context) }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.white) }
    private var animator: ValueAnimator? = null

    var value = 0.5f
        private set
    var onChanged: ((Float) -> Unit)? = null

    fun setValue(newValue: Float, animate: Boolean = false) {
        animator?.cancel()
        val target = newValue.coerceIn(0f, 1f)
        if (!animate) {
            value = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(value, target).apply {
            duration = 320
            interpolator = Animations.smooth
            addUpdateListener { value = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        track.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            ContextCompat.getColor(context, R.color.surface_dark),
            ContextCompat.getColor(context, R.color.player_track),
            Shader.TileMode.CLAMP
        )
    }

    private val inset get() = 6 * density

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val half = 1.75f * density
        val top = inset
        val bottom = height - inset
        rect.set(cx - half, top, cx + half, bottom)
        canvas.drawRoundRect(rect, half, half, track)
        val y = bottom - (bottom - top) * value
        rect.top = y
        canvas.drawRoundRect(rect, half, half, fill)
        canvas.drawCircle(cx, y, 4.5f * density, knob)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        animator?.cancel()
        value = ((height - inset - event.y) / (height - 2 * inset)).coerceIn(0f, 1f)
        invalidate()
        onChanged?.invoke(value)
        return true
    }
}
