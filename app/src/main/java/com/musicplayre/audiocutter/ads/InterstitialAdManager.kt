package com.musicplayre.audiocutter.ads

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

/** Preloads interstitial ads and shows them only at finished-task moments. */
object InterstitialAdManager {

    private const val TAG = "InterstitialAd"

    private var ad: InterstitialAd? = null
    private var loading = false
    private var lastShownAt = 0L

    fun preload(context: Context) {
        if (!AdsConfig.ENABLED || ad != null || loading) return
        loading = true
        val app = context.applicationContext
        AdsManager.initialize(app) { available ->
            if (!available) {
                loading = false
                return@initialize
            }
            InterstitialAd.load(
                app,
                AdsConfig.interstitialId(app),
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(loaded: InterstitialAd) {
                        loading = false
                        loaded.onPaidEventListener =
                            AdImpressions.listener(app, "interstitial", loaded.adUnitId) { loaded.responseInfo }
                        ad = loaded
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        loading = false
                        Log.w(TAG, "Interstitial failed to load: ${error.message}")
                    }
                }
            )
        }
    }

    /**
     * Shows a ready interstitial, then runs [onDone].
     * If the ad is missing or the time gap has not passed, [onDone] runs at once.
     */
    fun show(activity: Activity, onDone: () -> Unit) {
        val loaded = ad
        val now = SystemClock.elapsedRealtime()
        if (!AdsConfig.ENABLED || loaded == null || now - lastShownAt < AdsConfig.INTERSTITIAL_GAP_MS ||
            activity.isFinishing || activity.isDestroyed
        ) {
            preload(activity)
            onDone()
            return
        }
        ad = null
        loaded.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                lastShownAt = SystemClock.elapsedRealtime()
                preload(activity)
                onDone()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "Interstitial failed to show: ${error.message}")
                preload(activity)
                onDone()
            }
        }
        loaded.show(activity)
    }
}
