package com.soundiff.app.ui.soundtest

import com.soundiff.app.audio.EqUiState

enum class AbChoice {
    A,
    B
}

/**
 * Pure calculation helper for the 5-step A/B Sound Test.
 * Isolated from Android UI so step previews, fine-tuning bounds, and final accumulation can be unit-tested cleanly.
 */
object SoundTestCalculator {

    const val STEP_COUNT = 5
    const val MIN_DELTA_DB = 0.5f
    const val MAX_DELTA_DB = 6.0f
    const val MAX_BAND_OFFSET_DB = 12.0f

    val DEFAULT_DELTAS_DB = floatArrayOf(2.5f, 2.0f, 2.0f, 1.5f, 2.5f)

    fun nudgeDelta(currentDelta: Float, dir: Int): Float {
        return (currentDelta + dir * 1.0f).coerceIn(MIN_DELTA_DB, MAX_DELTA_DB)
    }

    /**
     * Builds a temporary live-preview EqUiState for a single A/B step without mutating [baseline].
     * Always previews in 5-band mode so steps targeting 60Hz / 910Hz / 3.6kHz / 14kHz / V-Shape remain distinct.
     */
    fun applyStepPreview(
        baseline: EqUiState,
        stepIndex: Int,
        choice: AbChoice,
        deltaDb: Float
    ): EqUiState {
        val nextBasic = baseline.basicOffsets.copyOf()
        val nextPro = FloatArray(5) { idx ->
            if (baseline.isProMode) {
                baseline.proOffsets.getOrElse(idx) { 0f }
            } else {
                when (idx) {
                    0, 1 -> baseline.basicOffsets.getOrElse(0) { 0f }
                    2 -> baseline.basicOffsets.getOrElse(1) { 0f }
                    else -> baseline.basicOffsets.getOrElse(2) { 0f }
                }
            }
        }
        var nextVirt = baseline.virtualizerPercent

        if (choice == AbChoice.B) {
            val safeDelta = deltaDb.coerceIn(MIN_DELTA_DB, MAX_DELTA_DB)
            nextVirt = applySingleStepAdjustment(nextBasic, nextPro, nextVirt, stepIndex, safeDelta)
        }

        return baseline.copy(
            eqEnabled = true,
            isProMode = true,
            basicOffsets = nextBasic,
            proOffsets = nextPro,
            virtualizerPercent = nextVirt
        )
    }

    /**
     * Accumulates all 5 step choices onto [baseline] while preserving the user's Basic/Pro mode preference.
     */
    fun applyAllSteps(
        baseline: EqUiState,
        choices: List<AbChoice>,
        deltasDb: FloatArray
    ): EqUiState {
        val nextBasic = baseline.basicOffsets.copyOf()
        val nextPro = baseline.proOffsets.copyOf()
        var nextVirt = baseline.virtualizerPercent

        for (stepIndex in 0 until STEP_COUNT) {
            val choice = choices.getOrElse(stepIndex) { AbChoice.A }
            if (choice == AbChoice.B) {
                val safeDelta = deltasDb.getOrElse(stepIndex) { DEFAULT_DELTAS_DB[stepIndex] }
                    .coerceIn(MIN_DELTA_DB, MAX_DELTA_DB)
                nextVirt = applySingleStepAdjustment(nextBasic, nextPro, nextVirt, stepIndex, safeDelta)
            }
        }

        return baseline.copy(
            eqEnabled = true,
            basicOffsets = nextBasic,
            proOffsets = nextPro,
            virtualizerPercent = nextVirt
        )
    }

    private fun applySingleStepAdjustment(
        basicOffsets: FloatArray,
        proOffsets: FloatArray,
        virtualizerPercent: Int,
        stepIndex: Int,
        delta: Float
    ): Int {
        var nextVirt = virtualizerPercent
        when (stepIndex) {
            0 -> {
                basicOffsets[0] = clampBand(basicOffsets[0] + delta)
                proOffsets[0] = clampBand(proOffsets[0] + delta)
            }
            1 -> {
                basicOffsets[1] = clampBand(basicOffsets[1] + delta)
                proOffsets[2] = clampBand(proOffsets[2] + delta)
            }
            2 -> {
                basicOffsets[2] = clampBand(basicOffsets[2] + delta)
                proOffsets[3] = clampBand(proOffsets[3] + delta)
            }
            3 -> {
                proOffsets[4] = clampBand(proOffsets[4] + delta)
                nextVirt = (nextVirt + 20).coerceIn(0, 100)
            }
            4 -> {
                val half = delta * 0.5f
                basicOffsets[0] = clampBand(basicOffsets[0] + half)
                basicOffsets[2] = clampBand(basicOffsets[2] + half)
                proOffsets[0] = clampBand(proOffsets[0] + half)
                proOffsets[4] = clampBand(proOffsets[4] + half)
            }
        }
        return nextVirt
    }

    private fun clampBand(value: Float): Float = value.coerceIn(-MAX_BAND_OFFSET_DB, MAX_BAND_OFFSET_DB)
}
