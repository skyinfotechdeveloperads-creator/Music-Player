package com.musicplayre.audiocutter

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.musicplayre.audiocutter.activities.SplashActivity
import com.musicplayre.audiocutter.ads.AdsManager
import com.musicplayre.audiocutter.ads.ConsentManager
import com.musicplayre.audiocutter.ads.InterstitialAdManager
import com.musicplayre.audiocutter.firebase.FirebaseServices
import com.musicplayre.audiocutter.network.NetworkMonitor
import com.musicplayre.audiocutter.ui.dialogs.NoInternetDialog
import com.musicplayre.audiocutter.utils.AppLocale

class MusicPlayerApp : Application(), Application.ActivityLifecycleCallbacks {

    private val dialogs = mutableMapOf<Activity, NoInternetDialog>()
    private var current: Activity? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate() {
        super.onCreate()
        FirebaseServices.initialize(this)
        ConsentManager.init(this)
        NetworkMonitor.start(this)
        NetworkMonitor.addListener { online ->
            current?.let(::sync)
            if (online) retryConsentAndAds()
        }
        registerActivityLifecycleCallbacks(this)
    }

    /** If splash could not finish consent while offline, try again when the internet returns. */
    private fun retryConsentAndAds() {
        val activity = current ?: return
        if (activity is SplashActivity) return
        ConsentManager.gather(activity) {
            if (ConsentManager.canRequestAds) {
                AdsManager.initialize(this) { InterstitialAdManager.preload(this) }
            }
        }
    }

    private fun sync(activity: Activity) {
        if (NetworkMonitor.isOnline) {
            dialogs.remove(activity)?.dismiss()
        } else {
            dialogs.getOrPut(activity) { NoInternetDialog(activity) }.show()
        }
    }

    override fun onActivityResumed(activity: Activity) {
        // Leave out screens opened by the ads SDK.
        if (!activity.javaClass.name.startsWith("$APP_PACKAGE.")) return
        current = activity
        NetworkMonitor.refresh()
        sync(activity)
        // Splash gathers consent itself. Other screens retry if this launch has not finished yet.
        if (activity !is SplashActivity) retryConsentAndAds()
    }

    override fun onActivityPaused(activity: Activity) {
        if (current === activity) current = null
    }

    override fun onActivityDestroyed(activity: Activity) {
        dialogs.remove(activity)?.dismiss()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}
    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    private companion object {
        const val APP_PACKAGE = "com.musicplayre.audiocutter"
    }
}
