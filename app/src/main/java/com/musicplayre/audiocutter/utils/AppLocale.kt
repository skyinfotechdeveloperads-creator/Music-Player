package com.musicplayre.audiocutter.utils

import android.content.Context
import android.content.res.Configuration
import com.musicplayre.audiocutter.repository.LibraryRepository
import java.util.Locale

/** App languages shown on the first-run language screen. */
object AppLocale {

    data class Language(val code: String, val nativeName: String, val englishName: String)

    val languages = listOf(
        Language("en", "English", "English"),
        Language("hi", "हिन्दी", "Hindi"),
        Language("gu", "ગુજરાતી", "Gujarati"),
        Language("es", "Español", "Spanish"),
        Language("zh", "中文", "Chinese"),
        Language("fr", "Français", "French"),
        Language("ru", "Русский", "Russian"),
        Language("th", "ไทย", "Thai"),
        Language("ja", "日本語", "Japanese"),
        Language("de", "Deutsch", "German"),
        Language("it", "Italiano", "Italian"),
        Language("el", "Ελληνικά", "Greek"),
        Language("da", "Dansk", "Danish"),
        Language("ko", "한국어", "Korean"),
        Language("tr", "Türkçe", "Turkish"),
        Language("fil", "Filipino", "Filipino")
    )

    fun supported(code: String): Boolean = languages.any { it.code == code }

    fun defaultCode(context: Context): String {
        val saved = LibraryRepository.savedLanguage(context)
        if (supported(saved)) return saved
        val device = context.resources.configuration.locales[0].language
        return if (supported(device)) device else "en"
    }

    fun displayName(code: String): String =
        languages.firstOrNull { it.code == code }?.nativeName ?: "English"

    /** Wraps [base] with the saved app language, or the device language on first run. */
    fun wrap(base: Context): Context {
        val locale = Locale.forLanguageTag(defaultCode(base))
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}
