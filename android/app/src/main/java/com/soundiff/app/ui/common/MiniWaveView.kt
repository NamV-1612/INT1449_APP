package com.soundiff.app.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Compact 4-bar equalizer wave indicator matching the HTML prototype miniWave icon.
 */
class MiniWaveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 2f * density
    }

    // Normalized bar geometry in 16x16 coordinate space matching HTML ICONS.miniWave
    private val barPositions = floatArrayOf(2f / 16f, 6f / 16f, 10f / 16f, 14f / 16f)
    private val barHalfHeights = floatArrayOf(2.2f / 16f, 5.0f / 16f, 3.4f / 16f, 1.8f / 16f)
    private val phaseOffsets = floatArrayOf(0f, 0.9f, 1.8f, 2.7f)

    private var wavePhase = 0f
    private var isAnimated = true
    private var animator: ValueAnimator? = null

    fun setWaveColor(color: Int) {
        if (barPaint.color != color) {
            barPaint.color = color
            invalidate()
        }
    }

    fun setAnimated(animated: Boolean) {
        if (isAnimated == animated) return
        isAnimated = animated
        updateAnimatorState()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val defaultSize = (14f * density).toInt()
        setMeasuredDimension(
            resolveSize(defaultSize, widthMeasureSpec),
            resolveSize(defaultSize, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        barPaint.strokeWidth = (w * 0.125f).coerceAtLeast(1.5f * density)
        val cy = h * 0.5f
        for (i in barPositions.indices) {
            val scale = if (isAnimated) {
                0.85f + 0.30f * sin(wavePhase + phaseOffsets[i])
            } else {
                1f
            }
            val halfLen = (h * barHalfHeights[i] * scale).coerceAtLeast(1f)
            val x = w * barPositions[i]
            canvas.drawLine(x, cy - halfLen, x, cy + halfLen, barPaint)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimatorState()
    }

    override fun onDetachedFromWindow() {
        stopAnimator()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimatorState()
    }

    private fun updateAnimatorState() {
        if (isAnimated && isAttachedToWindow && visibility == VISIBLE) {
            if (animator?.isRunning == true) return
            animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
                duration = 1100L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { anim ->
                    wavePhase = anim.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            stopAnimator()
        }
    }

    private fun stopAnimator() {
        animator?.cancel()
        animator = null
    }
}
