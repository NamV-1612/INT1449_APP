package com.soundiff.app.ui.soundtest

import com.soundiff.app.audio.EqUiState

enum class AbChoice {
    A,
    B
}

data class SoundTestPreview(
    val bands5Db: FloatArray,
    val bassBoostPercent: Int,
    val virtualizerPercent: Int
)

data class SoundTestResult(
    val proOffsets: FloatArray,
    val basicOffsets: FloatArray,
    val bassBoostPercent: Int,
    val virtualizerPercent: Int
)

/**
 * Pure calculation helper for the 10-step full-spectrum A/B Sound Test (-12..+12 dB).
 * Previews run on an isolated player; final choices cleanly overwrite EqStateHolder user offsets
 * and sync both Basic (3-band) and Pro (5-band) controls.
 */
object SoundTestCalculator {

    const val STEP_COUNT = 10
    const val MIN_DELTA_DB = -12.0f
    const val MAX_DELTA_DB = 12.0f

    val DEFAULT_B_DELTAS_DB = floatArrayOf(
        8.0f, // 1. Sub-Bass 60Hz
        7.0f, // 2. Mid-Bass Punch 230Hz + BassBoost
        6.0f, // 3. Warmth 230-500Hz
        7.0f, // 4. Vocal Presence 910Hz
        7.0f, // 5. Clarity & Detail 3.6kHz
        6.0f, // 6. Sibilance Control 6-8kHz
        8.0f, // 7. Air & Sparkle 14kHz
        8.0f, // 8. Soundstage Virtualizer
        7.0f, // 9. Dynamic V-Shape
        6.0f  // 10. Overall Tilt Warm vs Bright
    )

    private val STEP_A_BANDS: Array<FloatArray> = arrayOf(
        floatArrayOf(-4f, 0f, 0f, 0f, 0f),     // 1. Tight Sub-Bass
        floatArrayOf(0f, -4f, 0f, 0f, 0f),     // 2. Clean Mid-Bass
        floatArrayOf(0f, -4f, 0f, 0f, 0f),     // 3. Light & Crisp Body
        floatArrayOf(0f, 0f, -4f, 0f, 0f),     // 4. Blended Vocals
        floatArrayOf(0f, 0f, 0f, -4f, 0f),     // 5. Smooth & Relaxed
        floatArrayOf(0f, 0f, 0f, -6f, -6f),    // 6. Anti-Harsh / Soft Sibilance
        floatArrayOf(0f, 0f, 0f, 0f, -4f),     // 7. Focused & Intimate
        floatArrayOf(0f, 0f, 0f, 0f, 0f),      // 8. Center Direct Stage
        floatArrayOf(0f, 0f, 0f, 0f, 0f),      // 9. Flat Reference
        floatArrayOf(5f, 3f, 0f, -3f, -5f)     // 10. Warm & Dark Tilt
    )

