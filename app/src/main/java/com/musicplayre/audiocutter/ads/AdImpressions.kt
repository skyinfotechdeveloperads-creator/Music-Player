package com.musicplayre.audiocutter.ads

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.android.gms.ads.AdValue
import com.google.android.gms.ads.OnPaidEventListener
import com.google.android.gms.ads.ResponseInfo
import com.google.firebase.analytics.FirebaseAnalytics

/** Logs one Firebase ad_impression event for every ad that records an impression. */
object AdImpressions {

    private const val TAG = "ad_impression"

    fun listener(
        context: Context,
        format: String,
        adUnitId: String,
        responseInfo: () -> ResponseInfo?
    ) = OnPaidEventListener { adValue ->
        log(context, format, adUnitId, adValue, responseInfo())
    }

    private fun log(
        context: Context,
        format: String,
        adUnitId: String,
        adValue: AdValue,
        responseInfo: ResponseInfo?
    ) {
        val source = responseInfo?.loadedAdapterResponseInfo?.adSourceName.orEmpty()
        val value = adValue.valueMicros / 1_000_000.0
        FirebaseAnalytics.getInstance(context.applicationContext).logEvent(
            FirebaseAnalytics.Event.AD_IMPRESSION,
            Bundle().apply {
                putString(FirebaseAnalytics.Param.AD_PLATFORM, "AdMob")
                putString(FirebaseAnalytics.Param.AD_FORMAT, format)
                putString(FirebaseAnalytics.Param.AD_UNIT_NAME, adUnitId)
                if (source.isNotEmpty()) putString(FirebaseAnalytics.Param.AD_SOURCE, source)
                putString(FirebaseAnalytics.Param.CURRENCY, adValue.currencyCode)
                putDouble(FirebaseAnalytics.Param.VALUE, value)
            }
        )
//        Log.i(TAG, "$format $adUnitId $value ${adValue.currencyCode} $source")
    }
}
