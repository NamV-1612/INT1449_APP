package com.soundiff.app.ui.soundtest

import com.soundiff.app.audio.EqUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTestCalculatorTest {

    @Test
    fun nudgeDelta_clampsBetweenHalfAndSixDb() {
        assertEquals(1.5f, SoundTestCalculator.nudgeDelta(2.5f, -1), 0.001f)
        assertEquals(0.5f, SoundTestCalculator.nudgeDelta(1.0f, -1), 0.001f)
        assertEquals(0.5f, SoundTestCalculator.nudgeDelta(0.5f, -1), 0.001f)
        assertEquals(6.0f, SoundTestCalculator.nudgeDelta(5.5f, 1), 0.001f)
        assertEquals(6.0f, SoundTestCalculator.nudgeDelta(6.0f, 1), 0.001f)
    }

    @Test
    fun applyStepPreview_appliesOnlyActiveStepWithoutMutatingBaseline() {
        val baseline = EqUiState(
            eqEnabled = false,
            isProMode = false,
            basicOffsets = floatArrayOf(1.0f, 0.0f, -1.0f),
            proOffsets = floatArrayOf(0f, 0f, 0f, 0f, 0f),
            virtualizerPercent = 30
        )

        val previewA = SoundTestCalculator.applyStepPreview(baseline, stepIndex = 3, choice = AbChoice.A, deltaDb = 2.0f)
        assertTrue(previewA.eqEnabled)
        assertTrue(previewA.isProMode)
        assertArrayEquals(floatArrayOf(1.0f, 1.0f, 0.0f, -1.0f, -1.0f), previewA.proOffsets, 0.001f)
        assertEquals(30, previewA.virtualizerPercent)

        val previewB = SoundTestCalculator.applyStepPreview(baseline, stepIndex = 3, choice = AbChoice.B, deltaDb = 2.5f)
        assertArrayEquals(floatArrayOf(1.0f, 1.0f, 0.0f, -1.0f, 1.5f), previewB.proOffsets, 0.001f)
        assertEquals(50, previewB.virtualizerPercent)
        // Baseline must stay untouched
        assertEquals(false, baseline.eqEnabled)
        assertEquals(false, baseline.isProMode)
        assertEquals(30, baseline.virtualizerPercent)
    }

    @Test
    fun applyAllSteps_accumulatesSelectedBBandsAndPreservesMode() {
        val baseline = EqUiState(
            eqEnabled = false,
            isProMode = false,
            basicOffsets = floatArrayOf(1.0f, 0.5f, 0.0f),
            proOffsets = floatArrayOf(1.0f, 0.0f, 0.5f, 0.0f, 0.0f),
            virtualizerPercent = 25
        )
        val choices = listOf(AbChoice.B, AbChoice.A, AbChoice.B, AbChoice.B, AbChoice.B)
        val deltas = floatArrayOf(3.0f, 2.0f, 2.0f, 1.5f, 4.0f)

        val result = SoundTestCalculator.applyAllSteps(baseline, choices, deltas)

        assertTrue(result.eqEnabled)
        assertEquals(false, result.isProMode)
        // Bass: 1.0 + 3.0 + (4.0 * 0.5) = 6.0; Mid: 0.5 (A); Treble: 0.0 + 2.0 + (4.0 * 0.5) = 4.0
        assertArrayEquals(floatArrayOf(6.0f, 0.5f, 4.0f), result.basicOffsets, 0.001f)
        // 60Hz: 1.0+3.0+2.0=6.0; 230Hz: 0.0; 910Hz: 0.5; 3.6kHz: 0.0+2.0=2.0; 14kHz: 0.0+1.5+2.0=3.5
        assertArrayEquals(floatArrayOf(6.0f, 0.0f, 0.5f, 2.0f, 3.5f), result.proOffsets, 0.001f)
        assertEquals(45, result.virtualizerPercent)
    }

    @Test
    fun applyAllSteps_allAChoicesLeavesOffsetsUnchangedAndClampsHighValues() {
        val baseline = EqUiState(
            basicOffsets = floatArrayOf(10.0f, 0.0f, 0.0f),
            proOffsets = floatArrayOf(10.0f, 0f, 0f, 0f, 0f),
            virtualizerPercent = 90
        )

        val allA = SoundTestCalculator.applyAllSteps(
            baseline,
            List(5) { AbChoice.A },
            floatArrayOf(3f, 3f, 3f, 3f, 3f)
        )
        assertArrayEquals(floatArrayOf(10.0f, 0.0f, 0.0f), allA.basicOffsets, 0.001f)
        assertEquals(90, allA.virtualizerPercent)

        val clamped = SoundTestCalculator.applyAllSteps(
            baseline,
            listOf(AbChoice.B, AbChoice.A, AbChoice.A, AbChoice.B, AbChoice.B),
            floatArrayOf(6.0f, 1.0f, 1.0f, 2.0f, 6.0f)
        )
        assertEquals(12.0f, clamped.basicOffsets[0], 0.001f)
        assertEquals(12.0f, clamped.proOffsets[0], 0.001f)
        assertEquals(100, clamped.virtualizerPercent)
    }
}
