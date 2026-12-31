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
import com.musicplayre.audiocutter.utils.AppTheme

/** Shared setup for the main app screens. */
abstract class BaseActivity : AppCompatActivity() {

    private var light = false

    /** Scales the layout so the 360dp design width fills the screen and applies the theme mode. */
    override fun attachBaseContext(newBase: Context) {
        light = _root_ide_package_.com.musicplayre.audiocutter.utils.AppTheme.isLight(newBase)
        delegate.localNightMode = if (light) AppCompatDelegate.MODE_NIGHT_NO else AppCompatDelegate.MODE_NIGHT_YES
        val metrics = newBase.resources.displayMetrics
        val widthPx = minOf(metrics.widthPixels, metrics.heightPixels)
        val config = Configuration(newBase.resources.configuration).apply {
            densityDpi = (widthPx * 160f / DESIGN_WIDTH_DP).toInt()
            _root_ide_package_.com.musicplayre.audiocutter.utils.AppTheme.applyMode(this, light)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        _root_ide_package_.com.musicplayre.audiocutter.utils.AppTheme.applyAccent(this)
        super.onCreate(savedInstanceState)
        _root_ide_package_.com.musicplayre.audiocutter.utils.AppTheme.applyAccent(this)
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
