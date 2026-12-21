package com.soundiff.app.data

import java.util.Locale

data class EqBand(
    val freqHz: Double,
    val gainDb: Double
)

data class HeadphoneProfile(
    val id: String,
    val name: String,
    val type: String,
    val measurementSource: String,
    val preampDb: Double,
    val bands10: List<EqBand>,
    val nightBands: List<Float>? = null,
    val streetBands: List<Float>? = null,
    val fpsBands: List<Float>? = null
) {
    fun to5BandGains(): FloatArray {
        if (bands10.isEmpty()) return floatArrayOf(0f, 0f, 0f, 0f, 0f)
        val b0 = bands10.getOrNull(1)?.gainDb?.toFloat() ?: 0f
        val b1 = bands10.getOrNull(3)?.gainDb?.toFloat() ?: 0f
        val b2 = bands10.getOrNull(5)?.gainDb?.toFloat() ?: 0f
        val b3 = bands10.getOrNull(7)?.gainDb?.toFloat() ?: 0f
        val b4 = bands10.getOrNull(9)?.gainDb?.toFloat() ?: 0f
        return floatArrayOf(b0, b1, b2, b3, b4)
    }

    fun to3BandGains(): FloatArray {
        val five = to5BandGains()
        return floatArrayOf(
            ((five[0] + five[1]) / 2f),
            five[2],
            ((five[3] + five[4]) / 2f)
        )
    }

    /**
     * Returns the 5-band [60, 230, 910, 3600, 14000 Hz] target gains for [context],
     * or null when [ListeningContext.CUSTOM] is active.
     * Falls back to [to5BandGains] + context delta if precomputed bands are missing.
     */
    fun bandsForContext(context: ListeningContext): FloatArray? {
        val presetBands = when (context) {
            ListeningContext.CUSTOM -> return null
            ListeningContext.NIGHT -> nightBands
            ListeningContext.STREET -> streetBands
            ListeningContext.FPS -> fpsBands
        }
        if (presetBands != null && presetBands.size >= 5) {
            return FloatArray(5) { idx ->
                val value = presetBands[idx]
                if (value.isFinite()) value.coerceIn(-12f, 12f) else 0f
            }
        }
        val base = to5BandGains()
        return FloatArray(5) { idx ->
            val delta = when (idx) {
                0, 1 -> context.bassDelta
                2 -> context.midDelta
                else -> context.trebleDelta
            }
            (base[idx] + delta).coerceIn(-12f, 12f)
        }
    }
}

enum class ListeningContext(val bassDelta: Float, val midDelta: Float, val trebleDelta: Float) {
    CUSTOM(0f, 0f, 0f),
    NIGHT(-1.5f, 0.5f, -2.0f),
    STREET(2.5f, 0.5f, 1.0f),
    FPS(-2.0f, 2.0f, 3.0f)
}

data class EqPreset(
    val id: String,
    val name: String,
    val headphoneName: String,
    val isCloud: Boolean,
    val shareCode: String?,
    val basicOffsets: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EqPreset) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}
