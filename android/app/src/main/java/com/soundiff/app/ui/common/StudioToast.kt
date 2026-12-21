package com.soundiff.app.ui.common

import android.content.Context
import android.content.ContextWrapper
import android.widget.Toast
import androidx.annotation.StringRes
import com.soundiff.app.MainActivity

/**
 * Hiển thị thông báo dạng pill tối giản chuẩn HTML mockup (không hiện popup Toast mặc định của hệ thống).
 */
object StudioToast {

    private tailrec fun Context.findMainActivity(): MainActivity? = when (this) {
        is MainActivity -> this
        is ContextWrapper -> baseContext.findMainActivity()
        else -> null
    }

    fun show(context: Context, message: CharSequence) {
        val main = context.findMainActivity()
        if (main != null) {
            main.showStudioToast(message)
        } else {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun show(context: Context, @StringRes resId: Int) {
        show(context, context.getString(resId))
    }
}
