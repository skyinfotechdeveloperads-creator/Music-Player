package com.musicplayre.audiocutter.ui.dialogs

import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.ads.NativeAdSize
import com.musicplayre.audiocutter.ads.NativeAdSlot
import com.musicplayre.audiocutter.ads.NativeAds
import com.musicplayre.audiocutter.utils.Animations

/** Confirms leaving the app and shows a big native ad. */
class ExitDialog(private val activity: ComponentActivity) {

    private var dialog: OverlayDialog? = null
    private var ad: NativeAdSlot? = null

    val isShowing: Boolean
        get() = dialog != null

    fun show() {
        if (dialog != null) return
        val overlay = OverlayDialog(activity, R.layout.dialog_exit)
        val view = overlay.content
        val stay = view.findViewById<TextView>(R.id.exit_stay)
        val leave = view.findViewById<TextView>(R.id.exit_leave)
        Animations.pressable(stay)
        Animations.pressable(leave)
        stay.setOnClickListener { overlay.dismiss() }
        leave.setOnClickListener {
            overlay.dismiss()
            activity.finishAffinity()
        }
        overlay.onDismiss = {
            ad?.destroy()
            ad = null
            dialog = null
        }
        dialog = overlay
        overlay.show()
        ad = NativeAds.show(view.findViewById<FrameLayout>(R.id.exit_ad), NativeAdSize.BIG)
    }

    fun dismiss() {
        dialog?.dismiss()
    }
}
