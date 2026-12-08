package com.soundiff.app.ui.presets

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.soundiff.app.data.ListeningContext

/** Phiên bản riêng cho kho lưu; không sửa Models.kt dùng chung của nhóm. */
internal object PresetCodec {
    private val gson = GsonBuilder().serializeNulls().create()

    fun encode(presets: List<SavedPreset>): String {
        presets.forEach { it.validate() }
        require(presets.map { it.id }.distinct().size == presets.size)
        return JsonObject().apply {
            addProperty("version", 1)
            add("presets", gson.toJsonTree(presets))
        }.toString()
    }

    fun decode(json: String): List<SavedPreset> {
        val root = JsonParser.parseString(json).asJsonObject
        require(root["version"].asInt == 1)
        val presets = root["presets"].asJsonArray.map { element ->
            // Gson có thể bỏ qua constructor Kotlin, nên kiểm tra đủ trường trước khi đọc.
            val entry = element.asJsonObject
            requireFields(entry, "id", "name", "createdAt", "settings")
            val settings = entry["settings"].asJsonObject
            requireFields(settings, "context", "eqEnabled", "isProMode", "basicOffsets",
                "proOffsets", "bassBoostPercent", "virtualizerPercent")
            require(settings.has("headphone"))
            ListeningContext.valueOf(settings["context"].asString)
            require(settings["eqEnabled"].asJsonPrimitive.isBoolean)
            require(settings["isProMode"].asJsonPrimitive.isBoolean)
            gson.fromJson(entry, SavedPreset::class.java).also { it.validate() }
        }
        require(presets.map { it.id }.distinct().size == presets.size)
        return presets
    }

    private fun requireFields(json: JsonObject, vararg fields: String) {
        require(fields.all { json.has(it) && !json[it].isJsonNull })
    }
}
