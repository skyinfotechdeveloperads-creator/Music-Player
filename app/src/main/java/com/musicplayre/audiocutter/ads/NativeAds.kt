package com.musicplayre.audiocutter.ads

import android.widget.FrameLayout
import androidx.core.view.isVisible

/** Loads one native ad into a screen container. */
object NativeAds {

    fun show(container: FrameLayout?, size: NativeAdSize): NativeAdSlot? {
        if (container == null || !AdsConfig.ENABLED) return null
        return NativeAdSlot(container, size).also {
            it.load(0)
            it.show(0)
        }
    }

    /** Shows the ad only while [hasContent] is true. Empty screens stay without an ad. */
    fun bind(
        slot: NativeAdSlot?,
        container: FrameLayout?,
        size: NativeAdSize,
        hasContent: Boolean
    ): NativeAdSlot? {
        if (!hasContent) {
            slot?.setHasContent(false)
            container?.isVisible = false
            return slot
        }
        val ad = slot ?: show(container, size)
        ad?.setHasContent(true)
        return ad
    }
}
