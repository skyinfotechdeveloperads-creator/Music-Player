package com.musicplayre.audiocutter.activities

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.repository.LibraryRepository
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppLocale
import com.musicplayre.audiocutter.utils.Onboarding

class LanguageActivity : OnboardActivity() {

    private lateinit var library: LibraryRepository
    private lateinit var list: LinearLayout
    private var selected = "en"
    private var original = "en"
    private val fromApp: Boolean
        get() = intent?.getBooleanExtra(EXTRA_FROM_APP, false) == true

    override val forceDark: Boolean
        get() = !fromApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_language)
        library = LibraryRepository(this)
        list = findViewById(R.id.language_list)
        selected = savedInstanceState?.getString(KEY_SELECTED) ?: AppLocale.defaultCode(this)
        original = savedInstanceState?.getString(KEY_ORIGINAL) ?: AppLocale.defaultCode(this)
        bindInsets(R.id.language_root)
        renderLanguages()

        val back = findViewById<ImageView>(R.id.language_back)
        back.isVisible = fromApp
        back.setOnClickListener { onBackPressedDispatcher.onBackPressed() }

        val saveButton = findViewById<TextView>(R.id.language_save)
        Animations.pressable(saveButton)
        saveButton.setOnClickListener { confirm() }
        loadAd(findViewById(R.id.language_ad), NativeAdSize.BIG)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (fromApp) finish() else finishAffinity()
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SELECTED, selected)
        outState.putString(KEY_ORIGINAL, original)
    }

    private fun renderLanguages(animate: Boolean = true) {
        list.removeAllViews()
        val inflater = LayoutInflater.from(this)
        AppLocale.languages.forEachIndexed { index, language ->
            val row = inflater.inflate(R.layout.item_language, list, false)
            val nativeName = row.findViewById<TextView>(R.id.language_native)
            val englishName = row.findViewById<TextView>(R.id.language_english)
            val badge = row.findViewById<TextView>(R.id.language_badge)
            val check = row.findViewById<ImageView>(R.id.language_check)
            nativeName.text = language.nativeName
            englishName.text = language.englishName
            englishName.isVisible = language.nativeName != language.englishName
            badge.text = language.code.uppercase()
            bindLanguageRow(row, language.code == selected)
            row.setOnClickListener {
                if (selected == language.code) return@setOnClickListener
                selected = language.code
                renderLanguages(animate = false)
            }
            Animations.pressable(row, 0.98f)
            list.addView(row)
            if (animate) Animations.fadeIn(row, delay = index * 20L)
        }
    }

    private fun bindLanguageRow(row: View, chosen: Boolean) {
        val badge = row.findViewById<TextView>(R.id.language_badge)
        val check = row.findViewById<ImageView>(R.id.language_check)
        row.setBackgroundResource(
            if (chosen) R.drawable.bg_onboard_row_selected else R.drawable.bg_onboard_row
        )
        badge.setBackgroundResource(
            if (chosen) R.drawable.bg_onboard_badge_selected else R.drawable.bg_onboard_badge
        )
        badge.setTextColor(
            if (chosen) getColor(R.color.on_accent) else getColor(R.color.white)
        )
        check.isVisible = chosen
    }

    private fun confirm() {
        library.appLanguage = selected
        library.languageChosen = true
        if (fromApp) {
            startActivity(
                Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            )
            finish()
        } else {
            startActivity(Onboarding.nextIntent(this, Onboarding.Step.LANGUAGE))
            finish()
        }
    }

    companion object {
        const val EXTRA_FROM_APP = "from_app"
        const val EXTRA_SETTINGS = EXTRA_FROM_APP
        private const val KEY_SELECTED = "selected_language"
        private const val KEY_ORIGINAL = "original_language"

        fun fromSettings(context: Context) =
            Intent(context, LanguageActivity::class.java).putExtra(EXTRA_FROM_APP, true)
    }
}
