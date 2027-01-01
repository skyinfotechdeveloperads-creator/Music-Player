package com.musicplayre.audiocutter.ads

import android.content.Context
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.firebase.AppRemoteConfig

/** Ad settings. The AdMob app ID stays in ads.xml; unit IDs come from the normal_user or paid_user JSON. */
object AdsConfig {

    val ENABLED: Boolean
        get() = AppRemoteConfig.adsEnabled

    /** Longest time the splash screen waits for an app open ad. */
    val APP_OPEN_TIMEOUT_MS: Long
        get() = AppRemoteConfig.appOpenTimeoutMs

    /** App open ads expire after this many milliseconds. */
    val APP_OPEN_EXPIRY_MS: Long
        get() = AppRemoteConfig.appOpenExpiryMs

    /** Minimum gap between two interstitial ads. */
    val INTERSTITIAL_GAP_MS: Long
        get() = AppRemoteConfig.interstitialGapMs

    /** Size of the native ad shown at the bottom of the intro screens. */
    val INTRO_NATIVE_SIZE: NativeAdSize
        get() = AppRemoteConfig.introNativeSize

    fun appOpenId(context: Context): String =
        AppRemoteConfig.appOpenId(context.getString(R.string.admob_app_open_id))

    fun nativeId(context: Context): String =
        AppRemoteConfig.nativeId(context.getString(R.string.admob_native_id))

    fun bannerId(context: Context): String =
        AppRemoteConfig.bannerId(context.getString(R.string.admob_banner_id))

    fun interstitialId(context: Context): String =
        AppRemoteConfig.interstitialId(context.getString(R.string.admob_interstitial_id))
}
