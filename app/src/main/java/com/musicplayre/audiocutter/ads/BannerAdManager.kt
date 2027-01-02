package com.musicplayre.audiocutter.ads

import android.app.Activity
import android.util.Log
import android.view.ViewGroup
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Adaptive banner helper.
 * Use it only with space away from play controls, the mini player and the tab bar.
 */
object BannerAdManager {

    private const val TAG = "BannerAd"

    fun load(activity: Activity, container: ViewGroup): AdView? {
        if (!AdsConfig.ENABLED) return null
        val widthDp = (container.width.takeIf { it > 0 } ?: activity.resources.displayMetrics.widthPixels) /
            activity.resources.displayMetrics.density
        val adView = AdView(activity).apply {
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp.toInt()))
            adUnitId = AdsConfig.bannerId(activity)
            onPaidEventListener = AdImpressions.listener(activity, "banner", adUnitId) { responseInfo }
            adListener = object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Banner failed to load: ${error.message}")
                    container.removeView(this@apply)
                }
            }
        }
        container.removeAllViews()
        container.addView(adView)
        AdsManager.initialize(activity) { available ->
            if (available) adView.loadAd(AdRequest.Builder().build())
        }
        return adView
    }

    fun destroy(adView: AdView?) {
        adView?.destroy()
    }
}
