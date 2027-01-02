package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.viewpager2.widget.ViewPager2
import com.musicplayre.audiocutter.adapters.IntroPagerAdapter
import com.musicplayre.audiocutter.ads.AdsConfig
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.models.IntroPage
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.AppLocale
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.Onboarding

class IntroActivity : AppCompatActivity() {
    private lateinit var pager: ViewPager2
    private lateinit var nextButton: TextView
    private lateinit var skipButton: TextView
    private lateinit var indicators: LinearLayout
    private lateinit var nativeAds: NativeAdSlot

    private val pages = Onboarding.introPages()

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
        setContentView(R.layout.activity_intro)
        if (pages.isEmpty()) {
            openHome()
            return
        }

        pager = findViewById(R.id.intro_pager)
        nextButton = findViewById(R.id.intro_next)
        skipButton = findViewById(R.id.intro_skip)
        indicators = findViewById(R.id.intro_indicators)

        pager.adapter = IntroPagerAdapter(pages)

        nativeAds = NativeAdSlot(findViewById(R.id.intro_ad), AdsConfig.INTRO_NATIVE_SIZE)
        pages.indices.forEach(nativeAds::load)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.intro_root)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, 0, systemBars.right, systemBars.bottom)
            insets
        }

        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                updateControls(position)
            }
        })
        updateControls(pager.currentItem)

        nextButton.setOnClickListener {
            val current = pager.currentItem
            if (current < pages.lastIndex) {
                pager.currentItem = current + 1
            } else {
                openHome()
            }
        }

        skipButton.setOnClickListener { openHome() }
        applyDesignScale()
    }

    /** Sizes the bottom controls in proportion to the 720 px wide design. */
    private fun applyDesignScale() {
        val width = resources.displayMetrics.widthPixels
        fun px(value: Float) = IntroPage.scale(value, width).toInt()

        nextButton.layoutParams = nextButton.layoutParams.apply {
            this.width = px(199f)
            height = px(72f)
        }
        nextButton.setTextSize(TypedValue.COMPLEX_UNIT_PX, IntroPage.scale(28f, width))

        skipButton.layoutParams = skipButton.layoutParams.apply { height = px(72f) }
        skipButton.setTextSize(TypedValue.COMPLEX_UNIT_PX, IntroPage.scale(25f, width))

        indicators.children.forEachIndexed { index, indicator ->
            indicator.isVisible = index < pages.size
            indicator.layoutParams = (indicator.layoutParams as LinearLayout.LayoutParams).apply {
                this.width = px(5f)
                height = px(21f)
                topMargin = if (index == 0) 0 else px(14f)
            }
        }
        (indicators.layoutParams as ViewGroup.MarginLayoutParams).marginStart = px(52f)
    }

    private fun updateControls(position: Int) {
        indicators.children.forEachIndexed { index, indicator ->
            indicator.isSelected = index == position
        }
        nativeAds.show(position)
        skipButton.isVisible = position < pages.lastIndex
    }

    override fun onDestroy() {
        if (::nativeAds.isInitialized) nativeAds.destroy()
        super.onDestroy()
    }

    private fun openHome() {
        LibraryRepository(this).introStepDone = true
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
