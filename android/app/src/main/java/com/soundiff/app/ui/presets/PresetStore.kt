package com.soundiff.app.ui.presets

import android.content.Context

internal class PresetStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("tab3_preset_vault", Context.MODE_PRIVATE)

    // Chạy trên Dispatchers.IO. File lỗi phải được báo ra, không tự xóa hoặc ghi đè.
    fun load(): List<SavedPreset> {
        val json = preferences.getString("presets_v1", null) ?: return emptyList()
        return PresetCodec.decode(json)
    }

    fun save(presets: List<SavedPreset>) {
        val json = PresetCodec.encode(presets)
        check(preferences.edit().putString("presets_v1", json).commit()) {
            "Cannot write preset vault"
        }
    }
}
