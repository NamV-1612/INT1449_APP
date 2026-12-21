package com.soundiff.app.ui.device

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatImageView
import com.soundiff.app.ui.common.StudioMotion

/**
 * Hero headphone image with a smooth bottom-up grayscale-to-color reveal animation
 * when switching headphones: a faded monochrome backdrop stays underneath while
 * full vivid color sweeps cleanly from bottom to top.
 */
class HeroRevealImageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    private val grayscaleFilter = ColorMatrixColorFilter(
        ColorMatrix().apply { setSaturation(0f) }
    )
    private var revealProgress: Float = 1f
    private var revealAnimator: ValueAnimator? = null

    fun animateColorReveal(durationMs: Long = 540L) {
        revealAnimator?.cancel()
        revealProgress = 0f
        invalidate()
        revealAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = durationMs
            interpolator = StudioMotion.EASE_OUT
            addUpdateListener { anim ->
                revealProgress = (anim.animatedValue as Float).coerceIn(0f, 1f)
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    revealProgress = 1f
                    drawable?.apply {
                        colorFilter = null
                        alpha = 255
                    }
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val d = drawable
        if (d == null || revealProgress >= 0.999f) {
            d?.apply {
                if (colorFilter != null) colorFilter = null
                if (alpha != 255) alpha = 255
            }
            super.onDraw(canvas)
            return
        }

        // 1. Base muted monochrome layer across the full image without mutating drawable alpha
        val bwLayer = canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), 96)
        d.colorFilter = grayscaleFilter
        super.onDraw(canvas)
        canvas.restoreToCount(bwLayer)

        // 2. Full-color sweep layer clipped from bottom (height) upward to (1 - revealProgress) * height
        d.colorFilter = null
        val revealTopY = height * (1f - revealProgress.coerceIn(0f, 1f))
        val save = canvas.save()
        canvas.clipRect(0f, revealTopY, width.toFloat(), height.toFloat())
        super.onDraw(canvas)
        canvas.restoreToCount(save)
    }

    override fun onDetachedFromWindow() {
        revealAnimator?.cancel()
        revealAnimator = null
        super.onDetachedFromWindow()
    }
}
