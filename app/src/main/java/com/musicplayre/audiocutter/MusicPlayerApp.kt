package com.musicplayre.audiocutter

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.musicplayre.audiocutter.ads.AdsManager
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
        NetworkMonitor.start(this)
        NetworkMonitor.addListener { current?.let(::sync) }
        registerActivityLifecycleCallbacks(this)
        AdsManager.initialize(this) { InterstitialAdManager.preload(this) }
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
