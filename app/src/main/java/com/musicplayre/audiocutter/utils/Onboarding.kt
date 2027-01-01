package com.musicplayre.audiocutter.utils

import android.app.Activity
import android.content.Context
import com.musicplayre.audiocutter.activities.IntroActivity
import com.musicplayre.audiocutter.activities.LanguageActivity
import com.musicplayre.audiocutter.activities.MainActivity
import com.musicplayre.audiocutter.activities.PermissionActivity
import com.musicplayre.audiocutter.activities.ThemeSetupActivity
import com.musicplayre.audiocutter.repository.LibraryRepository

/** First-run order: Language → Permission → Theme → Intro. Later launches keep Intro. */
object Onboarding {

    fun nextAfterSplash(context: Context): Class<out Activity> {
        if (MusicPlayer.current != null) return MainActivity::class.java
        val library = LibraryRepository(context)
        return when {
            !library.languageChosen -> LanguageActivity::class.java
            !library.permissionStepDone -> PermissionActivity::class.java
            !library.themeStepDone -> ThemeSetupActivity::class.java
            else -> IntroActivity::class.java
        }
    }
}
