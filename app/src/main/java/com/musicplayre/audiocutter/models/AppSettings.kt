package com.musicplayre.audiocutter.models

import androidx.annotation.StringRes
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ui.components.BottomNavTab

enum class ThemeMode(@param:StringRes val label: Int) {
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark),
    SYSTEM(R.string.theme_system)
}

enum class PlayerTheme(@param:StringRes val label: Int) {
    NORMAL(R.string.player_theme_normal),
    CIRCULAR(R.string.player_theme_circular),
    FULL(R.string.player_theme_full),
    BLUR(R.string.player_theme_blur),
    CARD(R.string.player_theme_card)
}

data class LibraryCategory(val tab: BottomNavTab, val visible: Boolean) {
    companion object {
        val defaults: List<LibraryCategory>
            get() = BottomNavTab.entries.map { LibraryCategory(it, it.enabledByDefault) }

        fun parse(value: String?): List<LibraryCategory> {
            if (value.isNullOrEmpty()) return defaults
            val saved = value.split(',').mapNotNull { entry ->
                val parts = entry.split(':')
                val tab = BottomNavTab.entries.firstOrNull { it.name == parts[0] } ?: return@mapNotNull null
                LibraryCategory(tab, parts.getOrNull(1) == "1")
            }.distinctBy { it.tab }
            val all = saved + defaults.filter { d -> saved.none { it.tab == d.tab } }
            // Home holds the menu and settings, so it always stays visible.
            return all.map { if (it.tab == BottomNavTab.HOME) it.copy(visible = true) else it }
        }

        fun encode(list: List<LibraryCategory>) =
            list.joinToString(",") { "${it.tab.name}:${if (it.visible) 1 else 0}" }
    }
}

/** Equalizer presets described as gain in dB across five frequency points. */
enum class EqualizerPreset(@param:StringRes val label: Int, private val gains: FloatArray) {
    CLASSICAL(R.string.eq_classical, floatArrayOf(5f, 3f, -2f, 4f, 4f)),
    DANCE(R.string.eq_dance, floatArrayOf(6f, 0f, 2f, 4f, 1f)),
    POP(R.string.eq_pop, floatArrayOf(-1f, 2f, 5f, 1f, -2f)),
    FLAT(R.string.eq_flat, floatArrayOf(0f, 0f, 0f, 0f, 0f)),
    ROCK(R.string.eq_rock, floatArrayOf(5f, 3f, -1f, 3f, 5f)),
    JAZZ(R.string.eq_jazz, floatArrayOf(4f, 2f, -2f, 2f, 5f));

    /** Gain in dB for band [index] of [count] bands. */
    fun gain(index: Int, count: Int): Float {
        if (count <= 1) return gains[2]
        val position = index * (gains.size - 1f) / (count - 1)
        val low = position.toInt().coerceAtMost(gains.lastIndex)
        val high = (low + 1).coerceAtMost(gains.lastIndex)
        return gains[low] + (gains[high] - gains[low]) * (position - low)
    }
}
