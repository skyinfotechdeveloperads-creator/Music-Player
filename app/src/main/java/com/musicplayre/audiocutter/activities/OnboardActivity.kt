package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.musicplayre.audiocutter.ads.AdsConfig
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.utils.AppLocale
import com.musicplayre.audiocutter.utils.AppTheme

/** Shared dark first-run setup, locale, and a native ad at the bottom. */
abstract class OnboardActivity : AppCompatActivity() {

    protected var nativeAds: NativeAdSlot? = null
    protected open val forceDark = true

    private var light = false

    override fun attachBaseContext(newBase: Context) {
        val localized = AppLocale.wrap(newBase)
        if (forceDark) {
            delegate.localNightMode = AppCompatDelegate.MODE_NIGHT_YES
            super.attachBaseContext(AppTheme.darkContext(localized))
        } else {
            light = AppTheme.isLight(localized)
            delegate.localNightMode =
                if (light) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
            val config = Configuration(localized.resources.configuration)
            AppTheme.applyMode(config, light)
            super.attachBaseContext(localized.createConfigurationContext(config))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyAccent(this)
        super.onCreate(savedInstanceState)
        AppTheme.applyAccent(this)
        val darkBars = forceDark || !light
        val bars = if (darkBars) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }

    protected fun bindInsets(rootId: Int) {
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(rootId)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    protected fun loadAd(container: FrameLayout, size: NativeAdSize = AdsConfig.INTRO_NATIVE_SIZE) {
        nativeAds = NativeAdSlot(container, size).also {
            it.load(0)
            it.show(0)
        }
    }

    override fun onDestroy() {
        nativeAds?.destroy()
        super.onDestroy()
    }
}
