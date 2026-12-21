package com.soundiff.app.ui.common

import android.content.Context
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.util.AttributeSet
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.soundiff.app.R
import java.util.concurrent.ConcurrentHashMap

/**
 * Ràng buộc trực tiếp các file font tĩnh (.ttf) đóng gói trong app vào mọi TextView/Button/EditText,
 * tránh tình trạng ROM OEM (MIUI/HyperOS, ColorOS, OneUI...) ghi đè font hệ thống hoặc tô đậm giả (faux-bold).
 */
object SoundiffFonts {

    private val cache = ConcurrentHashMap<Int, Typeface>()

    fun getTypeface(context: Context, @FontRes fontRes: Int): Typeface? {
        cache[fontRes]?.let { return it }
        val loaded = runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull() ?: return null
        cache[fontRes] = loaded
        return loaded
    }

    fun applyFromAttributes(view: TextView, context: Context, attrs: AttributeSet?) {
        if (view.isInEditMode) return

        var directXmlFontRes = 0
        var taFontRes = 0
        var textStyle = 0
        var textAppearanceRes = 0

        if (attrs != null) {
            val androidNs = "http://schemas.android.com/apk/res/android"
            val appNs = "http://schemas.android.com/apk/res-auto"
            val directAndroid = attrs.getAttributeResourceValue(androidNs, "fontFamily", 0)
            val directApp = attrs.getAttributeResourceValue(appNs, "fontFamily", 0)
            directXmlFontRes = if (directAndroid != 0) directAndroid else directApp

            val viewAttrs = intArrayOf(
                android.R.attr.textAppearance,
                android.R.attr.fontFamily,
                androidx.appcompat.R.attr.fontFamily,
                android.R.attr.textStyle
            ).apply { sort() }

            val ta = context.obtainStyledAttributes(attrs, viewAttrs)
            try {
                for (i in 0 until ta.indexCount) {
                    val attrIndex = ta.getIndex(i)
                    when (viewAttrs[attrIndex]) {
                        android.R.attr.textAppearance -> textAppearanceRes = ta.getResourceId(attrIndex, 0)
                        android.R.attr.fontFamily,
                        androidx.appcompat.R.attr.fontFamily -> {
                            val id = ta.getResourceId(attrIndex, 0)
                            if (id != 0) taFontRes = id
                        }
                        android.R.attr.textStyle -> textStyle = ta.getInt(attrIndex, 0)
                    }
                }
            } finally {
                ta.recycle()
            }
        }

        var appearanceFontRes = 0
        if (textAppearanceRes != 0) {
            val appAttrs = intArrayOf(
                android.R.attr.fontFamily,
                androidx.appcompat.R.attr.fontFamily,
                android.R.attr.textStyle
            ).apply { sort() }

            val ta = context.obtainStyledAttributes(textAppearanceRes, appAttrs)
            try {
                for (i in 0 until ta.indexCount) {
                    val attrIndex = ta.getIndex(i)
                    when (appAttrs[attrIndex]) {
                        android.R.attr.fontFamily,
                        androidx.appcompat.R.attr.fontFamily -> {
                            if (appearanceFontRes == 0) {
                                val id = ta.getResourceId(attrIndex, 0)
                                if (id != 0) appearanceFontRes = id
                            }
                        }
                        android.R.attr.textStyle -> {
                            if (textStyle == 0) textStyle = ta.getInt(attrIndex, 0)
                        }
                    }
                }
            } finally {
                ta.recycle()
            }
        }

        val fontRes = when {
            directXmlFontRes != 0 -> directXmlFontRes
            appearanceFontRes != 0 -> appearanceFontRes
            else -> taFontRes
        }

        val isBold = (textStyle and Typeface.BOLD) != 0
        val isItalic = (textStyle and Typeface.ITALIC) != 0
        val defaultWeightRes = when {
            view is MaterialButton && !isBold -> R.font.space_grotesk_semibold
            view is Chip && !isBold -> R.font.space_grotesk_semibold
            else -> R.font.space_grotesk_medium
        }

        val resolvedFontRes = resolveStaticFontRes(fontRes, isBold, defaultWeightRes)
        val typeface = getTypeface(context, resolvedFontRes) ?: return
        // Always clear faux-bold / synthetic skew inherited from system TextView XML textStyle="bold"
        view.paint.isFakeBoldText = false
        view.setTypeface(typeface, if (isItalic) Typeface.ITALIC else Typeface.NORMAL)
        view.paint.isFakeBoldText = false
    }

    @FontRes
    private fun resolveStaticFontRes(
        @FontRes declaredFontRes: Int,
        isBold: Boolean,
        @FontRes defaultWeightRes: Int
    ): Int = when (declaredFontRes) {
        R.font.space_grotesk_bold,
        R.font.jetbrains_mono_bold,
        R.font.inter_bold -> R.font.space_grotesk_bold

        R.font.space_grotesk_semibold,
        R.font.jetbrains_mono_semibold,
        R.font.inter_semibold -> if (isBold) R.font.space_grotesk_bold else R.font.space_grotesk_semibold

        R.font.space_grotesk_medium,
        R.font.jetbrains_mono_medium,
        R.font.inter_medium,
        R.font.inter_regular -> if (isBold) R.font.space_grotesk_bold else R.font.space_grotesk_medium

        R.font.space_grotesk,
        R.font.jetbrains_mono,
        R.font.inter -> if (isBold) R.font.space_grotesk_bold else defaultWeightRes

        else -> if (isBold) R.font.space_grotesk_bold else defaultWeightRes
    }

    fun formatDbWithUnit(
        context: Context,
        db: Float,
        @ColorInt unitColor: Int,
        unitSizeSp: Int = 11
    ): CharSequence {
        val numberPart = String.format("%+.1f", db)
        val unitPart = " dB"
        val builder = SpannableStringBuilder(numberPart).append(unitPart)
        val start = numberPart.length
        val end = builder.length
        builder.setSpan(ForegroundColorSpan(unitColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        builder.setSpan(AbsoluteSizeSpan(unitSizeSp, true), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        getTypeface(context, R.font.space_grotesk_semibold)?.let { unitTf ->
            builder.setSpan(StaticTypefaceSpan(unitTf), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return builder
    }

    private class StaticTypefaceSpan(private val typeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(tp: TextPaint) {
            tp.typeface = typeface
        }

        override fun updateMeasureState(textPaint: TextPaint) {
            textPaint.typeface = typeface
        }
    }
}
