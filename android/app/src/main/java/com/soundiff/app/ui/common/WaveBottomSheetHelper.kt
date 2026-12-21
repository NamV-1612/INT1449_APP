package com.soundiff.app.ui.common

import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.soundiff.app.MainActivity
import com.soundiff.app.R

/**
 * Tay cầm thống nhất cho mọi Wave Modal Sheet hiển thị trong MainActivity (hoặc fallback Dialog).
 */
class WaveModalHandle internal constructor(
    private val isShowingProvider: () -> Boolean,
    private val dismissAction: () -> Unit
) {
    val isShowing: Boolean get() = isShowingProvider()
    fun dismiss() = dismissAction()
}

/**
 * Chuẩn hóa toàn bộ Modal / Popup thành Bottom Sheet neo đáy với mũ sóng uốn lượn 34dp
 * (bg_wave_cap_card) gắn trực tiếp vào `MainActivity.globalModalHost`:
 * - KHÔNG tạo cửa sổ Dialog tách biệt -> KHÔNG làm tối thanh thông báo / pin hệ thống.
 * - Blur đồng bộ nền (gồm cả TopoBgView + TopBar + ViewPager2 + BottomDock) và gỡ blur tuyệt đối khi đóng.
 */
object WaveBottomSheetHelper {

    fun wrapWithWaveCap(
        context: Context,
        body: View,
        sheetBgColorRes: Int = R.color.studio_card,
        capDrawableRes: Int = R.drawable.bg_wave_cap_card,
        fillHeight: Boolean = false
    ): View {
        val density = context.resources.displayMetrics.density
        val waveHeightPx = (34f * density).toInt()
        val overlapPx = (-1f * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                if (fillHeight) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clipChildren = false
            clipToPadding = false
        }

        val waveCap = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                waveHeightPx
            )
            scaleType = ImageView.ScaleType.FIT_XY
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setImageResource(capDrawableRes)
        }

        val containerParams = if (fillHeight) {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        } else {
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }.apply {
            topMargin = overlapPx
        }

        val bodyContainer = FrameLayout(context).apply {
            layoutParams = containerParams
            setBackgroundColor(ContextCompat.getColor(context, sheetBgColorRes))
            addView(
                body,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    if (fillHeight) ViewGroup.LayoutParams.MATCH_PARENT else ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        root.addView(waveCap)
        root.addView(bodyContainer)
        return root
    }

    private tailrec fun Context.findMainActivity(): MainActivity? = when (this) {
        is MainActivity -> this
        is ContextWrapper -> baseContext.findMainActivity()
        else -> null
    }

    fun showModal(
        context: Context,
        body: View,
        maxHeightFraction: Float? = null,
        cancelable: Boolean = true,
        onDismiss: (() -> Unit)? = null
    ): WaveModalHandle {
        val fillHeight = maxHeightFraction != null
        val wrapped = wrapWithWaveCap(context, body, fillHeight = fillHeight)
        val hostActivity = context.findMainActivity()

        if (hostActivity != null) {
            val modalId = hostActivity.showWaveModal(
                content = wrapped,
                maxHeightFraction = maxHeightFraction,
                cancelable = cancelable,
                onDismiss = onDismiss
            )
            return WaveModalHandle(
                isShowingProvider = { hostActivity.isWaveModalShowing(modalId) },
                dismissAction = { hostActivity.dismissWaveModal(modalId) }
            )
        }

        val dialog = BottomSheetDialog(context, R.style.Theme_Soundiff_WaveBottomSheet)
        if (maxHeightFraction != null) {
            val screenH = context.resources.displayMetrics.heightPixels
            wrapped.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * maxHeightFraction).toInt()
            )
        }
        dialog.setCancelable(cancelable)
        dialog.setContentView(wrapped)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            if (sheet != null) {
                val behavior = BottomSheetBehavior.from(sheet)
                behavior.state = BottomSheetBehavior.STATE_EXPANDED
                behavior.skipCollapsed = true
                if (maxHeightFraction != null) {
                    val maxH = (context.resources.displayMetrics.heightPixels * maxHeightFraction).toInt()
                    sheet.layoutParams = sheet.layoutParams.apply { height = maxH }
                }
            }
        }
        if (onDismiss != null) {
            dialog.setOnDismissListener { onDismiss() }
        }
        dialog.show()
        return WaveModalHandle(
            isShowingProvider = { dialog.isShowing },
            dismissAction = { dialog.dismiss() }
        )
    }

    fun showConfirmWaveDialog(
        context: Context,
        title: String,
        message: String,
        positiveLabel: String,
        negativeLabel: String,
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ): WaveModalHandle {
        val body = LayoutInflater.from(context).inflate(R.layout.dialog_wave_confirm, null, false)
        body.findViewById<TextView>(R.id.waveConfirmTitle).text = title
        body.findViewById<TextView>(R.id.waveConfirmMessage).text = message

        val btnCancel = body.findViewById<MaterialButton>(R.id.waveConfirmCancel)
        val btnConfirm = body.findViewById<MaterialButton>(R.id.waveConfirmPositive)

        btnCancel.text = negativeLabel
        btnConfirm.text = positiveLabel
        val confirmBg = ContextCompat.getColor(
            context,
            if (isDestructive) R.color.studio_pill_active_bg else R.color.studio_accent
        )
        btnConfirm.backgroundTintList = ColorStateList.valueOf(confirmBg)

        val handle = showModal(context, body)
        btnCancel.setOnClickListener { handle.dismiss() }
        btnConfirm.setOnClickListener {
            handle.dismiss()
            onConfirm()
        }
        return handle
    }
}
