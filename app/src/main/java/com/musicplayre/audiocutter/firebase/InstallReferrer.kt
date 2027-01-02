package com.musicplayre.audiocutter.firebase

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.RemoteException
import com.android.installreferrer.api.InstallReferrerClient
import com.android.installreferrer.api.InstallReferrerStateListener
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/** Organic installs are [UserType.NORMAL]. Paid and marketing installs are [UserType.PAID]. */
enum class UserType(val key: String) {
    NORMAL("normal_user"),
    PAID("paid_user")
}

/** Reads the Play Install Referrer once and stores the user type. */
object InstallReferrer {

    private const val PREFS = "install_referrer"
    private const val KEY_TYPE = "user_type"
    private const val KEY_RAW = "referrer"
    private const val TIMEOUT_MS = 5_000L
    private val MARKETING_KEYS = setOf(
        "utm_campaign",
        "utm_content",
        "utm_term",
        "gclid",
        "gbraid",
        "wbraid",
        "fbclid",
        "ttclid",
        "msclkid"
    )

    private val handler = Handler(Looper.getMainLooper())
    private val waiting = mutableListOf<() -> Unit>()
    private var started = false
    private var ready = false

    var userType: UserType = UserType.NORMAL
        private set

    var referrer: String = ""
        private set

    fun resolve(context: Context, onReady: () -> Unit = {}) {
        if (ready) {
            onReady()
            return
        }
        waiting += onReady
        if (started) return
        started = true
        userType = UserType.NORMAL

        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_TYPE, null)
        if (saved != null) {
            referrer = prefs.getString(KEY_RAW, "").orEmpty()
            userType = typeOf(saved)
            markReady(app)
            return
        }

        val client = InstallReferrerClient.newBuilder(app).build()
        val timeout = Runnable {
            if (ready) return@Runnable
            markReady(app)
            runCatching { client.endConnection() }
        }
        handler.postDelayed(timeout, TIMEOUT_MS)
        try {
            client.startConnection(object : InstallReferrerStateListener {
                override fun onInstallReferrerSetupFinished(responseCode: Int) {
                    if (ready) return
                    handler.removeCallbacks(timeout)
                    val raw = if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                        try {
                            client.installReferrer.installReferrer.orEmpty()
                        } catch (_: RemoteException) {
                            ""
                        }
                    } else {
                        ""
                    }
                    referrer = raw
                    userType = classify(raw)
                    if (responseCode == InstallReferrerClient.InstallReferrerResponse.OK) {
                        save(prefs, userType, raw)
                    }
                    markReady(app)
                    runCatching { client.endConnection() }
                }

                override fun onInstallReferrerServiceDisconnected() {}
            })
        } catch (_: RuntimeException) {
            handler.removeCallbacks(timeout)
            markReady(app)
        }
    }

    fun whenReady(onReady: () -> Unit) {
        if (ready) onReady() else waiting += onReady
    }

    private fun markReady(context: Context) {
        if (ready) return
        ready = true
        FirebaseAnalytics.getInstance(context).setUserProperty("user_type", userType.key)
        FirebaseAnalytics.getInstance(context).logEvent(
            "install_referrer",
            Bundle().apply {
                putString("user_type", userType.key)
                putString("referrer", referrer.take(100))
            }
        )
        FirebaseCrashlytics.getInstance().setCustomKey("user_type", userType.key)
        val listeners = waiting.toList()
        waiting.clear()
        listeners.forEach { it() }
    }

    private fun save(prefs: android.content.SharedPreferences, type: UserType, raw: String) {
        prefs.edit().putString(KEY_TYPE, type.key).putString(KEY_RAW, raw).apply()
    }

    private fun typeOf(key: String): UserType =
        if (key == UserType.PAID.key) UserType.PAID else UserType.NORMAL

    /** Organic Play installs stay normal. Campaign, click IDs, and other marketing referrers are paid. */
    internal fun classify(raw: String): UserType {
        val decoded = decodeReferrer(raw)
        if (decoded.isEmpty()) return UserType.NORMAL
        val params = parseParams(decoded)
        if (MARKETING_KEYS.any { present(params[it]) }) return UserType.PAID
        val source = params["utm_source"].orEmpty()
        val medium = params["utm_medium"].orEmpty()
        val organic = medium == "organic" ||
            source == "google-play" && (medium.isEmpty() || medium == "organic") ||
            source == "(not set)" && (medium.isEmpty() || medium == "(not set)" || medium == "organic") ||
            source.isEmpty() && medium.isEmpty()
        return if (organic) UserType.NORMAL else UserType.PAID
    }

    private fun decodeReferrer(raw: String): String {
        var value = raw.trim()
        repeat(2) {
            val next = Uri.decode(value).trim()
            if (next == value) return@repeat
            value = next
        }
        val query = value.substringAfter('?', value)
        return query.lowercase()
    }

    private fun parseParams(decoded: String): Map<String, String> =
        decoded.split("&").mapNotNull { part ->
            val bits = part.split("=", limit = 2)
            if (bits.size == 2) bits[0].trim() to bits[1].trim() else null
        }.toMap()

    private fun present(value: String?): Boolean {
        val text = value.orEmpty().trim()
        return text.isNotEmpty() && text != "(not set)" && text != "not set" && text != "null"
    }
}
