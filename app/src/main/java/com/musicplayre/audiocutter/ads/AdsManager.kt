package com.musicplayre.audiocutter.ads

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.gms.ads.MobileAds
import com.musicplayre.audiocutter.firebase.AppRemoteConfig

/** Sets up the ads SDK once and runs work when it is ready. */
object AdsManager {

    private val handler = Handler(Looper.getMainLooper())
    private val waiting = mutableListOf<(Boolean) -> Unit>()
    private var started = false
    private var ready: Boolean? = null

    /** Calls [onReady] on the main thread with whether the SDK is available. */
    fun initialize(context: Context, onReady: (Boolean) -> Unit = {}) {
        ConsentManager.whenGathered {
            if (!ConsentManager.canRequestAds || !AdsConfig.ENABLED) {
                onReady(false)
                return@whenGathered
            }
            ready?.let { return@whenGathered onReady(it) }
            waiting += onReady
            if (started) return@whenGathered
            started = true
            val app = context.applicationContext
            AppRemoteConfig.whenReady {
                if (!AdsConfig.ENABLED || !ConsentManager.canRequestAds) {
                    started = false
                    ready = null
                    val callbacks = waiting.toList()
                    waiting.clear()
                    callbacks.forEach { it(false) }
                    return@whenReady
                }
                Thread {
                    val ok = try {
                        MobileAds.initialize(app) {}
                        true
                    } catch (e: RuntimeException) {
                        false
                    }
                    handler.post {
                        ready = ok
                        val callbacks = waiting.toList()
                        waiting.clear()
                        callbacks.forEach { it(ok) }
                    }
                }.start()
            }
        }
    }
}
