package com.musicplayre.audiocutter.utils

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.firebase.AppRemoteConfig
import com.musicplayre.audiocutter.ui.dialogs.OverlayDialog

/** App-wide actions shared by the drawer and settings. */
object AppActions {

    fun showPrivacy(activity: ComponentActivity) {
        AppRemoteConfig.whenReady { openPrivacy(activity) }
    }

    private fun openPrivacy(activity: ComponentActivity) {
        val url = AppRemoteConfig.privacyPolicy
        if (url.startsWith("https://") || url.startsWith("http://")) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                return
            } catch (_: ActivityNotFoundException) {
                // Fall through to the in-app text if no browser can open the link.
            }
        }
        val dialog = OverlayDialog(activity, R.layout.dialog_song_details)
        val view = dialog.content
        view.layoutParams.width = (280 * activity.resources.displayMetrics.density).toInt()
        view.findViewById<TextView>(R.id.details_title).setText(R.string.drawer_privacy)
        view.findViewById<TextView>(R.id.details_body).setText(R.string.privacy_body)
        view.findViewById<View>(R.id.details_close).apply {
            Animations.pressable(this)
            setOnClickListener { dialog.dismiss() }
        }
        dialog.show()
    }

    fun rate(activity: ComponentActivity) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${activity.packageName}")))
        } catch (e: ActivityNotFoundException) {
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(storeUrl(activity))))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(activity, R.string.drawer_store_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun share(activity: ComponentActivity) {
        val text = activity.getString(
            R.string.drawer_share_text, activity.getString(R.string.app_name), storeUrl(activity)
        )
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        activity.startActivity(Intent.createChooser(intent, activity.getString(R.string.drawer_share)))
    }

    private fun storeUrl(activity: ComponentActivity) =
        "https://play.google.com/store/apps/details?id=${activity.packageName}"
}
