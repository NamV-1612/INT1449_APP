package com.soundiff.app.ui.presets

import android.content.Context

internal data class VaultCodes(val own: String, val active: String)

internal class PresetStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("tab3_preset_vault", Context.MODE_PRIVATE)

    // Chạy trên Dispatchers.IO. File lỗi được giữ nguyên, không tự xóa/ghi đè.
    fun load(): List<SavedPreset> {
        val json = preferences.getString("presets_v1", null) ?: return emptyList()
        return PresetCodec.decode(json)
    }

    fun save(presets: List<SavedPreset>) {
        check(preferences.edit().putString("presets_v1", PresetCodec.encode(presets)).commit())
    }

    fun codes(defaultOwnCode: String): VaultCodes {
        val storedOwn = preferences.getString("own_sync_code", null)
        // Quy chuẩn một mã SND- theo máy; nâng cấp luôn mã ANON- cũ nếu có từ bản trước.
        val own = if (storedOwn == null || storedOwn.startsWith("ANON-")) {
            check(
                preferences.edit()
                    .putString("own_sync_code", defaultOwnCode)
                    .putString("active_sync_code", defaultOwnCode)
                    .commit()
            )
            defaultOwnCode
        } else {
            storedOwn
        }
        val active = preferences.getString("active_sync_code", own)
            ?.takeUnless { it.startsWith("ANON-") }
            ?: own
        return VaultCodes(own, active)
    }

    fun bindOwner(uid: String, defaultOwnCode: String): VaultCodes {
        val current = codes(defaultOwnCode)
        check(
            preferences.edit()
                .putString("owner_uid", uid)
                .putString("own_sync_code", current.own)
                .putString("active_sync_code", current.active)
                .commit()
        )
        return current
    }

    fun setOwnCode(code: String) {
        require(CloudCodes.isSync(code))
        // Ghi hai khóa cùng một lần để lần mở app sau trở về đúng mã cá nhân mới.
        check(preferences.edit().putString("own_sync_code", code)
            .putString("active_sync_code", code).commit())
    }
    fun setActiveCode(code: String) {
        require(CloudCodes.isSync(code))
        check(preferences.edit().putString("active_sync_code", code).commit())
    }

    fun loadAppliedId(): String? =
        preferences.getString("applied_preset_id", null)?.takeIf { it.isNotBlank() }

    fun saveAppliedId(id: String?) {
        preferences.edit().apply {
            if (id.isNullOrBlank()) remove("applied_preset_id")
            else putString("applied_preset_id", id)
        }.apply()
    }
}
