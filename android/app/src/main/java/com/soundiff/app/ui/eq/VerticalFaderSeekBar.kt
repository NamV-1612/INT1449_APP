package com.soundiff.app.ui.eq

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import androidx.appcompat.widget.AppCompatSeekBar
import androidx.core.content.ContextCompat
import com.soundiff.app.R
import kotlin.math.roundToInt

/**
 * Thanh fader doc cho che do Nang cao (5 dai tan Tab 2):
 * Ve truc tiep va tinh cam ung 1:1 theo truc doc (khong dung xoay -90 do cua AbsSeekBar)
 * de tranh loi getWidth() kep gia tri va loi thumb tut day khi bat Pro mode.
 */
class VerticalFaderSeekBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = android.R.attr.seekBarStyle
) : AppCompatSeekBar(context, attrs, defStyleAttr) {

    private var listenerProxy: OnSeekBarChangeListener? = null
    private val density = resources.displayMetrics.density
    private val trackHalfWidthPx = 3f * density
    private val thumbRadiusPx = 10f * density
    private val strokeWidthPx = 2.5f * density
    private val verticalPaddingPx = 12f * density

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val thumbStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = strokeWidthPx
    }
    private val trackRect = RectF()
    private val progressRect = RectF()

    init {
        background = null
    }

    override fun setOnSeekBarChangeListener(l: OnSeekBarChangeListener?) {
        super.setOnSeekBarChangeListener(l)
        listenerProxy = l
    }

    override fun setProgress(progress: Int) {
        super.setProgress(progress)
        invalidate()
    }

    override fun setProgress(progress: Int, animate: Boolean) {
        super.setProgress(progress, animate)
        invalidate()
    }

    @Synchronized
    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val topY = verticalPaddingPx.coerceAtMost(h * 0.2f)
        val bottomY = (h - verticalPaddingPx).coerceAtLeast(topY + 1f)
        val cx = w * 0.5f

        trackPaint.color = ContextCompat.getColor(context, R.color.studio_track)
        progressPaint.color = ContextCompat.getColor(context, R.color.studio_accent)
        thumbFillPaint.color = ContextCompat.getColor(context, R.color.white)
        thumbStrokePaint.color = ContextCompat.getColor(context, R.color.studio_accent)

        trackRect.set(cx - trackHalfWidthPx, topY, cx + trackHalfWidthPx, bottomY)
        canvas.drawRoundRect(trackRect, trackHalfWidthPx, trackHalfWidthPx, trackPaint)

        val safeMax = max.coerceAtLeast(1)
        val fraction = (progress.toFloat() / safeMax.toFloat()).coerceIn(0f, 1f)
        val thumbY = bottomY - fraction * (bottomY - topY)

        if (bottomY - thumbY > 0.5f) {
            progressRect.set(cx - trackHalfWidthPx, thumbY, cx + trackHalfWidthPx, bottomY)
            canvas.drawRoundRect(progressRect, trackHalfWidthPx, trackHalfWidthPx, progressPaint)
        }

        val effectiveRadius = (thumbRadiusPx - strokeWidthPx * 0.5f).coerceAtLeast(4f)
        canvas.drawCircle(cx, thumbY, effectiveRadius, thumbFillPaint)
        canvas.drawCircle(cx, thumbY, effectiveRadius, thumbStrokePaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                isPressed = true
                listenerProxy?.onStartTrackingTouch(this)
                updateProgressFromY(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                updateProgressFromY(event.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                updateProgressFromY(event.y)
                isPressed = false
                parent?.requestDisallowInterceptTouchEvent(false)
                listenerProxy?.onStopTrackingTouch(this)
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                parent?.requestDisallowInterceptTouchEvent(false)
                listenerProxy?.onStopTrackingTouch(this)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun updateProgressFromY(touchY: Float) {
        val h = height.toFloat()
        if (h <= 0f) return
        val topY = verticalPaddingPx.coerceAtMost(h * 0.2f)
        val bottomY = (h - verticalPaddingPx).coerceAtLeast(topY + 1f)
        val fraction = ((bottomY - touchY) / (bottomY - topY)).coerceIn(0f, 1f)
        val next = (fraction * max.coerceAtLeast(1)).roundToInt().coerceIn(0, max)
        if (next != progress) {
            super.setProgress(next)
            invalidate()
            listenerProxy?.onProgressChanged(this, next, true)
        }
    }
}
