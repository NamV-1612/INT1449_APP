package com.soundiff.app.ui.eq

import android.content.Context
import android.content.res.Configuration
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

/**
 * Custom View ve duong cong EQ 5 dai tan (60 / 230 / 910 / 3.6k / 14k Hz) bang Canvas.
 * Tu dong doi mau tuong phan cho Dark/Light mode va xep ve duong phang 0 dB khi tat sang ORIGINAL.
 */
class EqCurveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var bandsDb: FloatArray = floatArrayOf(3.5f, 3.5f, 1.5f, -1.0f, -1.0f)
    private var eqEnabled: Boolean = true
    private var highlightedIndices: Set<Int> = emptySet()
    private var audioLevel: Float = 0f

    private val curvePath = Path()
    private val fillPath = Path()
    private val points = List(5) { PointF() }

    private val isNightMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }

    private val zeroLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
        pathEffect = DashPathEffect(floatArrayOf(dp(5f), dp(4f)), 0f)
    }

    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.8f)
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

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(10.5f)
        textAlign = Paint.Align.CENTER
    }

    private val dbAxisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(9.5f)
        textAlign = Paint.Align.LEFT
    }

    fun setCurveData(bands5Db: FloatArray, enabled: Boolean, highlighted: Set<Int> = emptySet()) {
        val next = FloatArray(5) { idx ->
            bands5Db.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        val changed = !bandsDb.contentEquals(next) ||
            eqEnabled != enabled ||
            highlightedIndices != highlighted
        if (!changed) return

        bandsDb = next
        eqEnabled = enabled
        highlightedIndices = highlighted
        invalidate()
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

        val padLeft = dp(28f)
        val padRight = dp(16f)
        val padTop = dp(14f)
        val padBottom = dp(24f)

        val chartLeft = padLeft
        val chartRight = (width - padRight).coerceAtLeast(chartLeft + 10f)
        val chartTop = padTop
        val chartBottom = (height - padBottom).coerceAtLeast(chartTop + 10f)
        val chartWidth = chartRight - chartLeft
        val chartHeight = chartBottom - chartTop
        val zeroY = chartTop + chartHeight / 2f

        val night = isNightMode
        val accentColor = if (eqEnabled) {
            if (night) Color.parseColor("#2DD4BF") else Color.parseColor("#0F766E")
        } else {
            if (night) Color.parseColor("#64748B") else Color.parseColor("#94A3B8")
        }
        val gridColor = if (night) Color.argb(38, 255, 255, 255) else Color.argb(28, 15, 23, 42)
        val textColor = if (night) Color.argb(170, 226, 232, 240) else Color.argb(170, 51, 65, 85)

        gridPaint.color = gridColor
        zeroLinePaint.color = if (night) Color.argb(95, 226, 232, 240) else Color.argb(90, 51, 65, 85)
        labelPaint.color = textColor
        dbAxisPaint.color = textColor

        // Luoi ngang +12 / 0 / -12 dB
        canvas.drawLine(chartLeft, chartTop, chartRight, chartTop, gridPaint)
        canvas.drawLine(chartLeft, zeroY, chartRight, zeroY, zeroLinePaint)
        canvas.drawLine(chartLeft, chartBottom, chartRight, chartBottom, gridPaint)

        canvas.drawText("+12", dp(2f), chartTop + dp(4f), dbAxisPaint)
        canvas.drawText("0dB", dp(2f), zeroY + dp(3.5f), dbAxisPaint)
        canvas.drawText("-12", dp(2f), chartBottom + dp(2f), dbAxisPaint)

        // Tinh toa do 5 diem tren duong cong
        for (i in 0 until 5) {
            val x = chartLeft + chartWidth * (i / 4f)
            val db = if (eqEnabled) bandsDb[i] else 0f
            val normalized = (12f - db) / 24f
            val y = chartTop + chartHeight * normalized
            points[i].set(x, y)

            // Vach doc mo + nhan tan so ben duoi
            canvas.drawLine(x, chartTop, x, chartBottom, gridPaint)
            canvas.drawText(FREQ_LABELS[i], x, height - dp(6f), labelPaint)
        }

        // Ve duong cong muot bang Cubic Bezier (Catmull-style smooth handles)
        curvePath.reset()
        fillPath.reset()
        curvePath.moveTo(points[0].x, points[0].y)
        fillPath.moveTo(points[0].x, zeroY)
        fillPath.lineTo(points[0].x, points[0].y)

        for (i in 0 until 4) {
            val p0 = points[i]
            val p1 = points[i + 1]
            val midX = (p0.x + p1.x) / 2f
            curvePath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            fillPath.cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
        }
        fillPath.lineTo(points[4].x, zeroY)
        fillPath.close()

        val fillTopAlpha = if (eqEnabled) (52 + (audioLevel * 45).toInt()).coerceIn(52, 110) else 18
        fillPaint.shader = LinearGradient(
            0f,
            chartTop,
            0f,
            chartBottom,
            Color.argb(fillTopAlpha, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
            Color.argb(8, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(fillPath, fillPaint)

        curvePaint.color = accentColor
        curvePaint.strokeWidth = dp(if (eqEnabled) 2.8f + audioLevel * 1.1f else 2f)
        canvas.drawPath(curvePath, curvePaint)

        // Ve 5 nut diem tan so
        dotStrokePaint.color = if (night) Color.parseColor("#0F172A") else Color.WHITE
        for (i in 0 until 5) {
            val pt = points[i]
            val isHighlighted = eqEnabled && i in highlightedIndices
            val radius = dp(if (isHighlighted) 5.8f else 4.2f)
            if (isHighlighted) {
                dotPaint.color = Color.argb(65, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
                canvas.drawCircle(pt.x, pt.y, dp(9.5f), dotPaint)
            }
            dotPaint.color = accentColor
            canvas.drawCircle(pt.x, pt.y, radius, dotPaint)
            canvas.drawCircle(pt.x, pt.y, radius, dotStrokePaint)
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        private val FREQ_LABELS = arrayOf("60", "230", "910", "3.6k", "14k")
    }
}
