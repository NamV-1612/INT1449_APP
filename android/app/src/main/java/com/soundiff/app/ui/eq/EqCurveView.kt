package com.soundiff.app.ui.eq

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.soundiff.app.R
import com.soundiff.app.ui.common.StudioMotion
import kotlin.math.abs

/**
 * Soft Stone Studio 5-band cubic Bezier EQ curve monitor (60 / 230 / 910 / 3.6k / 14k Hz).
 * Mirrors the HTML demo monitor: warm copper bronze curve, translucent fill, dashed 0 dB hairline,
 * and automatic Light / Dark adaptation via Studio color tokens.
 */
class EqCurveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var bandsDb: FloatArray = floatArrayOf(3.5f, 3.5f, 1.5f, -1.0f, -1.0f)
    private var renderedBandsDb: FloatArray = floatArrayOf(3.5f, 3.5f, 1.5f, -1.0f, -1.0f)
    private var eqEnabled: Boolean = true
    private var highlightedIndices: Set<Int> = emptySet()
    private var audioLevel: Float = 0f
    private var curveAnimator: ValueAnimator? = null

    private val curvePath = Path()
    private val fillPath = Path()
    private val points = List(5) { PointF() }

    private val zeroLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.1f)
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(0.9f)
    }

    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.4f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val dotStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }

    private val monoTypeface = if (!isInEditMode) {
        runCatching { ResourcesCompat.getFont(context, R.font.space_grotesk_medium) }.getOrNull()
    } else {
        null
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(9.5f)
        textAlign = Paint.Align.CENTER
        typeface = monoTypeface
    }

    private val dbAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(8.5f)
        textAlign = Paint.Align.LEFT
        typeface = monoTypeface
    }

    fun setCurveData(bands5Db: FloatArray, enabled: Boolean, highlighted: Set<Int> = emptySet()) {
        val next = FloatArray(5) { idx ->
            bands5Db.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        val changed = !bandsDb.contentEquals(next) ||
            eqEnabled != enabled ||
            highlightedIndices != highlighted
        if (!changed) return

        val prevEffective = renderedBandsDb.copyOf()
        val nextEffective = FloatArray(5) { idx -> if (enabled) next[idx] else 0f }
        val maxDelta = (0 until 5).maxOf { abs(nextEffective[it] - prevEffective[it]) }
        val shouldAnimate = isAttachedToWindow && width > 0 && (eqEnabled != enabled || maxDelta > 0.9f)

        bandsDb = next
        eqEnabled = enabled
        highlightedIndices = highlighted

        curveAnimator?.cancel()
        if (shouldAnimate) {
            curveAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 200L
                interpolator = StudioMotion.EASE_OUT
                addUpdateListener { anim ->
                    val t = anim.animatedFraction
                    for (i in 0 until 5) {
                        renderedBandsDb[i] = prevEffective[i] + (nextEffective[i] - prevEffective[i]) * t
                    }
                    invalidate()
                }
                start()
            }
        } else {
            renderedBandsDb = nextEffective
            invalidate()
        }
    }

    override fun onDetachedFromWindow() {
        curveAnimator?.cancel()
        curveAnimator = null
        renderedBandsDb = FloatArray(5) { idx -> if (eqEnabled) bandsDb[idx] else 0f }
        super.onDetachedFromWindow()
    }

    fun setAudioLevel(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        if (kotlin.math.abs(clamped - audioLevel) > 0.03f) {
            audioLevel = clamped
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        val padLeft = dp(24f)
        val padRight = dp(14f)
        val padTop = dp(12f)
        val padBottom = dp(22f)

        val chartLeft = padLeft
        val chartRight = (width - padRight).coerceAtLeast(chartLeft + 10f)
        val chartTop = padTop
        val chartBottom = (height - padBottom).coerceAtLeast(chartTop + 10f)
        val chartWidth = chartRight - chartLeft
        val chartHeight = chartBottom - chartTop
        val zeroY = chartTop + chartHeight / 2f

        val studioAccent = ContextCompat.getColor(context, R.color.studio_accent)
        val mutedText = ContextCompat.getColor(context, R.color.studio_text_muted)
        val studioCard = ContextCompat.getColor(context, R.color.studio_card)
        val studioHairline = ContextCompat.getColor(context, R.color.studio_hairline)

        val activeAccent = if (eqEnabled) {
            studioAccent
        } else {
            Color.argb(140, Color.red(mutedText), Color.green(mutedText), Color.blue(mutedText))
        }

        gridPaint.color = studioHairline
        zeroLinePaint.color = Color.argb(95, Color.red(mutedText), Color.green(mutedText), Color.blue(mutedText))
        labelPaint.color = Color.argb(190, Color.red(mutedText), Color.green(mutedText), Color.blue(mutedText))
        dbAxisPaint.color = Color.argb(150, Color.red(mutedText), Color.green(mutedText), Color.blue(mutedText))

        // Dashed 0 dB center guide + top/bottom bounds
        canvas.drawLine(chartLeft, zeroY, chartRight, zeroY, zeroLinePaint)

        canvas.drawText("+12", dp(1f), chartTop + dp(4f), dbAxisPaint)
        canvas.drawText("0dB", dp(1f), zeroY + dp(3f), dbAxisPaint)
        canvas.drawText("-12", dp(1f), chartBottom + dp(2f), dbAxisPaint)

        for (i in 0 until 5) {
            val x = chartLeft + chartWidth * (i / 4f)
            val db = renderedBandsDb[i]
            val normalized = (12f - db) / 24f
            val y = chartTop + chartHeight * normalized
            points[i].set(x, y)

            canvas.drawLine(x, chartTop, x, chartBottom, gridPaint)
            canvas.drawText(FREQ_LABELS[i], x, height - dp(5f), labelPaint)
        }

        // Smooth cubic Bezier path with gentle soft taper at left/right edges
        val edgeStartX = chartLeft - dp(10f)
        val edgeEndX = chartRight + dp(10f)
        val edgeStartY = zeroY + (points[0].y - zeroY) * 0.45f
        val edgeEndY = zeroY + (points[4].y - zeroY) * 0.45f
        curvePath.reset()
        fillPath.reset()

        curvePath.moveTo(edgeStartX, edgeStartY)
        fillPath.moveTo(edgeStartX, chartBottom)
        fillPath.lineTo(edgeStartX, edgeStartY)

        val firstMidX = (edgeStartX + points[0].x) / 2f
        curvePath.cubicTo(firstMidX, edgeStartY, firstMidX, points[0].y, points[0].x, points[0].y)
        fillPath.cubicTo(firstMidX, edgeStartY, firstMidX, points[0].y, points[0].x, points[0].y)

        for (i in 0 until 4) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val midX = (p0.x + p1.x) / 2f
            curvePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            fillPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
        }

        val lastMidX = (points[4].x + edgeEndX) / 2f
        curvePath.cubicTo(lastMidX, points[4].y, lastMidX, edgeEndY, edgeEndX, edgeEndY)
        fillPath.cubicTo(lastMidX, points[4].y, lastMidX, edgeEndY, edgeEndX, edgeEndY)
        fillPath.lineTo(edgeEndX, chartBottom)
        fillPath.close()

        val fillTopAlpha = if (eqEnabled) (48 + (audioLevel * 38).toInt()).coerceIn(48, 96) else 16
        fillPaint.shader = LinearGradient(
            0f,
            chartTop,
            0f,
            chartBottom,
            Color.argb(fillTopAlpha, Color.red(activeAccent), Color.green(activeAccent), Color.blue(activeAccent)),
            Color.argb(6, Color.red(activeAccent), Color.green(activeAccent), Color.blue(activeAccent)),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        curvePaint.color = activeAccent
        curvePaint.strokeWidth = dp(if (eqEnabled) 2.3f + audioLevel * 0.9f else 1.8f)
        canvas.drawPath(curvePath, curvePaint)

        // Draw 5 tactile frequency dots matching HTML monitor
        for (i in 0 until 5) {
            val pt = points[i]
            val isHighlighted = eqEnabled && i in highlightedIndices
            val radius = dp(if (isHighlighted) 4.4f else 3.4f)
            if (isHighlighted) {
                dotPaint.color = Color.argb(56, Color.red(activeAccent), Color.green(activeAccent), Color.blue(activeAccent))
                canvas.drawCircle(pt.x, pt.y, dp(8f), dotPaint)
            }
            dotPaint.color = if (isHighlighted) activeAccent else studioCard
            dotStrokePaint.color = activeAccent
            canvas.drawCircle(pt.x, pt.y, radius, dotPaint)
            canvas.drawCircle(pt.x, pt.y, radius, dotStrokePaint)
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        private val FREQ_LABELS = arrayOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
    }
}
