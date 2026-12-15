package com.soundiff.app.audio

import org.junit.Assert.assertArrayEquals
import org.junit.Test

class EqStateSyncTest {

    @Test
    fun withProBand_updatesBasicOffsetsAverageAndKeepsSoundConsistentAcrossModes() {
        val initial = EqUiState(isProMode = true)
            .withProBand(0, 8.0f)
            .withProBand(1, 2.0f)
            .withProBand(2, -3.0f)
            .withProBand(3, 4.0f)
            .withProBand(4, 6.0f)

        assertArrayEquals(floatArrayOf(5.0f, -3.0f, 5.0f), initial.basicOffsets, 0.001f)
        assertArrayEquals(
            initial.effective5BandsDb(),
            initial.copy(isProMode = false).effective5BandsDb(),
            0.001f
        )
    }

    @Test
    fun withBasicBand_shiftsProBandsByDeltaAndPreservesTilt() {
        val start = EqUiState(isProMode = false)
            .withProBand(0, 6.0f)
            .withProBand(1, 2.0f) // basic bass = 4.0f

        val raised = start.withBasicBand(0, 7.0f) // +3.0 dB shift
        assertArrayEquals(floatArrayOf(9.0f, 5.0f, 1.5f, -1.0f, -1.0f), raised.proOffsets, 0.001f)
        assertArrayEquals(floatArrayOf(7.0f, 1.5f, -1.0f), raised.basicOffsets, 0.001f)
    }
}
