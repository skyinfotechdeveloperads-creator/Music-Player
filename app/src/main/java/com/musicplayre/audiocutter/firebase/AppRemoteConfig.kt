package com.musicplayre.audiocutter.firebase

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Handler
import android.os.Looper
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfigSettings
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ads.NativeAdSize
import org.json.JSONObject

/** Reads ad IDs and flags from one Remote Config JSON value. */
object AppRemoteConfig {

    const val ADS_CONFIG = "ads_config"

    private const val FETCH_TIMEOUT_MS = 8_000L

    private val remoteConfig by lazy { FirebaseRemoteConfig.getInstance() }
    private val handler = Handler(Looper.getMainLooper())
    private val readyListeners = mutableListOf<() -> Unit>()
    private var fetching = false
    private var fetched = false
    private var ads = AdsJson()

    fun initialize(context: Context) {
        val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val defaultJson = context.resources.openRawResource(R.raw.ads_config)
            .bufferedReader()
            .use { it.readText() }
        ads = parse(defaultJson, ads)
        remoteConfig.setConfigSettingsAsync(
            remoteConfigSettings {
                minimumFetchIntervalInSeconds = if (debug) 0 else 3_600
            }
        )
        remoteConfig.setDefaultsAsync(mapOf(ADS_CONFIG to defaultJson)).addOnCompleteListener {
            applyRemote()
            fetch()
        }
    }

    /** Runs [onReady] after Remote Config is fetched, or after a short timeout. */
    fun whenReady(onReady: () -> Unit) {
        if (fetched) {
            onReady()
            return
        }
        readyListeners += onReady
        fetch()
        handler.postDelayed({
            applyRemote()
            markReady()
        }, FETCH_TIMEOUT_MS)
    }

    val adsEnabled: Boolean
        get() = ads.adsEnabled

    val appOpenTimeoutMs: Long
        get() = ads.appOpenTimeoutMs

    val appOpenExpiryMs: Long
        get() = ads.appOpenExpiryMs

    val interstitialGapMs: Long
        get() = ads.interstitialGapMs

    val introNativeSize: NativeAdSize
        get() = when (ads.introNativeSize.lowercase()) {
            "small" -> NativeAdSize.SMALL
            "big" -> NativeAdSize.BIG
            else -> NativeAdSize.MEDIUM
        }

    fun appOpenId(fallback: String): String = adId(ads.appOpenId, fallback)

    fun nativeId(fallback: String): String = adId(ads.nativeId, fallback)

    fun bannerId(fallback: String): String = adId(ads.bannerId, fallback)

    fun interstitialId(fallback: String): String = adId(ads.interstitialId, fallback)

    private fun fetch() {
        if (fetched || fetching) return
        fetching = true
        remoteConfig.fetchAndActivate().addOnCompleteListener {
            applyRemote()
            markReady()
        }
    }

    private fun markReady() {
        if (fetched) return
        fetched = true
        fetching = false
        handler.removeCallbacksAndMessages(null)
        val listeners = readyListeners.toList()
        readyListeners.clear()
        listeners.forEach { it() }
    }

    private fun applyRemote() {
        val json = runCatching { remoteConfig.getString(ADS_CONFIG) }.getOrDefault("")
        if (json.isNotBlank()) ads = parse(json, ads)
    }

    private fun parse(json: String, fallback: AdsJson): AdsJson = runCatching {
        val obj = JSONObject(json)
        AdsJson(
            adsEnabled = obj.optBoolean("ads_enabled", fallback.adsEnabled),
            appOpenTimeoutMs = obj.optLong("app_open_timeout_ms", fallback.appOpenTimeoutMs)
                .takeIf { it > 0 } ?: fallback.appOpenTimeoutMs,
            appOpenExpiryMs = obj.optLong("app_open_expiry_ms", fallback.appOpenExpiryMs)
                .takeIf { it > 0 } ?: fallback.appOpenExpiryMs,
            interstitialGapMs = obj.optLong("interstitial_gap_ms", fallback.interstitialGapMs)
                .takeIf { it > 0 } ?: fallback.interstitialGapMs,
            introNativeSize = obj.optString("intro_native_size", fallback.introNativeSize)
                .ifBlank { fallback.introNativeSize },
            appOpenId = obj.optString("admob_app_open_id", fallback.appOpenId),
            nativeId = obj.optString("admob_native_id", fallback.nativeId),
            bannerId = obj.optString("admob_banner_id", fallback.bannerId),
            interstitialId = obj.optString("admob_interstitial_id", fallback.interstitialId)
        )
    }.getOrDefault(fallback)

    private fun adId(value: String, fallback: String): String {
        val id = value.trim()
        return if (id.startsWith("ca-app-pub-")) id else fallback
    }

    private data class AdsJson(
        val adsEnabled: Boolean = true,
        val appOpenTimeoutMs: Long = 10_000L,
        val appOpenExpiryMs: Long = 4 * 60 * 60 * 1000L,
        val interstitialGapMs: Long = 3 * 60 * 1000L,
        val introNativeSize: String = "medium",
        val appOpenId: String = "",
        val nativeId: String = "",
        val bannerId: String = "",
        val interstitialId: String = ""
    )
}
