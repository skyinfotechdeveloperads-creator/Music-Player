package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ads.AdsManager
import com.musicplayre.audiocutter.ads.AppOpenAdManager
import com.musicplayre.audiocutter.ads.ConsentManager
import com.musicplayre.audiocutter.ads.InterstitialAdManager
import com.musicplayre.audiocutter.firebase.AppRemoteConfig
import com.musicplayre.audiocutter.network.NetworkMonitor
import com.musicplayre.audiocutter.utils.AppLocale
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.Onboarding

class SplashActivity : AppCompatActivity() {

    private enum class State { IDLE, CONSENT, LOADING, READY, SHOWING, DONE, LEFT }

    private lateinit var appOpenAd: AppOpenAdManager
    private val handler = Handler(Looper.getMainLooper())
    private var state = State.IDLE
    private var resumed = false
    private var consentAttempts = 0
    private val retryConsent = Runnable { proceed() }
    private val networkListener: (Boolean) -> Unit = { proceed() }

    override fun attachBaseContext(newBase: Context) {
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        super.attachBaseContext(AppTheme.darkContext(AppLocale.wrap(newBase)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppTheme.applyAccent(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContentView(R.layout.activity_splash)

        val content = findViewById<View>(R.id.splash_content)
        content.alpha = 0f
        content.scaleX = 0.9f
        content.scaleY = 0.9f
        content.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(700)
            .start()

        appOpenAd = AppOpenAdManager(this)
        NetworkMonitor.addListener(networkListener)
        NetworkMonitor.refresh()
        proceed()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        proceed()
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(retryConsent)
        NetworkMonitor.removeListener(networkListener)
        appOpenAd.cancel()
        state = State.LEFT
        super.onDestroy()
    }

    /** Moves the splash flow forward whenever the connection and screen allow it. */
    private fun proceed() {
        if (isFinishing || state == State.LEFT) return
        if (state == State.CONSENT || state == State.LOADING || state == State.SHOWING) return
        if (!consentSettled()) {
            if (shouldGather()) gatherConsent()
            return
        }
        if (!NetworkMonitor.isOnline) return
        when (state) {
            State.IDLE -> if (ConsentManager.canRequestAds) loadAd() else {
                state = State.DONE
                if (resumed) openNext()
            }
            State.READY -> if (resumed) showAd()
            State.DONE -> if (resumed) openNext()
            else -> Unit
        }
    }

    /** Google answered, or two online attempts already failed and the previous choice can be used. */
    private fun consentSettled(): Boolean {
        if (!ConsentManager.gathered) return false
        if (ConsentManager.updateSucceeded) return true
        return NetworkMonitor.isOnline && consentAttempts >= MAX_CONSENT_ATTEMPTS
    }

    private fun shouldGather(): Boolean {
        if (!ConsentManager.gathered) return true
        return !ConsentManager.updateSucceeded &&
            NetworkMonitor.isOnline &&
            consentAttempts < MAX_CONSENT_ATTEMPTS
    }

    private fun gatherConsent() {
        if (state == State.CONSENT) return
        state = State.CONSENT
        if (NetworkMonitor.refresh()) consentAttempts++
        ConsentManager.gather(this) {
            if (state != State.CONSENT || isFinishing) return@gather
            if (!ConsentManager.updateSucceeded) {
                // Offline: wait for the no-internet dialog. Online: retry, then continue.
                state = State.IDLE
                if (NetworkMonitor.isOnline && consentAttempts < MAX_CONSENT_ATTEMPTS) {
                    handler.postDelayed(retryConsent, RETRY_DELAY_MS)
                } else {
                    proceed()
                }
                return@gather
            }
            if (ConsentManager.canRequestAds) {
                AdsManager.initialize(this) { InterstitialAdManager.preload(this) }
                loadAd()
            } else {
                state = State.DONE
                proceed()
            }
        }
    }

    private fun loadAd() {
        state = State.LOADING
        appOpenAd.load { loaded ->
            state = when {
                loaded -> State.READY
                // The connection dropped while loading, so try again once it is back.
                !NetworkMonitor.refresh() -> State.IDLE
                else -> State.DONE
            }
            proceed()
        }
    }

    private fun showAd() {
        state = State.SHOWING
        appOpenAd.show(this) {
            if (state != State.SHOWING) return@show
            state = State.DONE
            proceed()
        }
    }

    private fun openNext() {
        state = State.LEFT
        AppRemoteConfig.whenReady {
            if (isFinishing) return@whenReady
            startActivity(Intent(this, Onboarding.nextAfterSplash(this)))
            finish()
        }
    }

    private companion object {
        const val MAX_CONSENT_ATTEMPTS = 2
        const val RETRY_DELAY_MS = 700L
    }
}
