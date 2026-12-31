package com.musicplayre.audiocutter.models

import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R

enum class RepeatMode(@param:StringRes val label: Int) {
    OFF(R.string.repeat_off),
    ALL(R.string.repeat_all),
    ONE(R.string.repeat_one)
}
