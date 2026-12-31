package com.musicplayre.audiocutter.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme

/** Compact on/off switch. */
class ToggleSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val offTrack = ContextCompat.getColor(context, R.color.surface_dark)
    private val onTrack = ContextCompat.getColor(context, R.color.white)
    private val offKnob = ContextCompat.getColor(context, R.color.handle_gray)
    private val onKnob = AppTheme.accent(context)
    private var position = 0f
    private var animator: ValueAnimator? = null

    /** Track color used while off, for switches placed on a surface. */
    var offColor = offTrack

    var isChecked = false
        private set
    var onChanged: ((Boolean) -> Unit)? = null

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener {
            setChecked(!isChecked, animate = true)
            onChanged?.invoke(isChecked)
        }
    }

    fun setChecked(checked: Boolean, animate: Boolean = false) {
        isChecked = checked
        isSelected = checked
        val target = if (checked) 1f else 0f
        animator?.cancel()
        if (!animate) {
            position = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(position, target).apply {
            duration = 200
            interpolator = Animations.smooth
            addUpdateListener { position = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize((32 * density).toInt(), widthMeasureSpec),
            resolveSize((28 * density).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        val w = 20 * density
        val h = 12 * density
        val left = (width - w) / 2
        val top = (height - h) / 2
        rect.set(left, top, left + w, top + h)
        paint.color = ColorUtils.blendARGB(offColor, onTrack, position)
        canvas.drawRoundRect(rect, h / 2, h / 2, paint)
        val r = 4.8f * density
        val cx = left + h / 2 + (w - h) * position
        paint.color = ColorUtils.blendARGB(offKnob, onKnob, position)
        canvas.drawCircle(cx, top + h / 2, r, paint)
    }
}
