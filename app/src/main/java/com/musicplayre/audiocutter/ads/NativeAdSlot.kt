package com.musicplayre.audiocutter.ads

import android.view.View
import android.widget.FrameLayout
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.ShimmerLayout
import com.musicplayre.audiocutter.utils.Animations

/**
 * Shows native ads in [container]. Each key, such as a page index, gets its own ad.
 * A loading placeholder holds the space until the ad arrives.
 */
class NativeAdSlot(private val container: FrameLayout, private val size: NativeAdSize) {

    private val context = container.context
    private val ads = mutableMapOf<Int, NativeAd>()
    private val views = mutableMapOf<Int, NativeAdView>()
    private val loading = mutableSetOf<Int>()
    private var current = 0
    private var shown: View? = null
    private var destroyed = false
    private var hasContent = true
    private val consentListener = {
        if (!destroyed && ConsentManager.canRequestAds && current !in ads) load(current)
    }

    private val placeholder = ShimmerLayout(context).apply {
        addView(View(context).apply { setBackgroundResource(R.drawable.bg_shimmer_block) })
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            (size.heightDp * resources.displayMetrics.density).toInt()
        )
    }

    init {
        ConsentManager.addListener(consentListener)
    }

    fun load(key: Int) {
        if (destroyed || !hasContent || !AdsConfig.ENABLED || key in ads || !loading.add(key)) return
        NativeAdManager.load(context) { ad ->
            loading -= key
            if (destroyed) {
                ad?.destroy()
                return@load
            }
            if (ad != null) ads[key] = ad
            render()
        }
        render()
    }

    fun show(key: Int) {
        current = key
        render()
    }

    /** Ads stay hidden until the screen actually has data to show. */
    fun setHasContent(value: Boolean) {
        if (destroyed || hasContent == value) return
        hasContent = value
        if (value) load(current)
        render()
    }

    fun destroy() {
        destroyed = true
        ConsentManager.removeListener(consentListener)
        container.removeAllViews()
        views.values.forEach { it.destroy() }
        ads.values.forEach { it.destroy() }
        views.clear()
        ads.clear()
        shown = null
    }

    private fun render() {
        if (!hasContent) {
            shown?.let(container::removeView)
            shown = null
            container.visibility = View.GONE
            return
        }
        // Reuse another loaded ad while this one is missing, so the layout stays steady.
        val key = if (current in ads) current else ads.keys.minOrNull()
        val next: View? = when {
            key != null -> views.getOrPut(key) { NativeAdManager.createView(container, ads.getValue(key), size) }
            loading.isNotEmpty() -> placeholder
            else -> null
        }
        if (next === shown && (next != null || container.visibility == View.GONE)) return
        shown?.let(container::removeView)
        shown = next
        container.visibility = if (next != null) View.VISIBLE else View.GONE
        if (next != null) {
            container.addView(next)
            if (next !== placeholder) Animations.fadeIn(next, offsetDp = 6f)
        }
    }
}
