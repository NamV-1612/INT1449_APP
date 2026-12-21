package com.soundiff.app.ui.common

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.view.View
import android.view.animation.PathInterpolator

/**
 * Bộ đường cong chuyển động & phản hồi chạm chuẩn Soft Stone Studio
 * (khớp cubic-bezier(0.22, 1, 0.36, 1) và spring nhẹ từ prototype HTML).
 */
object StudioMotion {

    val EASE_OUT: PathInterpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
    val SPRING: PathInterpolator = PathInterpolator(0.18f, 1.25f, 0.35f, 1f)

    @SuppressLint("ClickableViewAccessibility")
    fun attachPressFeedback(vararg views: View, scaleDown: Float = 0.965f) {
        views.forEach { target ->
            target.setOnTouchListener { v, event ->
                if (!v.isEnabled) return@setOnTouchListener false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        v.animate().cancel()
                        v.animate()
                            .scaleX(scaleDown)
                            .scaleY(scaleDown)
                            .setDuration(85L)
                            .setInterpolator(EASE_OUT)
                            .start()
                    }
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> {
                        v.animate().cancel()
                        v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(190L)
                            .setInterpolator(SPRING)
                            .start()
                    }
                }
                false
            }
        }
    }
}
