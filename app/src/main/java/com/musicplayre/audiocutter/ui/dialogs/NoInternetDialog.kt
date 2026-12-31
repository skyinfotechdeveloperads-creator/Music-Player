package com.musicplayre.audiocutter.ui.dialogs

import android.animation.ObjectAnimator
import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.network.NetworkMonitor
import com.musicplayre.audiocutter.utils.Animations
import com.musicplayre.audiocutter.utils.AppTheme

/** Blocks the screen until the internet connection returns. */
class NoInternetDialog(private val activity: Activity) {

    private val dialog = Dialog(activity)
    private val content: View = LayoutInflater.from(activity).inflate(R.layout.dialog_no_internet, null)

    init {
        val density = activity.resources.displayMetrics.density
        content.findViewById<View>(R.id.no_internet_icon).background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ColorUtils.setAlphaComponent(AppTheme.accent(activity), 40))
        }
        content.findViewById<View>(R.id.no_internet_retry).apply {
            Animations.pressable(this, 0.96f)
            setOnClickListener {
                if (!NetworkMonitor.refresh()) {
                    ObjectAnimator.ofFloat(content, View.TRANSLATION_X, 0f, -8 * density, 8 * density, -5 * density, 5 * density, 0f)
                        .setDuration(360).start()
                    Toast.makeText(activity, R.string.no_internet_still, Toast.LENGTH_SHORT).show()
                }
            }
        }
        content.findViewById<View>(R.id.no_internet_settings).setOnClickListener { openSettings() }

        dialog.setCancelable(false)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setContentView(content, ViewGroup.LayoutParams((270 * density).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT))
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((270 * density).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.7f)
        }
    }

    fun show() {
        if (dialog.isShowing || activity.isFinishing || activity.isDestroyed) return
        dialog.show()
        content.alpha = 0f
        content.scaleX = 0.86f
        content.scaleY = 0.86f
        content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(Animations.smooth).start()
    }

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss()
    }

    private fun openSettings() {
        try {
            activity.startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        } catch (e: ActivityNotFoundException) {
            try {
                activity.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            } catch (_: ActivityNotFoundException) {
            }
        }
    }
}
