package com.musicplayre.audiocutter.ui.dialogs

import android.view.Gravity
import android.view.inputmethod.InputMethodManager
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.annotation.LayoutRes
import androidx.core.view.updatePadding
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.musicplayre.audiocutter.R
import com.musicplayre.audiocutter.utils.Animations

/** Modal panel drawn inside the activity so it keeps the app colors and scale. */
class OverlayDialog(
    private val activity: ComponentActivity,
    @LayoutRes layout: Int,
    private val sheet: Boolean = false
) {
    private val host: FrameLayout = activity.findViewById(R.id.main)
    private val scrim = object : FrameLayout(activity) {
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean = dismissed || super.dispatchTouchEvent(ev)
    }
    val content: View = LayoutInflater.from(activity).inflate(layout, scrim, false)
    private var dismissed = false
    var onDismiss: (() -> Unit)? = null

    private val back = object : OnBackPressedCallback(true) {
        override fun handleOnBackPressed() = dismiss()
    }

    init {
        scrim.setBackgroundColor(if (sheet) 0x40000000 else 0x91000000.toInt())
        scrim.translationZ = 40 * activity.resources.displayMetrics.density
        scrim.setOnClickListener { dismiss() }
        content.isClickable = true
        val params = content.layoutParams as FrameLayout.LayoutParams
        params.gravity = if (sheet) Gravity.BOTTOM else Gravity.CENTER
        scrim.addView(content, params)
        if (!sheet) {
            ViewCompat.setOnApplyWindowInsetsListener(scrim) { v, insets ->
                val ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
                v.updatePadding(bottom = (ime - host.paddingBottom).coerceAtLeast(0))
                insets
            }
        }
    }

    fun show() {
        val params = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        params.topMargin = -host.paddingTop
        scrim.updatePadding(top = host.paddingTop)
        host.clipToPadding = false
        host.addView(scrim, params)
        ViewCompat.requestApplyInsets(scrim)
        activity.onBackPressedDispatcher.addCallback(activity, back)
        scrim.alpha = 0f
        scrim.animate().alpha(1f).setDuration(220).start()
        if (sheet) {
            content.translationY = host.height * 0.5f
            content.animate().translationY(0f).setDuration(340).setInterpolator(Animations.smooth).start()
        } else {
            content.scaleX = 0.86f
            content.scaleY = 0.86f
            content.animate().scaleX(1f).scaleY(1f).setDuration(280).setInterpolator(Animations.smooth).start()
        }
    }

    fun dismiss() {
        if (dismissed) return
        dismissed = true
        back.remove()
        onDismiss?.invoke()
        activity.getSystemService(InputMethodManager::class.java)
            .hideSoftInputFromWindow(content.windowToken, 0)
        content.clearFocus()
        if (sheet) {
            content.animate().translationY(content.height.toFloat()).setDuration(220).start()
        } else {
            content.animate().scaleX(0.9f).scaleY(0.9f).setDuration(180).start()
        }
        scrim.animate().alpha(0f).setDuration(200).withEndAction { host.removeView(scrim) }.start()
    }
}
