package com.musicplayre.audiocutter.ads

import android.app.Activity
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform

/**
 * Gathers GDPR and other regional privacy choices with Google UMP.
 * Ads must wait until [canRequestAds] is known for this launch.
 */
object ConsentManager {

    private const val TAG = "Consent"
    private const val TIMEOUT_MS = 15_000L
    /** OnePlus test phone. Used only in debug builds so the GDPR form can be checked. */
    private const val DEBUG_TEST_DEVICE = "1401745AFF996F35519D58ACC12E71CA"

    private val handler = Handler(Looper.getMainLooper())
    private val waiting = mutableListOf<() -> Unit>()
    private val listeners = mutableListOf<() -> Unit>()
    private lateinit var info: ConsentInformation
    private var gathering = false
    private var timeout: Runnable? = null

    /** True after this launch finished a consent attempt, including offline failure. */
    var gathered = false
        private set

    /** True when the last consent info update reached Google. */
    var updateSucceeded = false
        private set

    val canRequestAds: Boolean
        get() = ready() && info.canRequestAds()

    fun init(context: Context) {
        if (!ready()) info = UserMessagingPlatform.getConsentInformation(context.applicationContext)
    }

    /** Runs [onReady] after this launch has a consent result. */
    fun whenGathered(onReady: () -> Unit) {
        if (gathered) onReady() else waiting += onReady
    }

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    /**
     * Requests consent for this launch and shows the form only when the user's
     * country or region requires it. Safe to call again after an offline failure.
     */
    fun gather(activity: Activity, onComplete: () -> Unit = {}) {
        init(activity)
        if (activity.isFinishing || activity.isDestroyed) return onComplete()
        if (gathered && updateSucceeded) return onComplete()
        waiting += onComplete
        if (gathering) return
        gathering = true
        gathered = false
        armTimeout()
        info.requestConsentInfoUpdate(
            activity,
            requestParams(activity),
            {
                if (!gathering) return@requestConsentInfoUpdate
                // The user may keep the form open, so stop the load timeout here.
                timeout?.let(handler::removeCallbacks)
                timeout = null
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
                    finish(success = true, error = error)
                }
            },
            { error ->
                // Previous-session consent is restored even when the update fails.
                finish(success = false, error = error)
            }
        )
    }

    private fun requestParams(activity: Activity): ConsentRequestParameters {
        val builder = ConsentRequestParameters.Builder()
        if (activity.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            // Debug only: treat this test phone as an EEA device so the GDPR form can be checked.
            builder.setConsentDebugSettings(
                ConsentDebugSettings.Builder(activity)
                    .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
                    .addTestDeviceHashedId(DEBUG_TEST_DEVICE)
                    .build()
            )
        }
        return builder.build()
    }

    private fun finish(success: Boolean, error: FormError?) {
        if (!gathering) return
        gathering = false
        gathered = true
        updateSucceeded = success
        timeout?.let(handler::removeCallbacks)
        timeout = null
        if (error != null) Log.w(TAG, "Consent finished with: ${error.message}")
        val callbacks = waiting.toList()
        waiting.clear()
        callbacks.forEach { it() }
        listeners.toList().forEach { it() }
    }

    private fun armTimeout() {
        timeout?.let(handler::removeCallbacks)
        val task = Runnable {
            Log.w(TAG, "Consent timed out")
            finish(success = false, error = null)
        }
        timeout = task
        handler.postDelayed(task, TIMEOUT_MS)
    }

    private fun ready() = ::info.isInitialized
}
