package com.soundiff.app.ui.presets

import com.soundiff.app.audio.EqUiState
import com.soundiff.app.data.EqPreset
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.ListeningContext
import java.util.UUID
import kotlin.math.abs

/** Lưu thông số người dùng, không lưu đường cong đã cộng Auto-EQ để tránh cộng hai lần. */
internal data class PresetSettings(
    val headphone: HeadphoneProfile?,
    val context: ListeningContext,
    val eqEnabled: Boolean,
    val isProMode: Boolean,
    val basicOffsets: List<Float>,
    val proOffsets: List<Float>,
    val bassBoostPercent: Int,
    val virtualizerPercent: Int
) {
    fun applyTo(state: EqUiState): EqUiState = state.copy(
        selectedHeadphone = headphone?.let { saved ->
            state.headphones.firstOrNull { it.id == saved.id } ?: saved
        },
        context = context,
        eqEnabled = eqEnabled,
        isProMode = isProMode,
        basicOffsets = basicOffsets.toFloatArray(),
        proOffsets = proOffsets.toFloatArray(),
        bassBoostPercent = bassBoostPercent,
        virtualizerPercent = virtualizerPercent,
        hasUserEditedCustomEq = true
    )

    fun matches(state: EqUiState): Boolean =
        headphone?.id == state.selectedHeadphone?.id &&
            context == state.context && eqEnabled == state.eqEnabled &&
            isProMode == state.isProMode &&
            approxEquals(basicOffsets, state.basicOffsets) &&
            approxEquals(proOffsets, state.proOffsets) &&
            bassBoostPercent == state.bassBoostPercent &&
            virtualizerPercent == state.virtualizerPercent

    private fun approxEquals(saved: List<Float>, active: FloatArray): Boolean {
        if (saved.size != active.size) return false
        for (i in saved.indices) {
            if (abs(saved[i] - active[i]) >= 0.05f) return false
        }
        return true
    }

    fun validate() {
        require(basicOffsets.size == 3 && proOffsets.size == 5)
        require((basicOffsets + proOffsets).all { it.isFinite() && it in -12f..12f })
        require(bassBoostPercent in 0..100 && virtualizerPercent in 0..100)
        headphone?.let {
            require(it.id.isNotBlank() && it.name.isNotBlank())
            require(it.type.isNotBlank() && it.measurementSource.isNotBlank())
            require(it.preampDb.isFinite())
            require(it.bands10.all { band ->
                band.freqHz.isFinite() && band.freqHz > 0 && band.gainDb.isFinite()
            })
        }
    }

    companion object {
        fun capture(state: EqUiState) = PresetSettings(
            headphone = state.selectedHeadphone?.let { it.copy(bands10 = it.bands10.toList()) },
            context = state.context,
            eqEnabled = state.eqEnabled,
            isProMode = state.isProMode,
            basicOffsets = state.basicOffsets.toList(),
            proOffsets = state.proOffsets.toList(),
            bassBoostPercent = state.bassBoostPercent,
            virtualizerPercent = state.virtualizerPercent
        ).also { it.validate() }
    }
}

internal data class SavedPreset(
    val id: String,
    val name: String,
    val createdAt: Long,
    val settings: PresetSettings,
    val cloud: CloudIdentity? = null
) {
    val folderKey: String get() = settings.headphone?.id ?: DEFAULT_FOLDER

    fun toEqPreset(defaultHeadphoneName: String) = EqPreset(
        id = id,
        name = name,
        headphoneName = settings.headphone?.name ?: defaultHeadphoneName,
        isCloud = cloud != null,
        shareCode = cloud?.shareCode,
        basicOffsets = settings.basicOffsets.toFloatArray()
    )

    fun validate() {
        require(id.matches(Regex("[A-Za-z0-9_-]{1,128}")))
        require(name.isNotBlank() && name.length <= MAX_NAME_LENGTH)
        require(createdAt >= 0)
        cloud?.validate()
        settings.validate()
    }

    companion object {
        const val MAX_NAME_LENGTH = 60
        const val DEFAULT_FOLDER = "__default__"

        fun capture(name: String, state: EqUiState) = SavedPreset(
            UUID.randomUUID().toString(), name.trim(), System.currentTimeMillis(),
            PresetSettings.capture(state)
        ).also { it.validate() }
    }
}

internal data class PresetFolder(val key: String, val presets: List<SavedPreset>)

internal fun groupPresets(presets: List<SavedPreset>): List<PresetFolder> =
    presets.sortedByDescending { it.createdAt }.groupBy { it.folderKey }
        .map { (key, items) -> PresetFolder(key, items) }
