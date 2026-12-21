package com.soundiff.app.ui.soundtest

import com.soundiff.app.audio.EqUiState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundTestCalculatorTest {

    @Test
    fun nudgeDelta_clampsAcrossFullMinusTwelveToPlusTwelveDb() {
        assertEquals(7.0f, SoundTestCalculator.nudgeDelta(8.0f, -1), 0.001f)
        assertEquals(-12.0f, SoundTestCalculator.nudgeDelta(-11.5f, -1), 0.001f)
        assertEquals(-12.0f, SoundTestCalculator.nudgeDelta(-12.0f, -1), 0.001f)
        assertEquals(12.0f, SoundTestCalculator.nudgeDelta(11.5f, 1), 0.001f)
        assertEquals(12.0f, SoundTestCalculator.nudgeDelta(12.0f, 1), 0.001f)
    }

    @Test
    fun previewForStep_returnsIsolatedPreviewWithoutTouchingEqUiState() {
        val previewA = SoundTestCalculator.previewForStep(stepIndex = 0, choice = AbChoice.A, bDeltaDb = 10.0f)
        assertArrayEquals(floatArrayOf(-4f, 0f, 0f, 0f, 0f), previewA.bands5Db, 0.001f)
        assertEquals(0, previewA.bassBoostPercent)

        val previewB = SoundTestCalculator.previewForStep(stepIndex = 0, choice = AbChoice.B, bDeltaDb = 12.0f)
        assertArrayEquals(floatArrayOf(12f, 4.2f, 0f, 0f, 0f), previewB.bands5Db, 0.001f)
        assertEquals(35, previewB.bassBoostPercent)

        val previewStageB = SoundTestCalculator.previewForStep(stepIndex = 7, choice = AbChoice.B, bDeltaDb = 12.0f)
        assertEquals(100, previewStageB.virtualizerPercent)
    }

    @Test
    fun applyResultCleanly_overwritesOldOffsetsAndSyncsBasicAndPro() {
        val baseline = EqUiState(
            eqEnabled = false,
            isProMode = false,
            basicOffsets = floatArrayOf(-10.0f, 9.0f, -8.0f),
            proOffsets = floatArrayOf(-10f, -10f, 9f, -8f, -8f),
            virtualizerPercent = 5
        )
        val choices = List(SoundTestCalculator.STEP_COUNT) { AbChoice.B }
        val deltas = FloatArray(SoundTestCalculator.STEP_COUNT) { 10.0f }

        val applied = SoundTestCalculator.applyResultCleanly(baseline, choices, deltas)

        assertTrue(applied.eqEnabled)
        // Preserves user's Basic/Pro tab preference while syncing both arrays
        assertEquals(false, applied.isProMode)
        assertTrue(applied.proOffsets[0] > 3.0f)
        assertEquals(
            (applied.proOffsets[0] + applied.proOffsets[1]) / 2f,
            applied.basicOffsets[0],
            0.001f
        )
        assertEquals(applied.proOffsets[2], applied.basicOffsets[1], 0.001f)
        assertEquals(
            (applied.proOffsets[3] + applied.proOffsets[4]) / 2f,
            applied.basicOffsets[2],
            0.001f
        )
        assertTrue(applied.virtualizerPercent > 80)
        // Baseline must stay untouched
        assertEquals(false, baseline.eqEnabled)
        assertEquals(-10.0f, baseline.basicOffsets[0], 0.001f)
    }

    @Test
    fun buildFinalResult_allAChoicesProducesCleanTightCurveWithinBounds() {
        val result = SoundTestCalculator.buildFinalResult(
            choices = List(SoundTestCalculator.STEP_COUNT) { AbChoice.A },
            bDeltasDb = SoundTestCalculator.DEFAULT_B_DELTAS_DB
        )
        assertTrue(result.proOffsets.all { it in -12f..12f })
        assertTrue(result.basicOffsets.all { it in -12f..12f })
        assertEquals(0, result.virtualizerPercent)
    }

    @Test
    fun applyResultCleanly_unlocksContextToCustomAndPreservesSelectedHeadphone() {
        val hp = com.soundiff.app.data.HeadphoneProfile(
            id = "iem_1",
            name = "Test IEM",
            type = "In-ear",
            measurementSource = "AutoEq",
            preampDb = -1.0,
            bands10 = emptyList()
        )
        val lockedNight = EqUiState(
            selectedHeadphone = hp,
            context = com.soundiff.app.data.ListeningContext.NIGHT,
            eqEnabled = true
        )
        val applied = SoundTestCalculator.applyResultCleanly(
            baseline = lockedNight,
            choices = List(SoundTestCalculator.STEP_COUNT) { AbChoice.B },
            bDeltasDb = SoundTestCalculator.DEFAULT_B_DELTAS_DB
        )
        assertEquals(com.soundiff.app.data.ListeningContext.CUSTOM, applied.context)
        assertEquals("iem_1", applied.selectedHeadphone?.id)
        assertTrue(applied.hasUserEditedCustomEq)
        assertTrue(applied.eqEnabled)
    }
}
