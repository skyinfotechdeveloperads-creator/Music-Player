package com.musicplayre.audiocutter.ui.components

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.content.ContextCompat
import com.musicplayre.audiocutter.R

/** Rounded song artwork that falls back to a scaled record icon. */
class SongArtworkView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : AppCompatImageView(context, attrs) {

    private val density = resources.displayMetrics.density
    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.surface_dark)
    }
    private var record = ContextCompat.getDrawable(context, R.drawable.ic_cd)!!.mutate()
    private var playingRecord = ContextCompat.getDrawable(context, R.drawable.ic_cd_playing)!!.mutate()
    private val clipPath = Path()
    private val bounds = RectF()

    var placeholderColor: Int
        get() = backgroundPaint.color
        set(value) { backgroundPaint.color = value; invalidate() }

    var cornerRadius = 9 * density
        set(value) { field = value; updateShape() }
    var circular = false
        set(value) { field = value; updateShape() }
    var roundBottom = true
        set(value) { field = value; updateShape() }
    var roundTop = true
        set(value) { field = value; updateShape() }

    fun setPlaceholder(@DrawableRes icon: Int, @DrawableRes playingIcon: Int = icon) {
        record = ContextCompat.getDrawable(context, icon)!!.mutate()
        playingRecord = ContextCompat.getDrawable(context, playingIcon)!!.mutate()
        invalidate()
    }
    /** Height / width. Zero keeps the measured size. */
    var aspectRatio = 0f
        set(value) { field = value; requestLayout() }
    var recordScale = 0.54f
        set(value) { field = value; invalidate() }
    var recordOffsetY = 0f
        set(value) { field = value; invalidate() }
    /** Keeps the top of the artwork visible when it has to be cropped. */
    var alignTop = false
        set(value) {
            field = value
            scaleType = if (value) ScaleType.MATRIX else ScaleType.CENTER_CROP
            updateMatrix()
        }

    var playing = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        scaleType = ScaleType.CENTER_CROP
        background = ColorDrawable(Color.TRANSPARENT)
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                if (circular) {
                    outline.setOval(0, 0, view.width, view.height)
                } else {
                    val extra = if (roundBottom) 0 else cornerRadius.toInt()
                    val top = if (roundTop) 0 else -cornerRadius.toInt()
                    outline.setRoundRect(0, top, view.width, view.height + extra, cornerRadius)
                }
            }
        }
        clipToOutline = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (aspectRatio > 0f) {
            val width = MeasureSpec.getSize(widthMeasureSpec)
            setMeasuredDimension(width, (width * aspectRatio).toInt())
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateShape()
        updateMatrix()
    }

    override fun setImageDrawable(drawable: android.graphics.drawable.Drawable?) {
        super.setImageDrawable(drawable)
        if (alignTop) updateMatrix()
    }

    private fun updateMatrix() {
        val image = drawable ?: return
        if (!alignTop || width == 0 || height == 0 || image.intrinsicWidth <= 0 || image.intrinsicHeight <= 0) return
        val scale = maxOf(width.toFloat() / image.intrinsicWidth, height.toFloat() / image.intrinsicHeight)
        imageMatrix = android.graphics.Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - image.intrinsicWidth * scale) / 2f, 0f)
        }
    }

    private fun updateShape() {
        bounds.set(0f, 0f, width.toFloat(), height.toFloat())
        clipPath.reset()
        if (circular) {
            clipPath.addOval(bounds, Path.Direction.CW)
        } else {
            val top = if (roundTop) cornerRadius else 0f
            val bottom = if (roundBottom) cornerRadius else 0f
            clipPath.addRoundRect(
                bounds, floatArrayOf(top, top, top, top, bottom, bottom, bottom, bottom), Path.Direction.CW
            )
        }
        invalidateOutline()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val save = canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(bounds, backgroundPaint)
        if (drawable == null) {
            val icon = if (playing) playingRecord else record
            val iconHeight = width * recordScale
            val iconWidth = iconHeight * icon.intrinsicWidth / icon.intrinsicHeight
            val left = (width - iconWidth) / 2f
            val top = (height - iconHeight) / 2f + recordOffsetY * height
            icon.setBounds(left.toInt(), top.toInt(), (left + iconWidth).toInt(), (top + iconHeight).toInt())
            icon.draw(canvas)
        } else {
            super.onDraw(canvas)
        }
        canvas.restoreToCount(save)
    }
}
