package com.soundiff.app.audio

import com.soundiff.app.data.ListeningContext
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

    @Test
    fun computeInputGainDb_disablesAutoBoostForNightAndStreetContexts() {
        val sampleNight = floatArrayOf(-3.5f, 0.5f, -1.0f, -7.0f, -12.0f)
        val sampleStreet = floatArrayOf(-7.5f, -4.5f, 1.5f, -2.0f, -6.5f)
        val sampleFps = floatArrayOf(-7.5f, -5.0f, 5.0f, 7.0f, -4.5f)

        assertEquals(-4.0f, DspSessionEffects.computeInputGainDb(sampleNight, ListeningContext.NIGHT), 0.001f)
        assertEquals(0.0f, DspSessionEffects.computeInputGainDb(sampleStreet, ListeningContext.STREET), 0.001f)
        assertEquals(
            DspSessionEffects.computeAutoMakeupGainDb(sampleFps),
            DspSessionEffects.computeInputGainDb(sampleFps, ListeningContext.FPS),
            0.001f
        )
        assertEquals(
            2.5f,
            DspSessionEffects.computeInputGainDb(floatArrayOf(0f, 0f, 0f, 0f, 0f), ListeningContext.CUSTOM),
            0.001f
        )
    }
}
