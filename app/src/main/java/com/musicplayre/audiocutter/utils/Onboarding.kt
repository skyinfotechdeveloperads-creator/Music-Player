package com.musicplayre.audiocutter.utils

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.musicplayre.audiocutter.activities.IntroActivity
import com.musicplayre.audiocutter.activities.LanguageActivity
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.activities.PermissionActivity
import com.musicplayre.audiocutter.activities.ThemeSetupActivity
import com.musicplayre.audiocutter.firebase.AppRemoteConfig
import com.musicplayre.audiocutter.models.IntroPage
import com.musicplayre.audiocutter.repository.LibraryRepository

/** First-run order: Language → Permission → Theme → Intro. Firebase flags can hide any step. */
object Onboarding {

    fun nextAfterSplash(context: Context): Class<out Activity> {
        if (MusicPlayer.current != null) return MainActivity::class.java
        return next(context, Step.SPLASH)
    }

    fun nextIntent(context: Context, after: Step): Intent =
        Intent(context, next(context, after))

    fun introPages(): List<IntroPage> = IntroPage.pages.filterIndexed { index, _ ->
        when (index) {
            0 -> AppRemoteConfig.intro1Show
            1 -> AppRemoteConfig.intro2Show
            2 -> AppRemoteConfig.intro3Show
            else -> true
        }
    }

    private fun next(context: Context, after: Step): Class<out Activity> {
        val library = LibraryRepository(context)
        if (after < Step.LANGUAGE && AppRemoteConfig.isLanguageShow && !library.languageChosen) {
            return LanguageActivity::class.java
        }
        if (after < Step.PERMISSION && AppRemoteConfig.isPermissionShow && !library.permissionStepDone) {
            return PermissionActivity::class.java
        }
        if (after < Step.THEME && AppRemoteConfig.isThemeShow && !library.themeStepDone) {
            return ThemeSetupActivity::class.java
        }
        if (after < Step.INTRO && !library.introStepDone && introPages().isNotEmpty()) {
            return IntroActivity::class.java
        }
        return MainActivity::class.java
    }

    enum class Step { SPLASH, LANGUAGE, PERMISSION, THEME, INTRO }
}
