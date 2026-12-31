package com.musicplayre.audiocutter.models

import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R

enum class GridStyle(@param:StringRes val label: Int) {
    NORMAL(R.string.style_normal),
    CARD(R.string.style_card),
    COLORED_CARD(R.string.style_colored_card),
    CIRCULAR(R.string.style_circular),
    GRADIENT(R.string.style_gradient)
}
