package com.soundiff.app.ui.device

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import kotlin.math.abs

/**
 * Container cho thanh thu gọn Tab 1: cho phép chạm để mở hoặc vuốt lên mượt 1:1 từ bất kỳ điểm nào.
 */
class FinderPeekLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onDragStart: (() -> Unit)? = null
    var onDragDelta: ((deltaY: Float) -> Unit)? = null
    var onDragEnd: ((velocityY: Float) -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var dragStartY = 0f
    private var isDragging = false
    private var velocityTracker: VelocityTracker? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                isDragging = false
                recycleTracker()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!isDragging && dy < -touchSlop && abs(dy) > abs(dx) * 1.15f) {
                    beginDrag(ev.rawY)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) {
                    recycleTracker()
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (velocityTracker == null && ev.actionMasked != MotionEvent.ACTION_UP) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                isDragging = false
                return super.onTouchEvent(ev)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!isDragging && dy < -touchSlop && abs(dy) > abs(dx) * 1.15f) {
                    cancelChildPressState()
                    beginDrag(ev.rawY)
                }
                if (isDragging) {
                    onDragDelta?.invoke(ev.rawY - dragStartY)
                    return true
                }
                return super.onTouchEvent(ev)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    val vy = computeYVelocity()
                    isDragging = false
                    recycleTracker()
                    onDragEnd?.invoke(vy)
                    return true
                }
                recycleTracker()
                return super.onTouchEvent(ev)
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun beginDrag(anchorRawY: Float) {
        isDragging = true
        dragStartY = anchorRawY
        parent?.requestDisallowInterceptTouchEvent(true)
        onDragStart?.invoke()
    }

    private fun cancelChildPressState() {
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.onTouchEvent(cancel)
        cancel.recycle()
    }

    private fun computeYVelocity(): Float {
        val tracker = velocityTracker ?: return 0f
        tracker.computeCurrentVelocity(1000)
        return tracker.yVelocity
    }

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}

/**
 * Container cho Wave Finder Sheet Tab 1: cho phép vuốt xuống đóng từ bất kỳ vùng nào
 * (wave cap, header, thanh tìm kiếm, chip lọc, hoặc khi RecyclerView đã cuộn chạm đỉnh).
 */
class FinderSheetLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var scrollableChild: View? = null
    var onDragStart: (() -> Unit)? = null
    var onDragDelta: ((deltaY: Float) -> Unit)? = null
    var onDragEnd: ((velocityY: Float) -> Unit)? = null

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val hitRect = Rect()
    private var downX = 0f
    private var downY = 0f
    private var dragStartY = 0f
    private var isDragging = false
    private var startedInsideScrollChild = false
    private var velocityTracker: VelocityTracker? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                isDragging = false
                startedInsideScrollChild = isPointInScrollChild(ev.rawX, ev.rawY)
                recycleTracker()
                velocityTracker = VelocityTracker.obtain().apply { addMovement(ev) }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(ev)
                if (startedInsideScrollChild && scrollableChild?.canScrollVertically(-1) == true) {
                    // Re-anchor continuously while list is still scrolling up toward its top edge,
                    // so transitioning into sheet collapse has zero jump.
                    downX = ev.rawX
                    downY = ev.rawY
                    return false
                }
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!isDragging && dy > touchSlop && abs(dy) > abs(dx) * 1.15f) {
                    beginDrag(ev.rawY)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) {
                    recycleTracker()
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (velocityTracker == null && ev.actionMasked != MotionEvent.ACTION_UP) {
            velocityTracker = VelocityTracker.obtain()
        }
        velocityTracker?.addMovement(ev)

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                isDragging = false
                startedInsideScrollChild = isPointInScrollChild(ev.rawX, ev.rawY)
                super.onTouchEvent(ev)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (!isDragging && dy > touchSlop && abs(dy) > abs(dx) * 1.15f) {
                    cancelChildPressState()
                    beginDrag(ev.rawY)
                }
                if (isDragging) {
                    onDragDelta?.invoke(ev.rawY - dragStartY)
                    return true
                }
                return super.onTouchEvent(ev)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDragging) {
                    val vy = computeYVelocity()
                    isDragging = false
                    recycleTracker()
                    onDragEnd?.invoke(vy)
                    return true
                }
                recycleTracker()
                return super.onTouchEvent(ev)
            }
        }
        return super.onTouchEvent(ev)
    }

    private fun isPointInScrollChild(rawX: Float, rawY: Float): Boolean {
        val child = scrollableChild ?: return false
        if (child.visibility != VISIBLE) return false
        val loc = IntArray(2)
        child.getLocationOnScreen(loc)
        hitRect.set(loc[0], loc[1], loc[0] + child.width, loc[1] + child.height)
        return hitRect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun beginDrag(anchorRawY: Float) {
        isDragging = true
        dragStartY = anchorRawY
        parent?.requestDisallowInterceptTouchEvent(true)
        onDragStart?.invoke()
    }

    private fun cancelChildPressState() {
        val now = SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.onTouchEvent(cancel)
        cancel.recycle()
    }

    private fun computeYVelocity(): Float {
        val tracker = velocityTracker ?: return 0f
        tracker.computeCurrentVelocity(1000)
        return tracker.yVelocity
    }

    private fun recycleTracker() {
        velocityTracker?.recycle()
        velocityTracker = null
    }
}
