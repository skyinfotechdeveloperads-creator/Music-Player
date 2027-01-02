package com.musicplayre.audiocutter.ads

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RatingBar
import android.widget.TextView
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.MediaView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.musicplayre.audiocutter.R

/** Loads native ads and binds them to the small, medium and big layouts. */
object NativeAdManager {

    private const val TAG = "NativeAd"

    /** Requests one native ad. [onResult] receives null when loading fails. */
    fun load(context: Context, onResult: (NativeAd?) -> Unit) {
        val app = context.applicationContext
        AdsManager.initialize(app) { available ->
            if (!available) return@initialize onResult(null)
            val unitId = AdsConfig.nativeId(app)
            AdLoader.Builder(app, unitId)
                .forNativeAd { ad ->
                    ad.setOnPaidEventListener(AdImpressions.listener(app, "native", unitId) { ad.responseInfo })
                    onResult(ad)
                }
                .withAdListener(object : AdListener() {
                    override fun onAdFailedToLoad(error: LoadAdError) {
                        Log.w(TAG, "Native ad failed to load: ${error.message}")
                        onResult(null)
                    }
                })
                .withNativeAdOptions(
                    NativeAdOptions.Builder()
                        .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                        .build()
                )
                .build()
                .loadAd(AdRequest.Builder().build())
        }
    }

    /** Creates the view for [size] filled with [ad]. */
    fun createView(parent: ViewGroup, ad: NativeAd, size: NativeAdSize): NativeAdView {
        val view = LayoutInflater.from(parent.context).inflate(size.layout, parent, false) as NativeAdView
        val headline = view.findViewById<TextView>(R.id.ad_headline)
        val body = view.findViewById<TextView?>(R.id.ad_body)
        val action = view.findViewById<TextView>(R.id.ad_call_to_action)
        val icon = view.findViewById<ImageView>(R.id.ad_icon)
        val media = view.findViewById<MediaView?>(R.id.ad_media)
        val stars = view.findViewById<RatingBar?>(R.id.ad_stars)

        headline.text = ad.headline
        view.headlineView = headline

        if (body != null) {
            body.text = ad.body
            body.isVisible = !ad.body.isNullOrEmpty()
            view.bodyView = body
        }

        val rating = ad.starRating
        if (stars != null) {
            stars.isVisible = rating != null && rating > 0.0
            if (rating != null) stars.rating = rating.toFloat()
            view.starRatingView = stars
        }

        action.text = ad.callToAction
        action.isInvisible = ad.callToAction.isNullOrEmpty()
        view.callToActionView = action

        val image = ad.icon?.drawable
        icon.setImageDrawable(image)
        icon.isVisible = image != null
        icon.clipToOutline = true
        view.iconView = icon

        if (media != null) {
            media.clipToOutline = true
            media.setImageScaleType(ImageView.ScaleType.FIT_CENTER)
            view.mediaView = media
        }

        view.setNativeAd(ad)
        return view
    }
}
