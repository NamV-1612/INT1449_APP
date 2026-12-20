package com.soundiff.app.audio

import com.soundiff.app.data.HeadphoneProfile
import com.soundiff.app.data.ListeningContext
import kotlin.math.round

/**
 * Tính 5 dải EQ cho 3 Profile tự động (Ban đêm, Ngoài phố, FPS) từ graph gốc của tai nghe.
 * Tách riêng khỏi tinh chỉnh tay `proOffsets` của Profile `Tùy chỉnh` (`CUSTOM`).
 */
object ContextProfileResolver {

    private val NIGHT_OFFSET_5 = floatArrayOf(-3.0f, 1.5f, -2.0f, -8.0f, -11.5f)
    private val STREET_OFFSET_5 = floatArrayOf(-7.0f, -3.5f, 0.5f, -3.0f, -4.5f)
    private val FPS_OFFSET_5 = floatArrayOf(-6.0f, -2.0f, 2.0f, 4.5f, 1.5f)

    /**
     * Trả về 5 mức dB (`60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz`) cho `NIGHT / STREET / FPS`,
     * hoặc `null` nếu đang ở chế độ `CUSTOM` (dùng tinh chỉnh tay của người dùng).
     */
    fun resolve5Bands(headphone: HeadphoneProfile?, context: ListeningContext): FloatArray? {
        if (context == ListeningContext.CUSTOM) return null

        headphone?.bandsForContext(context)?.let { precomputed ->
            return precomputed
        }

        val base = headphone?.to5BandGains() ?: floatArrayOf(0f, 0f, 0f, 0f, 0f)
        val (baseWeight, envOffset) = when (context) {
            ListeningContext.NIGHT -> 0.35f to NIGHT_OFFSET_5
            ListeningContext.STREET -> 0.35f to STREET_OFFSET_5
            ListeningContext.FPS -> 1.0f to FPS_OFFSET_5
            ListeningContext.CUSTOM -> return null
        }

        return FloatArray(5) { idx ->
            val raw = (base[idx] * baseWeight + envOffset[idx]).coerceIn(-12f, 12f)
            (round(raw * 2f) / 2f).coerceIn(-12f, 12f)
        }
    }
}
