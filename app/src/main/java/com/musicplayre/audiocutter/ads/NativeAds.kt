package com.musicplayre.audiocutter.ads

import android.widget.FrameLayout

/** Loads one native ad into a screen container. */
object NativeAds {

    fun show(container: FrameLayout?, size: NativeAdSize): NativeAdSlot? {
        if (container == null || !AdsConfig.ENABLED) return null
        return NativeAdSlot(container, size).also {
            it.load(0)
            it.show(0)
        }
    }
}
