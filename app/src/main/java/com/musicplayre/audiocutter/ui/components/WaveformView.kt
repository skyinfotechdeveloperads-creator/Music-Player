package com.musicplayre.audiocutter.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.animation.LinearInterpolator
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppTheme
import kotlin.math.PI
import kotlin.math.sin

/** Flowing pink waves shown behind the song that is currently playing. */
class WaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val pink = AppTheme.accent(context)
    private val path = Path()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.7f * density
        strokeCap = Paint.Cap.ROUND
    }
    private var phase = 0.6f
    private var animator: ValueAnimator? = null

    var animate = false
        set(value) {
            field = value
            updateAnimation()
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        paint.shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(ColorUtils.setAlphaComponent(pink, 40), pink, ColorUtils.setAlphaComponent(pink, 150)),
            floatArrayOf(0f, 0.35f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val center = height / 2f
        val amplitude = height * 0.26f
        val start = w * 0.12f
        for (line in 0 until LINES) {
            path.reset()
            val offset = phase + line * 0.32f
            val scale = 1f - line * 0.08f
            var x = start
            val step = 4f * density
            while (x <= w + step) {
                val t = (x - start) / (w - start)
                val envelope = sin(t * PI).toFloat() * 0.6f + 0.4f
                val wave = sin(t * 2.2f * PI.toFloat() * 1.4f + offset) * 0.75f +
                    sin(t * 5.1f * PI.toFloat() - offset * 2f) * 0.25f
                val y = center + wave * amplitude * scale * envelope
                if (x == start) path.moveTo(x, y) else path.lineTo(x, y)
                x += step
            }
            paint.alpha = 110 - line * 13
            canvas.drawPath(path, paint)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimation()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateAnimation()
    }

    private fun updateAnimation() {
        val shouldRun = animate && isAttachedToWindow && isShown
        if (shouldRun && animator == null) {
            animator = ValueAnimator.ofFloat(0f, (2 * PI).toFloat()).apply {
                duration = 3200
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (!shouldRun) {
            animator?.cancel()
            animator = null
        }
    }

    private companion object {
        const val LINES = 7
    }
}
