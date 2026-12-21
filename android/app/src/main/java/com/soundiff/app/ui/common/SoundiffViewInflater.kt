package com.soundiff.app.ui.common

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.appcompat.widget.AppCompatAutoCompleteTextView
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatEditText
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.AppCompatTextView
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.theme.MaterialComponentsViewInflater

/**
 * Custom ViewInflater khai báo qua `viewInflaterClass` trong `Theme.Soundiff` để gắn cứng
 * font `Inter` / `Space Grotesk` / `JetBrains Mono` của app cho mọi control khi inflate XML.
 */
class SoundiffViewInflater : MaterialComponentsViewInflater() {

    override fun createTextView(context: Context, attrs: AttributeSet?): AppCompatTextView {
        return super.createTextView(context, attrs).also {
            SoundiffFonts.applyFromAttributes(it, context, attrs)
        }
    }

    override fun createButton(context: Context, attrs: AttributeSet): AppCompatButton {
        return super.createButton(context, attrs).also {
            SoundiffFonts.applyFromAttributes(it, context, attrs)
        }
    }

    override fun createEditText(context: Context, attrs: AttributeSet?): AppCompatEditText {
        return super.createEditText(context, attrs).also {
            SoundiffFonts.applyFromAttributes(it, context, attrs)
        }
    }

    override fun createAutoCompleteTextView(
        context: Context,
        attrs: AttributeSet?
    ): AppCompatAutoCompleteTextView {
        return super.createAutoCompleteTextView(context, attrs).also {
            SoundiffFonts.applyFromAttributes(it, context, attrs)
        }
    }

    override fun createCheckBox(context: Context, attrs: AttributeSet?): AppCompatCheckBox {
        return super.createCheckBox(context, attrs).also {
            SoundiffFonts.applyFromAttributes(it, context, attrs)
        }
    }

    override fun createRadioButton(context: Context, attrs: AttributeSet?): AppCompatRadioButton {
        return super.createRadioButton(context, attrs).also {
            SoundiffFonts.applyFromAttributes(it, context, attrs)
        }
    }

    override fun createView(context: Context, name: String, attrs: AttributeSet): View? {
        return when (name) {
            "com.google.android.material.button.MaterialButton" -> MaterialButton(context, attrs).also {
                SoundiffFonts.applyFromAttributes(it, context, attrs)
            }
            "com.google.android.material.chip.Chip" -> Chip(context, attrs).also {
                SoundiffFonts.applyFromAttributes(it, context, attrs)
            }
            "androidx.appcompat.widget.SwitchCompat" -> SwitchCompat(context, attrs).also {
                SoundiffFonts.applyFromAttributes(it, context, attrs)
            }
            else -> super.createView(context, name, attrs)
        }
    }
}
