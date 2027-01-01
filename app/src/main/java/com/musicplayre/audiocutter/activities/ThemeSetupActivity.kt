package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.LayoutRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.models.ThemeMode
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme
import com.musicplayre.audiocutter.utils.Onboarding

class ThemeSetupActivity : OnboardActivity() {

    override val forceDark = false

    private lateinit var library: LibraryRepository
    private lateinit var themes: LinearLayout
    private lateinit var accents: GridLayout
    private var selectedMode = ThemeMode.SYSTEM
    private var selectedAccent = 0
    private val fromApp: Boolean
        get() = intent?.getBooleanExtra(EXTRA_FROM_APP, false) == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_theme_setup)
        library = LibraryRepository(this)
        selectedMode = savedInstanceState?.getString(KEY_MODE)?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: library.themeMode
        selectedAccent = savedInstanceState?.getInt(KEY_ACCENT) ?: library.accent
        themes = findViewById(R.id.theme_choices)
        accents = findViewById(R.id.theme_accents)
        bindInsets(R.id.theme_root)
        loadAd(findViewById(R.id.theme_ad))
//        bindLivePreview()
        renderThemes()
        renderAccents()
        Animations.fadeIn(findViewById(R.id.theme_title))
        Animations.fadeIn(findViewById(R.id.theme_desc), delay = 40L)
//        Animations.fadeIn(findViewById(R.id.theme_preview_panel), delay = 80L)
        Animations.fadeIn(findViewById(R.id.theme_choices), delay = 120L)
        Animations.fadeIn(accents, delay = 160L)

        val continueButton = findViewById<TextView>(R.id.theme_continue)
        Animations.pressable(continueButton)
        continueButton.setOnClickListener {
            library.themeMode = selectedMode
            library.accent = selectedAccent
            library.themeStepDone = true
            if (fromApp) {
                setResult(SettingsActivity.RESULT_RELOAD)
                finish()
            } else {
                startActivity(Onboarding.nextIntent(this, Onboarding.Step.THEME))
                finish()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (fromApp) finish() else finishAffinity()
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_MODE, selectedMode.name)
        outState.putInt(KEY_ACCENT, selectedAccent)
    }

//    private fun bindLivePreview() {
////        val preview = findViewById<FrameLayout>(R.id.theme_live_preview)
//        preview.removeAllViews()
//        layoutInflater.inflate(previewLayout(library.themeMode), preview, true)
////        findViewById<TextView>(R.id.theme_preview_mode).setText(library.themeMode.label)
//        findViewById<View>(R.id.theme_preview_accent).background = GradientDrawable().apply {
//            shape = GradientDrawable.OVAL
//            setColor(AppTheme.accent(this@ThemeSetupActivity))
//        }
//    }

    private fun renderThemes() {
        themes.removeAllViews()
        val inflater = LayoutInflater.from(this)
        val accent = selectedAccentColor()
        ThemeMode.entries.forEach { mode ->
            val card = inflater.inflate(R.layout.item_theme_choice, themes, false)
            val selected = selectedMode == mode
            card.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = if (mode.ordinal == 0) 0 else dp(8)
            }
            val preview = card.findViewById<FrameLayout>(R.id.theme_preview)
            inflater.inflate(previewLayout(mode), preview, true)
            val label = card.findViewById<TextView>(R.id.theme_choice_label)
            label.setText(mode.label)
            label.setTextColor(if (selected) accent else ContextCompat.getColor(this, R.color.white))
            card.findViewById<ImageView>(R.id.theme_choice_check).isVisible = selected
            card.setBackgroundResource(
                if (selected) R.drawable.bg_theme_choice_selected else R.drawable.bg_theme_choice
            )
            card.setOnClickListener {
                if (selectedMode == mode) return@setOnClickListener
                selectedMode = mode
                renderThemes()
            }
            Animations.pressable(card, 0.96f)
            themes.addView(card)
        }
    }

    @LayoutRes
    private fun previewLayout(mode: ThemeMode) = when (mode) {
        ThemeMode.LIGHT -> R.layout.include_theme_mini_light
        ThemeMode.DARK -> R.layout.include_theme_mini_dark
        ThemeMode.SYSTEM -> R.layout.include_theme_mini_system
    }

    private fun renderAccents() {
        accents.removeAllViews()
        val palette = AppTheme.palette(this)
        val white = ContextCompat.getColor(this, R.color.on_accent)
        val accent = selectedAccentColor()
        val chosenFamily = selectedAccent / SHADES
        (0 until FAMILIES).forEach { family ->
            val selected = family == chosenFamily
            val swatch = FrameLayout(this).apply {
                background = swatchBackground(selected, accent)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (family == chosenFamily) return@setOnClickListener
                    val shade = selectedAccent % SHADES
                    selectedAccent = family * SHADES + shade
                    renderThemes()
                    renderAccents()
                }
                addView(
                    ImageView(this@ThemeSetupActivity).apply {
                        setImageResource(R.drawable.ic_check)
                        imageTintList = ColorStateList.valueOf(white)
                        scaleType = ImageView.ScaleType.CENTER
                        imageAlpha = if (selected) 255 else 0
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(palette[family * SHADES])
                        }
                    },
                    FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER)
                )
            }
            accents.addView(swatch, GridLayout.LayoutParams().apply {
                width = dp(48)
                height = dp(48)
                setMargins(dp(5), dp(4), dp(5), dp(4))
            })
            Animations.pressable(swatch)
        }
    }

    private fun swatchBackground(selected: Boolean, accent: Int) = LayerDrawable(
        arrayOf(
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                if (selected) setStroke(dp(2), accent)
            },
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.TRANSPARENT)
                if (selected) setStroke(dp(2), Color.WHITE)
            }
        )
    ).apply {
        if (selected) {
            setLayerInset(1, dp(3), dp(3), dp(3), dp(3))
        }
    }

    private fun selectedAccentColor(): Int =
        AppTheme.palette(this).getOrElse(selectedAccent) { AppTheme.accent(this) }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val FAMILIES = 8
        const val SHADES = 4
        const val KEY_MODE = "selected_theme"
        const val KEY_ACCENT = "selected_accent"
        const val EXTRA_FROM_APP = "from_app"

        fun fromSettings(context: Context) =
            Intent(context, ThemeSetupActivity::class.java).putExtra(EXTRA_FROM_APP, true)
    }
}
