package com.soundiff.app.audio

import com.soundiff.app.data.ListeningContext
import org.junit.Assert.assertEquals
import org.junit.Test

class DspSessionEffectsTest {

    @Test
    fun computeInputGainDb_keepsNeutralGainExceptNightContext() {
        val sampleNight = floatArrayOf(-3.5f, 0.5f, -1.0f, -7.0f, -12.0f)
        val sampleStreet = floatArrayOf(-7.5f, -4.5f, 1.5f, -2.0f, -6.5f)
        val sampleFps = floatArrayOf(-7.5f, -5.0f, 5.0f, 7.0f, -4.5f)
        val flat = floatArrayOf(0f, 0f, 0f, 0f, 0f)

        assertEquals(-4.0f, DspSessionEffects.computeInputGainDb(sampleNight, ListeningContext.NIGHT), 0.001f)
        assertEquals(0.0f, DspSessionEffects.computeInputGainDb(sampleStreet, ListeningContext.STREET), 0.001f)
        assertEquals(0.0f, DspSessionEffects.computeInputGainDb(sampleFps, ListeningContext.FPS), 0.001f)
        assertEquals(0.0f, DspSessionEffects.computeInputGainDb(flat, ListeningContext.CUSTOM), 0.001f)
    }
}
