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

/** Loads the JSON config that matches the install type: normal_user or paid_user. */
object AppRemoteConfig {

    const val NORMAL_USER = "normal_user"
    const val PAID_USER = "paid_user"

    private const val FETCH_TIMEOUT_MS = 8_000L

    private val remoteConfig by lazy { FirebaseRemoteConfig.getInstance() }
    private val handler = Handler(Looper.getMainLooper())
    private val readyListeners = mutableListOf<() -> Unit>()
    private var fetching = false
    private var fetched = false
    private var referrerReady = false
    private var configReady = false
    private var ads = AdsJson()
    private var normalJson = ""
    private var paidJson = ""

    fun initialize(context: Context) {
        val debug = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        normalJson = readRaw(context, R.raw.normal_user)
        paidJson = readRaw(context, R.raw.paid_user)
        ads = parse(normalJson, ads)
        InstallReferrer.resolve(context) {
            referrerReady = true
            applyRemote()
            tryMarkReady()
        }
        remoteConfig.setConfigSettingsAsync(
            remoteConfigSettings {
                minimumFetchIntervalInSeconds = if (debug) 0 else 3_600
            }
        )
        remoteConfig.setDefaultsAsync(
            mapOf(
                NORMAL_USER to normalJson,
                PAID_USER to paidJson
            )
        ).addOnCompleteListener {
            applyRemote()
            fetch()
        }
    }

    /** Runs [onReady] after the user type and Remote Config are ready, or after a short timeout. */
    fun whenReady(onReady: () -> Unit) {
        if (fetched) {
            onReady()
            return
        }
        readyListeners += onReady
        fetch()
        handler.postDelayed({
            referrerReady = true
            configReady = true
            applyRemote()
            markReady()
        }, FETCH_TIMEOUT_MS)
    }

    val userType: UserType
        get() = InstallReferrer.userType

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

    val isLanguageShow: Boolean
        get() = ads.isLanguageShow

    val isThemeShow: Boolean
        get() = ads.isThemeShow

    val isPermissionShow: Boolean
        get() = ads.isPermissionShow

    val intro1Show: Boolean
        get() = ads.intro1Show

    val intro2Show: Boolean
        get() = ads.intro2Show

    val intro3Show: Boolean
        get() = ads.intro3Show

    val anyIntroShow: Boolean
        get() = intro1Show || intro2Show || intro3Show

    val privacyPolicy: String
        get() = ads.privacyPolicy

    private fun fetch() {
        if (fetched || fetching) return
        fetching = true
        remoteConfig.fetchAndActivate().addOnCompleteListener {
            configReady = true
            applyRemote()
            tryMarkReady()
        }
    }

    private fun tryMarkReady() {
        if (referrerReady && configReady) markReady()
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
        val key = InstallReferrer.userType.key
        val fallbackJson = if (key == PAID_USER) paidJson else normalJson
        val json = runCatching { remoteConfig.getString(key) }.getOrDefault("").ifBlank { fallbackJson }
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
            interstitialId = obj.optString("admob_interstitial_id", fallback.interstitialId),
            isLanguageShow = obj.optBoolean("isLanguageShow", fallback.isLanguageShow),
            isThemeShow = obj.optBoolean("isThemeShow", fallback.isThemeShow),
            isPermissionShow = obj.optBoolean("isPermissionShow", fallback.isPermissionShow),
            intro1Show = obj.optBoolean("Intro1Show", fallback.intro1Show),
            intro2Show = obj.optBoolean("Intro2Show", fallback.intro2Show),
            intro3Show = obj.optBoolean("Intro3Show", fallback.intro3Show),
            privacyPolicy = obj.optString("privacy_policy", fallback.privacyPolicy).trim()
        )
    }.getOrDefault(fallback)

    private fun adId(value: String, fallback: String): String {
        val id = value.trim()
        return if (id.startsWith("ca-app-pub-")) id else fallback
    }

    private fun readRaw(context: Context, id: Int): String =
        context.resources.openRawResource(id).bufferedReader().use { it.readText() }

    private data class AdsJson(
        val adsEnabled: Boolean = true,
        val appOpenTimeoutMs: Long = 10_000L,
        val appOpenExpiryMs: Long = 4 * 60 * 60 * 1000L,
        val interstitialGapMs: Long = 3 * 60 * 1000L,
        val introNativeSize: String = "medium",
        val appOpenId: String = "",
        val nativeId: String = "",
        val bannerId: String = "",
        val interstitialId: String = "",
        val isLanguageShow: Boolean = true,
        val isThemeShow: Boolean = true,
        val isPermissionShow: Boolean = true,
        val intro1Show: Boolean = true,
        val intro2Show: Boolean = true,
        val intro3Show: Boolean = true,
        val privacyPolicy: String = ""
    )
}
