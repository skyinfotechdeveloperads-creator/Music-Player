package com.musicplayre.audiocutter.utils

import android.annotation.SuppressLint
import android.view.animation.OvershootInterpolator
import android.view.MotionEvent
import android.view.View
import androidx.interpolator.view.animation.FastOutSlowInInterpolator

object Animations {

    val smooth = FastOutSlowInInterpolator()

    /** Gently shrinks a view while it is pressed. */
    @SuppressLint("ClickableViewAccessibility")
    fun pressable(view: View, scale: Float = 0.92f) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN ->
                    v.animate().setStartDelay(0).scaleX(scale).scaleY(scale).setDuration(110).setInterpolator(smooth).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    v.animate().setStartDelay(0).scaleX(1f).scaleY(1f).setDuration(220)
                        .setInterpolator(OvershootInterpolator(2f)).start()
            }
            false
        }
    }

    fun pop(view: View) {
        view.animate().cancel()
        view.scaleX = 0.6f
        view.scaleY = 0.6f
        view.animate().setStartDelay(0).scaleX(1f).scaleY(1f).setDuration(360)
            .setInterpolator(OvershootInterpolator(3f)).start()
    }

    fun fadeIn(view: View, delay: Long = 0L, offsetDp: Float = 12f) {
        view.animate().cancel()
        view.alpha = 0f
        view.translationY = offsetDp * view.resources.displayMetrics.density
        view.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(320)
            .setInterpolator(smooth).withEndAction { view.animate().setStartDelay(0) }.start()
    }
}
