package com.musicplayre.audiocutter.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.appopen.AppOpenAd

/** Loads and shows an app open ad. */
class AppOpenAdManager(context: Context) {

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var ad: AppOpenAd? = null
    private var loadedAt = 0L
    private var request = 0

    val isReady: Boolean
        get() = ad != null && SystemClock.elapsedRealtime() - loadedAt < AdsConfig.APP_OPEN_EXPIRY_MS

    /** Requests an ad. [onResult] receives true when it is ready, or false on failure or timeout. */
    fun load(onResult: (Boolean) -> Unit) {
        cancel()
        if (isReady) return onResult(true)
        val id = request
        fun finish(loaded: AppOpenAd?) {
            if (id != request) return
            cancel()
            ad = loaded
            loadedAt = SystemClock.elapsedRealtime()
            onResult(loaded != null)
        }
        handler.postDelayed({ finish(null) }, AdsConfig.APP_OPEN_TIMEOUT_MS)
        AdsManager.initialize(app) { available ->
            if (id != request) return@initialize
            if (!available) return@initialize finish(null)
            AppOpenAd.load(app, AdsConfig.appOpenId(app), AdRequest.Builder().build(),
                object : AppOpenAd.AppOpenAdLoadCallback() {
                    override fun onAdLoaded(loaded: AppOpenAd) {
                        loaded.onPaidEventListener =
                            AdImpressions.listener(app, "app_open", loaded.adUnitId) { loaded.responseInfo }
                        finish(loaded)
                    }
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w(TAG, "App open ad failed to load: ${error.message}")
                        finish(null)
                    }
                })
        }
    }

    /** Shows the loaded ad. [onClosed] runs after it is dismissed or fails to show. */
    fun show(activity: Activity, onClosed: () -> Unit) {
        val loaded = ad
        if (loaded == null || !isReady) return onClosed()
        ad = null
        loaded.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = onClosed()
            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "App open ad failed to show: ${error.message}")
                onClosed()
            }
        }
        loaded.show(activity)
    }

    /** Ignores the result of any request in progress. */
    fun cancel() {
        request++
        handler.removeCallbacksAndMessages(null)
    }

    private companion object {
        const val TAG = "AppOpenAd"
    }
}
