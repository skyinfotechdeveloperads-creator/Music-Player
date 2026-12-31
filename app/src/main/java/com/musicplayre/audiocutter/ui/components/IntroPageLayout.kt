package com.musicplayre.audiocutter.ui.components

import android.content.Context
import android.util.AttributeSet
import android.view.ViewGroup
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.models.IntroPage

/**
 * Stacks the intro illustration above its text. When space is short the illustration
 * shrinks and keeps its design proportions.
 */
class IntroPageLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : ViewGroup(context, attrs) {

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val hero = getChildAt(0) as ViewGroup
        val text = getChildAt(1)
        val content = hero.findViewById<ViewGroup>(R.id.intro_hero_content)
        fun px(value: Float) = IntroPage.scale(value, width).toInt()
        fun exactly(value: Int) = MeasureSpec.makeMeasureSpec(value, MeasureSpec.EXACTLY)

        val ratio = IntroPage.HERO_HEIGHT / IntroPage.HERO_WIDTH
        val full = (width * ratio).toInt()
        val unspecified = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        text.measure(exactly(width), unspecified)
        val inner = text.measuredHeight - text.paddingTop - text.paddingBottom
        val compact = inner + px(65f) + px(24f) + full > height
        val top = px(if (compact) 24f else 65f)
        val bottom = px(if (compact) 12f else 24f)
        if (text.paddingTop != top || text.paddingBottom != bottom || text.paddingLeft != px(32f)) {
            text.setPadding(px(32f), top, px(32f), bottom)
            text.measure(exactly(width), unspecified)
        }

        val heroHeight = (height - text.measuredHeight).coerceIn(0, full)
        content.layoutParams.width = if (heroHeight == full) width else (heroHeight / ratio).toInt()
        content.layoutParams.height = heroHeight
        content.forceLayout()
        hero.forceLayout()
        hero.measure(exactly(width), exactly(heroHeight))
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val hero = getChildAt(0)
        val text = getChildAt(1)
        hero.layout(0, 0, hero.measuredWidth, hero.measuredHeight)
        text.layout(0, hero.measuredHeight, text.measuredWidth, hero.measuredHeight + text.measuredHeight)
    }
}
