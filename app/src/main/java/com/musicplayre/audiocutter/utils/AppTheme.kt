package com.musicplayre.audiocutter.utils

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.util.TypedValue
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.musicplayre.audiocutter.models.ThemeMode
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.repository.LibraryRepository

/** Applies the chosen light/dark mode and accent color. */
object AppTheme {

    fun isLight(context: Context): Boolean = when (LibraryRepository(context).themeMode) {
        ThemeMode.LIGHT -> true
        ThemeMode.DARK -> false
        ThemeMode.SYSTEM ->
            Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK !=
                Configuration.UI_MODE_NIGHT_YES
    }

    fun applyMode(config: Configuration, light: Boolean) {
        val night = if (light) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    }

    /** Keeps the splash and intro screens in their original dark look. */
    fun darkContext(base: Context): Context {
        val config = Configuration(base.resources.configuration)
        applyMode(config, light = false)
        return base.createConfigurationContext(config)
    }

    fun applyAccent(context: Context) {
        val styles = context.resources.obtainTypedArray(R.array.accent_styles)
        val style = styles.getResourceId(LibraryRepository(context).accent, 0)
        styles.recycle()
        if (style != 0) context.theme.applyStyle(style, true)
    }

    fun palette(context: Context): List<Int> {
        val colors = context.resources.obtainTypedArray(R.array.accent_colors)
        val list = List(colors.length()) { colors.getColor(it, 0) }
        colors.recycle()
        return list
    }

    @ColorInt
    fun accent(context: Context): Int = attr(context, R.attr.appAccent)

    @ColorInt
    fun accentLight(context: Context): Int = attr(context, R.attr.appAccentLight)

    /** Resolves a color resource, mapping the accent resource to the chosen accent. */
    @ColorInt
    fun color(context: Context, @ColorRes id: Int): Int =
        if (id == R.color.accent_pink) accent(context) else ContextCompat.getColor(context, id)

    private fun attr(context: Context, attr: Int): Int {
        val value = TypedValue()
        return if (context.theme.resolveAttribute(attr, value, true)) value.data
        else ContextCompat.getColor(context, R.color.accent_pink)
    }
}
