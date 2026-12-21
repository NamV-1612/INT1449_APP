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
    val proOffsets: FloatArray = floatArrayOf(3.5f, 3.5f, 1.5f, -1.0f, -1.0f),
    val bassBoostPercent: Int = 45,
    val virtualizerPercent: Int = 30,
    val isPlaying: Boolean = false,
    val externalAppsEnabled: Boolean = false,
    val speakerWarning: Boolean = false,
    val syncCode: String = "",
    val presets: List<EqPreset> = emptyList(),
    val hasUserEditedCustomEq: Boolean = false
) {
    val isContextLocked: Boolean
        get() = context != ListeningContext.CUSTOM

    fun effective5BandsDb(): FloatArray {
        if (!eqEnabled) return floatArrayOf(0f, 0f, 0f, 0f, 0f)
        ContextProfileResolver.resolve5Bands(selectedHeadphone, context)?.let { profileBands ->
            return profileBands
        }
        return FloatArray(5) { idx ->
            proOffsets.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
    }

    /** Mức 5 dải hiển thị trên thanh trượt Tab 2 (Tùy chỉnh dùng proOffsets; 3 Profile Auto hiển thị theo graph gốc). */
    fun displayedProOffsets(): FloatArray =
        ContextProfileResolver.resolve5Bands(selectedHeadphone, context) ?: proOffsets

    /** Mức 3 dải Cơ bản hiển thị trên thanh trượt Tab 2 (tính đồng bộ từ displayedProOffsets khi khóa Profile). */
    fun displayedBasicOffsets(): FloatArray =
        if (isContextLocked) computeBasicFromPro(displayedProOffsets()) else basicOffsets

    /** Cap nhat 1 dai Co ban (0=Bass, 1=Mid, 2=Treble) va dich dong bo sang 5 dai Nang cao. */
    fun withBasicBand(bandIndex: Int, newDb: Float): EqUiState {
        if (isContextLocked) return this
        val clamped = newDb.coerceIn(-12f, 12f)
        val oldBasic = basicOffsets.getOrElse(bandIndex) { 0f }
        val delta = clamped - oldBasic
        val nextPro = proOffsets.copyOf()
        when (bandIndex) {
            0 -> {
                nextPro[0] = (nextPro[0] + delta).coerceIn(-12f, 12f)
                nextPro[1] = (nextPro[1] + delta).coerceIn(-12f, 12f)
            }
            1 -> nextPro[2] = clamped
            2 -> {
                nextPro[3] = (nextPro[3] + delta).coerceIn(-12f, 12f)
                nextPro[4] = (nextPro[4] + delta).coerceIn(-12f, 12f)
            }
        }
        return copy(
            basicOffsets = computeBasicFromPro(nextPro),
            proOffsets = nextPro,
            hasUserEditedCustomEq = true
        )
    }

    /** Cap nhat 1 dai Nang cao (0..4) va dong bo nguoc lai sang 3 dai Co ban. */
    fun withProBand(bandIndex: Int, newDb: Float): EqUiState {
        if (isContextLocked) return this
        val nextPro = proOffsets.copyOf()
        if (bandIndex in nextPro.indices) {
            nextPro[bandIndex] = newDb.coerceIn(-12f, 12f)
        }
        return copy(
            basicOffsets = computeBasicFromPro(nextPro),
            proOffsets = nextPro,
            hasUserEditedCustomEq = true
        )
    }

    /** Ghi de sach 5 dai Nang cao (A/B hoac AI) va dong bo luon 3 dai Co ban. */
    fun withSyncedProOffsets(
        nextProOffsets: FloatArray,
        nextBassBoostPercent: Int = bassBoostPercent,
        nextVirtualizerPercent: Int = virtualizerPercent
    ): EqUiState {
        val clampedPro = FloatArray(5) { idx ->
            nextProOffsets.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        return copy(
            context = ListeningContext.CUSTOM,
            basicOffsets = computeBasicFromPro(clampedPro),
            proOffsets = clampedPro,
            bassBoostPercent = nextBassBoostPercent.coerceIn(0, 100),
            virtualizerPercent = nextVirtualizerPercent.coerceIn(0, 100),
            hasUserEditedCustomEq = true
        )
    }

    /** Nap truc tiep duong cong AutoEq chuan cua tai nghe len cac thanh truot Tuy chinh. */
    fun withSelectedHeadphone(
        headphone: HeadphoneProfile?,
        applyCurveToCustom: Boolean = true
    ): EqUiState {
        if (!applyCurveToCustom || headphone == null) {
            return copy(selectedHeadphone = headphone)
        }
        val fiveBands = headphone.to5BandGains()
        val clampedPro = FloatArray(5) { idx ->
            fiveBands.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
        }
        return copy(
            selectedHeadphone = headphone,
            basicOffsets = computeBasicFromPro(clampedPro),
            proOffsets = clampedPro,
            hasUserEditedCustomEq = false
        )
    }

    /** Chống rè (Auto Negative EQ): hạ đỉnh 5 dải > 0 dB về 0 dB và giảm Bass Boost quá cao về ngưỡng an toàn. */
    fun withAutoNegativeEq(): EqUiState {
        if (isContextLocked) return this
        val maxGain = proOffsets.maxOrNull() ?: 0f
        val needEqCut = maxGain > 0f
        val needBassCut = bassBoostPercent > SAFE_BASS_BOOST_TRIGGER
        if (!needEqCut && !needBassCut) return this

        val normalizedPro = if (needEqCut) {
            FloatArray(5) { idx ->
                (proOffsets.getOrElse(idx) { 0f } - maxGain).coerceIn(-12f, 12f)
            }
        } else {
            proOffsets
        }
        val safeBassBoost = if (needBassCut) SAFE_BASS_BOOST_TARGET else bassBoostPercent
        return copy(
            basicOffsets = computeBasicFromPro(normalizedPro),
            proOffsets = normalizedPro,
            bassBoostPercent = safeBassBoost,
            hasUserEditedCustomEq = true
        )
    }

    companion object {
        val DEFAULT_PRO_OFFSETS = floatArrayOf(3.5f, 3.5f, 1.5f, -1.0f, -1.0f)
        const val SAFE_BASS_BOOST_TRIGGER = 40
        const val SAFE_BASS_BOOST_TARGET = 35

        fun computeBasicFromPro(pro: FloatArray): FloatArray {
            val bass = ((pro.getOrElse(0) { 0f } + pro.getOrElse(1) { 0f }) / 2f).coerceIn(-12f, 12f)
            val mid = pro.getOrElse(2) { 0f }.coerceIn(-12f, 12f)
            val treble = ((pro.getOrElse(3) { 0f } + pro.getOrElse(4) { 0f }) / 2f).coerceIn(-12f, 12f)
            return floatArrayOf(bass, mid, treble)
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