    private val STEP_A_BASS_BOOST = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 20)
    private val STEP_A_VIRTUALIZER = intArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

    private val STEP_BAND_WEIGHTS: Array<FloatArray> = arrayOf(
        floatArrayOf(1.0f, 0.35f, 0f, 0f, 0f),     // 1. Sub-Bass
        floatArrayOf(0.35f, 1.0f, 0f, 0f, 0f),     // 2. Punch
        floatArrayOf(0f, 0.9f, 0.25f, 0f, 0f),     // 3. Warmth
        floatArrayOf(0f, 0f, 1.0f, 0.2f, 0f),      // 4. Vocal
        floatArrayOf(0f, 0f, 0f, 1.0f, 0.2f),      // 5. Clarity
        floatArrayOf(0f, 0f, 0f, 0.7f, 0.9f),      // 6. Sibilance
        floatArrayOf(0f, 0f, 0f, 0f, 1.0f),        // 7. Air
        floatArrayOf(0f, 0f, 0f, 0f, 0.3f),        // 8. Soundstage
        floatArrayOf(0.65f, 0.25f, 0.4f, 0.35f, 0.65f), // 9. V-Shape
        floatArrayOf(0.45f, 0.25f, 0f, 0.35f, 0.55f)    // 10. Tilt
    )

    fun nudgeDelta(currentDelta: Float, dir: Int, stepSize: Float = 1.0f): Float {
        return clampDb(currentDelta + dir * stepSize)
    }

    fun previewForStep(stepIndex: Int, choice: AbChoice, bDeltaDb: Float): SoundTestPreview {
        val safeIdx = stepIndex.coerceIn(0, STEP_COUNT - 1)
        if (choice == AbChoice.A) {
            return SoundTestPreview(
                bands5Db = STEP_A_BANDS[safeIdx].copyOf(),
                bassBoostPercent = STEP_A_BASS_BOOST[safeIdx],
                virtualizerPercent = STEP_A_VIRTUALIZER[safeIdx]
            )
        }
        val d = clampDb(bDeltaDb)
        return when (safeIdx) {
            0 -> SoundTestPreview(
                bands5Db = floatArrayOf(d, clampDb(d * 0.35f), 0f, 0f, 0f),
                bassBoostPercent = ((d.coerceAtLeast(0f) / MAX_DELTA_DB) * 35f).toInt(),
                virtualizerPercent = 0
            )
            1 -> SoundTestPreview(
                bands5Db = floatArrayOf(clampDb(d * 0.3f), d, 0f, 0f, 0f),
                bassBoostPercent = (((d + MAX_DELTA_DB) / 24f) * 90f).toInt().coerceIn(0, 100),
                virtualizerPercent = 0
            )
            2 -> SoundTestPreview(
                bands5Db = floatArrayOf(0f, d, clampDb(d * 0.25f), 0f, 0f),
                bassBoostPercent = 0,
                virtualizerPercent = 0
            )
            3 -> SoundTestPreview(
                bands5Db = floatArrayOf(0f, 0f, d, clampDb(d * 0.2f), 0f),
                bassBoostPercent = 0,
                virtualizerPercent = 0
            )
            4 -> SoundTestPreview(
                bands5Db = floatArrayOf(0f, 0f, 0f, d, clampDb(d * 0.2f)),
                bassBoostPercent = 0,
                virtualizerPercent = 0
            )
            5 -> SoundTestPreview(
                bands5Db = floatArrayOf(0f, 0f, 0f, clampDb(d * 0.8f), d),
                bassBoostPercent = 0,
                virtualizerPercent = 0
            )
            6 -> SoundTestPreview(
                bands5Db = floatArrayOf(0f, 0f, 0f, 0f, d),
                bassBoostPercent = 0,
                virtualizerPercent = 0
            )
            7 -> SoundTestPreview(
                bands5Db = floatArrayOf(0f, 0f, 0f, 0f, clampDb(d * 0.35f)),
                bassBoostPercent = 0,
                virtualizerPercent = (((d + MAX_DELTA_DB) / 24f) * 100f).toInt().coerceIn(0, 100)
            )
            8 -> SoundTestPreview(
                bands5Db = floatArrayOf(
                    clampDb(d * 0.85f),
                    clampDb(d * 0.35f),
                    clampDb(-d * 0.3f),
                    clampDb(d * 0.45f),
                    clampDb(d * 0.85f)
                ),
                bassBoostPercent = ((d.coerceAtLeast(0f) / MAX_DELTA_DB) * 45f).toInt(),
                virtualizerPercent = 20
            )
            else -> SoundTestPreview(
                bands5Db = floatArrayOf(
                    clampDb(-d * 0.4f),
                    clampDb(-d * 0.2f),
                    0f,
                    clampDb(d * 0.45f),
                    clampDb(d * 0.7f)
                ),
                bassBoostPercent = 0,
                virtualizerPercent = 0
            )
        }
    }

    fun aLabelDb(stepIndex: Int): Float = when (stepIndex.coerceIn(0, STEP_COUNT - 1)) {
        0 -> -4.0f
        1 -> -4.0f
        2 -> -4.0f
        3 -> -4.0f
        4 -> -4.0f
        5 -> -6.0f
        6 -> -4.0f
        7 -> 0.0f
        8 -> 0.0f
        else -> 5.0f
    }

    fun buildFinalResult(
        choices: List<AbChoice>,
        bDeltasDb: FloatArray
    ): SoundTestResult {
        val weightedSum = FloatArray(5)
        val totalWeight = FloatArray(5)

        var step1BassBoost = 0
        var step8Virtualizer = 0

        for (stepIdx in 0 until STEP_COUNT) {
            val choice = choices.getOrElse(stepIdx) { AbChoice.A }
            val delta = bDeltasDb.getOrElse(stepIdx) { DEFAULT_B_DELTAS_DB[stepIdx] }
            val preview = previewForStep(stepIdx, choice, delta)
            val weights = STEP_BAND_WEIGHTS[stepIdx]

            for (b in 0 until 5) {
                val w = weights[b]
                if (w > 0f) {
                    weightedSum[b] += preview.bands5Db[b] * w
                    totalWeight[b] += w
                }
            }
            if (stepIdx == 1) step1BassBoost = preview.bassBoostPercent
            if (stepIdx == 7) step8Virtualizer = preview.virtualizerPercent
        }

        val proOffsets = FloatArray(5) { b ->
            val raw = if (totalWeight[b] > 0f) weightedSum[b] / totalWeight[b] else 0f
            // Round to 0.5 dB steps to align cleanly with Tab 2 SeekBar increments
            val rounded = kotlin.math.round(raw * 2f) / 2f
            clampDb(rounded)
        }

        val subBassBoostBonus = if (proOffsets[0] > 3f) ((proOffsets[0] - 3f) * 3f).toInt() else 0
        val bassBoost = (step1BassBoost + subBassBoostBonus).coerceIn(0, 100)
        val virtualizer = step8Virtualizer.coerceIn(0, 100)
        val basicOffsets = EqUiState.computeBasicFromPro(proOffsets)

        return SoundTestResult(
            proOffsets = proOffsets,
            basicOffsets = basicOffsets,
            bassBoostPercent = bassBoost,
            virtualizerPercent = virtualizer
        )
    }

    /** Ghi de sach thong so user trong EqStateHolder va dong bo 2 chieu Co ban <-> Nang cao. */
    fun applyResultCleanly(
        baseline: EqUiState,
        choices: List<AbChoice>,
        bDeltasDb: FloatArray
    ): EqUiState {
        val result = buildFinalResult(choices, bDeltasDb)
        return baseline.withSyncedProOffsets(
            nextProOffsets = result.proOffsets,
            nextBassBoostPercent = result.bassBoostPercent,
            nextVirtualizerPercent = result.virtualizerPercent
        ).copy(eqEnabled = true)
    }

    private fun clampDb(value: Float): Float = value.coerceIn(MIN_DELTA_DB, MAX_DELTA_DB)
}
