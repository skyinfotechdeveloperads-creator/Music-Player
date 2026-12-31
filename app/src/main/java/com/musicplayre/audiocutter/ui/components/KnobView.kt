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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Rotary control for bass and virtualizer. */
class KnobView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val accent = AppTheme.accent(context)
    private val arc = RectF()
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3 * density
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.knob_track)
    }
    private val fill = Paint(track).apply { color = accent }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG)
    private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.surface_dark) }
    private val marker = Paint(fill).apply { strokeWidth = 3.5f * density }
    private var animator: ValueAnimator? = null

    var value = 0f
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
        rim.shader = LinearGradient(
            0f, 0f, w.toFloat(), h.toFloat(),
            ContextCompat.getColor(context, R.color.knob_start),
            ContextCompat.getColor(context, R.color.knob_end),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - 2 * density
        arc.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(arc, START, SWEEP, false, track)
        if (value > 0f) canvas.drawArc(arc, START, SWEEP * value, false, fill)
        val body = r - 6 * density
        canvas.drawCircle(cx, cy, body, rim)
        canvas.drawCircle(cx, cy, body - 2.5f * density, face)
        val angle = Math.toRadians((START + SWEEP * value).toDouble())
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        val outer = body - 9 * density
        val inner = outer - 7 * density
        canvas.drawLine(cx + dx * inner, cy + dy * inner, cx + dx * outer, cy + dy * outer, marker)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        animator?.cancel()
        val degrees = Math.toDegrees(atan2(event.y - height / 2f, event.x - width / 2f).toDouble()).toFloat()
        var offset = (degrees - START + 720f) % 360f
        if (offset > SWEEP) offset = if (offset - SWEEP < (360f - SWEEP) / 2) SWEEP else 0f
        value = offset / SWEEP
        invalidate()
        onChanged?.invoke(value)
        return true
    }

    private companion object {
        const val START = 150f
        const val SWEEP = 240f
    }
}
