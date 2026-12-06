package com.soundiff.app.audio

import com.soundiff.app.data.EqPreset
import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.ListeningContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class EqUiState(
    val headphones: List<HeadphoneProfile> = emptyList(),
    val selectedHeadphone: HeadphoneProfile? = null,
    val context: ListeningContext = ListeningContext.CUSTOM,
    val eqEnabled: Boolean = true,
    val isProMode: Boolean = false,
    val basicOffsets: FloatArray = floatArrayOf(3.5f, 1.5f, -1.0f),
    val proOffsets: FloatArray = floatArrayOf(2.5f, -1.5f, 3.0f, -2.0f, 1.0f),
    val bassBoostPercent: Int = 45,
    val virtualizerPercent: Int = 30,
    val isPlaying: Boolean = false,
    val externalAppsEnabled: Boolean = false,
    val speakerWarning: Boolean = false,
    val syncCode: String = "NAM-2026",
    val presets: List<EqPreset> = emptyList()
) {
    fun effective5BandsDb(): FloatArray {
        if (!eqEnabled) return floatArrayOf(0f, 0f, 0f, 0f, 0f)
        val base = selectedHeadphone?.to5BandGains() ?: floatArrayOf(0f, 0f, 0f, 0f, 0f)
        return FloatArray(5) { idx ->
            val user = if (isProMode) {
                proOffsets[idx]
            } else {
                when (idx) {
                    0, 1 -> basicOffsets[0]
                    2 -> basicOffsets[1]
                    else -> basicOffsets[2]
                }
            }
            val ctx = when (idx) {
                0, 1 -> context.bassDelta
                2 -> context.midDelta
                else -> context.trebleDelta
            }
            (base[idx] * 0.5f + user + ctx).coerceIn(-12f, 12f)
        }
    }
}

object EqStateHolder {
    private val _state = MutableStateFlow(EqUiState())
    val state: StateFlow<EqUiState> = _state.asStateFlow()

    fun update(transform: (EqUiState) -> EqUiState) {
        _state.value = transform(_state.value)
    }
}
