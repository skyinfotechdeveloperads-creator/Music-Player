package com.musicplayre.audiocutter.firebase

import android.app.Application
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.FirebaseCrashlytics

/** Starts Analytics, Crashlytics, and Remote Config. */
object FirebaseServices {

    fun initialize(app: Application) {
        FirebaseAnalytics.getInstance(app).setAnalyticsCollectionEnabled(true)
        FirebaseCrashlytics.getInstance().setCrashlyticsCollectionEnabled(true)
        AppRemoteConfig.initialize(app)
    }
}
