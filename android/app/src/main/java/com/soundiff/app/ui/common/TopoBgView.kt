package com.soundiff.app.ui.common

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.soundiff.app.R
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight animated acoustic sine-contour background behind MainActivity ViewPager2.
 * Non-interactive so all touch gestures pass straight through to child tabs.
 */
class TopoBgView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private data class WaveLayer(
        val yFraction: Float,
        val ampDp: Float,
        val cycles: Int,
        val phase: Float,
        val harmonicDp: Float,
        val strokeDp: Float,
        val dashed: Boolean,
        val directionAndCyclesPerLoop: Int,
        val path: Path = Path()
    )

    private val density = resources.displayMetrics.density
    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dashedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        pathEffect = DashPathEffect(floatArrayOf(5f * density, 5f * density), 0f)
    }

    private val layers = listOf(
        WaveLayer(0.140f, 16f, 1, 0.2f, 4f, 1.35f, dashed = false, directionAndCyclesPerLoop = -2),
        WaveLayer(0.185f, 22f, 1, 1.0f, 5f, 1.05f, dashed = false, directionAndCyclesPerLoop = -2),
        WaveLayer(0.235f, 14f, 2, 0.5f, 3f, 0.85f, dashed = false, directionAndCyclesPerLoop = -2),
        WaveLayer(0.378f, 18f, 1, 2.0f, 4f, 0.95f, dashed = true, directionAndCyclesPerLoop = 1),
        WaveLayer(0.440f, 13f, 2, 0.8f, 3f, 1.15f, dashed = false, directionAndCyclesPerLoop = 1),
        WaveLayer(0.622f, 20f, 1, 0.4f, 5f, 1.25f, dashed = false, directionAndCyclesPerLoop = -1),
        WaveLayer(0.680f, 24f, 1, 1.4f, 6f, 0.95f, dashed = false, directionAndCyclesPerLoop = -1),
        WaveLayer(0.785f, 16f, 2, 0.2f, 4f, 1.10f, dashed = false, directionAndCyclesPerLoop = -1),
        WaveLayer(0.840f, 20f, 1, 2.2f, 5f, 0.90f, dashed = false, directionAndCyclesPerLoop = -1),
        WaveLayer(0.912f, 14f, 2, 1.1f, 3f, 0.85f, dashed = true, directionAndCyclesPerLoop = -1)
    )

    private var phaseProgress = 0f
    private var animator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        val strokeColor = ContextCompat.getColor(context, R.color.studio_topo_stroke)
        val baseAlpha = Color.alpha(strokeColor)
        val r = Color.red(strokeColor)
        val g = Color.green(strokeColor)
        val b = Color.blue(strokeColor)
        val edgeColor = Color.argb((baseAlpha * 0.35f).toInt().coerceIn(0, 255), r, g, b)

        val shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(edgeColor, strokeColor, strokeColor, edgeColor),
            floatArrayOf(0f, 0.22f, 0.78f, 1f),
            Shader.TileMode.CLAMP
        )
        solidPaint.shader = shader
        dashedPaint.shader = shader

        val steps = 80
        val totalSpan = w * 2f
        val dx = totalSpan / steps
        layers.forEach { layer ->
            layer.path.reset()
            val yBase = h * layer.yFraction
            val ampPx = layer.ampDp * density
            val harmPx = layer.harmonicDp * density
            for (i in 0..steps) {
                val x = i * dx
                val rad = ((2.0 * PI * layer.cycles * x) / w) + layer.phase
                val y = yBase +
                    (ampPx * sin(rad)).toFloat() +
                    (harmPx * sin(rad * 2.0 + 0.7)).toFloat()
                if (i == 0) layer.path.moveTo(x, y) else layer.path.lineTo(x, y)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        if (w <= 0f || height <= 0) return

        for (layer in layers) {
            val paint = if (layer.dashed) dashedPaint else solidPaint
            paint.strokeWidth = (layer.strokeDp + 0.25f) * density
            val rawShift = (phaseProgress * layer.directionAndCyclesPerLoop * w) % w
            val translateX = if (rawShift > 0f) rawShift - w else rawShift
            canvas.save()
            canvas.translate(translateX, 0f)
            canvas.drawPath(layer.path, paint)
            canvas.restore()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateAnimationState()
    }

    override fun onDetachedFromWindow() {
        stopAnimator()
        super.onDetachedFromWindow()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimationState()
    }

    private fun updateAnimationState() {
        if (isAttachedToWindow && visibility == VISIBLE) {
            startAnimator()
        } else {
            stopAnimator()
        }
    }

    private fun startAnimator() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = LOOP_DURATION_MS
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                phaseProgress = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopAnimator() {
        animator?.cancel()
        animator = null
    }

    private companion object {
        private const val LOOP_DURATION_MS = 18_000L
    }
}
