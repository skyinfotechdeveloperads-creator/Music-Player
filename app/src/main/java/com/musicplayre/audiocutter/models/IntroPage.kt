package com.musicplayre.audiocutter.models

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R

/** Position of an element inside the 720 x 765 illustration area of the design. */
data class DesignBounds(val x: Float, val y: Float, val width: Float, val height: Float)

data class IntroPage(
    @param:DrawableRes val image: Int,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
    val imageBounds: DesignBounds,
    val shadowBounds: DesignBounds
) {
    companion object {
        const val HERO_WIDTH = 720f
        const val HERO_HEIGHT = 765f

        /** Converts a design pixel value into screen pixels for the given screen width. */
        fun scale(designPx: Float, screenWidth: Int): Float = designPx * screenWidth / HERO_WIDTH

        val pages = listOf(
            IntroPage(
                image = R.drawable.intro_1,
                title = R.string.intro_title_1,
                description = R.string.intro_desc_1,
                imageBounds = DesignBounds(52f, 146f, 592f, 515f),
                shadowBounds = DesignBounds(153f, 698f, 413f, 48f)
            ),
            IntroPage(
                image = R.drawable.intro_2,
                title = R.string.intro_title_2,
                description = R.string.intro_desc_2,
                imageBounds = DesignBounds(63f, 0f, 594f, 649f),
                shadowBounds = DesignBounds(153f, 698f, 413f, 48f)
            ),
            IntroPage(
                image = R.drawable.intro_3,
                title = R.string.intro_title_3,
                description = R.string.intro_desc_3,
                imageBounds = DesignBounds(41f, 146f, 638f, 475f),
                shadowBounds = DesignBounds(309f, 694f, 275f, 48f)
            )
        )
    }
}
