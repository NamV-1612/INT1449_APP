package com.soundiff.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspSessionEffectsTest {

    @Test
    fun computeAutoMakeupGainDb_compensatesHeadroomAndAttenuatedCurvesSafely() {
        // Flat EQ still gets +2.5 dB Android DynamicsProcessing headroom compensation
        assertEquals(
            2.5f,
            DspSessionEffects.computeAutoMakeupGainDb(floatArrayOf(0f, 0f, 0f, 0f, 0f)),
            0.001f
        )

        // Negative EQ curve boosts input gain up to keep perceived loudness consistent
        val negativeEqMakeup = DspSessionEffects.computeAutoMakeupGainDb(
            floatArrayOf(0f, -2f, -5f, -7f, -9f)
        )
        assertTrue(negativeEqMakeup > 6.5f && negativeEqMakeup <= 8.0f)

        // Heavy positive boost reduces makeup gain within safe bounds
        val positiveBoostMakeup = DspSessionEffects.computeAutoMakeupGainDb(
            floatArrayOf(8f, 8f, 8f, 8f, 8f)
        )
        assertEquals(-4.0f, positiveBoostMakeup, 0.001f)
    }
}
