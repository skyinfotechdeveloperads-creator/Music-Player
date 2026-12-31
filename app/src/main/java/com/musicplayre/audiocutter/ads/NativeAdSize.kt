package com.musicplayre.audiocutter.ads

import androidx.annotation.LayoutRes
import com.musicplayre.audiocutter.R

/** Available native ad layouts. [heightDp] must match the layout height. */
enum class NativeAdSize(@param:LayoutRes val layout: Int, val heightDp: Int) {
    SMALL(R.layout.view_native_ad_small, 72),
    MEDIUM(R.layout.view_native_ad_medium, 140),
    BIG(R.layout.view_native_ad_big, 280)
}
