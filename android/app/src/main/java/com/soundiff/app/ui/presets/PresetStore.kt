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

    fun codes(): VaultCodes {
        val own = preferences.getString("own_sync_code", null) ?: CloudCodes.sync().also {
            check(preferences.edit().putString("own_sync_code", it).commit())
        }
        return VaultCodes(own, preferences.getString("active_sync_code", own) ?: own)
    }

    fun bindOwner(uid: String): VaultCodes {
        val previous = codes()
        val previousUid = preferences.getString("owner_uid", null)
        // UID ẩn danh đổi sau khi xóa dữ liệu/cài lại: tạo kho mới, không nhận quyền kho cũ.
        val own = if (previousUid != null && previousUid != uid) CloudCodes.sync() else previous.own
        val active = if (previous.active == previous.own) own else previous.active
        check(preferences.edit().putString("owner_uid", uid).putString("own_sync_code", own)
            .putString("active_sync_code", active).commit())
        return VaultCodes(own, active)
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
}
