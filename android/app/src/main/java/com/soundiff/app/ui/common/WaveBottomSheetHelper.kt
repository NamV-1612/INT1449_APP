package com.soundiff.app.ui.common

import android.content.Context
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
import com.soundiff.app.R

/**
 * Chuẩn hóa toàn bộ Modal / Popup thành Bottom Sheet neo đáy với mũ sóng uốn lượn 34dp
 * (bg_wave_cap_card) đồng bộ theo đặc tả Soft Stone Studio.
 */
object WaveBottomSheetHelper {

    fun wrapWithWaveCap(
        context: Context,
        body: View,
        sheetBgColorRes: Int = R.color.studio_card,
        capDrawableRes: Int = R.drawable.bg_wave_cap_card
    ): View {
        val density = context.resources.displayMetrics.density
        val waveHeightPx = (34f * density).toInt()
        val overlapPx = (-1f * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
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

        val bodyContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = overlapPx
            }
            setBackgroundColor(ContextCompat.getColor(context, sheetBgColorRes))
            addView(body)
        }

        root.addView(waveCap)
        root.addView(bodyContainer)
        return root
    }

    fun createDialog(
        context: Context,
        body: View,
        maxHeightFraction: Float? = null
    ): BottomSheetDialog {
        val dialog = BottomSheetDialog(context, R.style.Theme_Soundiff_WaveBottomSheet)
        val wrapped = wrapWithWaveCap(context, body)
        if (maxHeightFraction != null) {
            val screenH = context.resources.displayMetrics.heightPixels
            wrapped.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (screenH * maxHeightFraction).toInt()
            )
        }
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
        return dialog
    }

    fun showConfirmWaveDialog(
        context: Context,
        title: String,
        message: String,
        positiveLabel: String,
        negativeLabel: String,
        isDestructive: Boolean = false,
        onConfirm: () -> Unit
    ): BottomSheetDialog {
        val body = LayoutInflater.from(context).inflate(R.layout.dialog_wave_confirm, null, false)
        body.findViewById<TextView>(R.id.waveConfirmTitle).text = title
        body.findViewById<TextView>(R.id.waveConfirmMessage).text = message

        val btnCancel = body.findViewById<MaterialButton>(R.id.waveConfirmCancel)
        val btnConfirm = body.findViewById<MaterialButton>(R.id.waveConfirmPositive)

        btnCancel.text = negativeLabel
        btnConfirm.text = positiveLabel
        val confirmBg = ContextCompat.getColor(
            context,
            if (isDestructive) R.color.studio_slate else R.color.studio_accent
        )
        btnConfirm.setBackgroundColor(confirmBg)

        val dialog = createDialog(context, body)
        btnCancel.setOnClickListener { dialog.dismiss() }
        btnConfirm.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }
        dialog.show()
        return dialog
    }
}
