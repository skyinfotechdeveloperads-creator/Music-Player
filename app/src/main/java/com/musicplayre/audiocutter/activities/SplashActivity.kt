package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ads.AppOpenAdManager
import com.musicplayre.audiocutter.network.NetworkMonitor
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.MusicPlayer

class SplashActivity : AppCompatActivity() {

    private enum class State { IDLE, LOADING, READY, SHOWING, DONE, LEFT }

    private lateinit var appOpenAd: AppOpenAdManager
    private var state = State.IDLE
    private var resumed = false
    private val networkListener: (Boolean) -> Unit = { proceed() }

    override fun attachBaseContext(newBase: Context) {
        delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
        super.attachBaseContext(AppTheme.darkContext(newBase))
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
        NetworkMonitor.removeListener(networkListener)
        appOpenAd.cancel()
        state = State.LEFT
        super.onDestroy()
    }

    /** Moves the splash flow forward whenever the connection and screen allow it. */
    private fun proceed() {
        if (isFinishing || !NetworkMonitor.isOnline) return
        when (state) {
            State.IDLE -> loadAd()
            State.READY -> if (resumed) showAd()
            State.DONE -> if (resumed) openNext()
            else -> Unit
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
        val next = if (MusicPlayer.current != null) MainActivity::class.java else IntroActivity::class.java
        startActivity(Intent(this, next))
        finish()
    }
}
