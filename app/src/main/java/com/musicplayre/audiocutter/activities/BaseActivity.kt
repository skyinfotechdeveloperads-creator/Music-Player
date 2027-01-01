package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.annotation.LayoutRes
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.AppLocale
import com.musicplayre.audiocutter.utils.AppTheme

/** Shared setup for the main app screens. */
abstract class BaseActivity : AppCompatActivity() {

    private var light = false

    /** Scales the layout so the 360dp design width fills the screen and applies the theme mode. */
    override fun attachBaseContext(newBase: Context) {
        val localized = AppLocale.wrap(newBase)
        light = AppTheme.isLight(localized)
        delegate.localNightMode = if (light) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        val metrics = localized.resources.displayMetrics
        val widthPx = minOf(metrics.widthPixels, metrics.heightPixels)
        val config = Configuration(localized.resources.configuration).apply {
            densityDpi = (widthPx * 160f / DESIGN_WIDTH_DP).toInt()
            AppTheme.applyMode(this, light)
        }
        super.attachBaseContext(localized.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.applyAccent(this)
        super.onCreate(savedInstanceState)
        AppTheme.applyAccent(this)
        val bars = if (light) SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        else SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }

    override fun setContentView(@LayoutRes layoutResID: Int) {
        super.setContentView(layoutResID)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
    }

    private companion object {
        const val DESIGN_WIDTH_DP = 360f
    }
}
