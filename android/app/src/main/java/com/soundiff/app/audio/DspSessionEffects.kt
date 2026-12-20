package com.soundiff.app.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.soundiff.app.data.ListeningContext
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * Quan ly bo hieu ung DSP (DynamicsProcessing API 28+ / Equalizer du phong API 26-27 + BassBoost + Virtualizer)
 * cho mot audioSessionId bat ky. Dung chung giua AudioEngine (Tab 2) va SoundTestAudioPlayer (Do gu A/B).
 */
class DspSessionEffects {

    private var dynamicsProcessing: DynamicsProcessing? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null

    fun attach(sessionId: Int): Boolean {
        release()
        var eqOk = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            eqOk = attachDynamicsProcessingSafely(sessionId)
        }
        if (!eqOk) {
            eqOk = attachLegacyEqualizerSafely(sessionId)
        }

        bassBoost = try {
            BassBoost(EFFECT_PRIORITY, sessionId)
        } catch (e: Exception) {
            Log.w(TAG, "BassBoost init failed: ${e.message}")
            null
        }

        virtualizer = try {
            Virtualizer(EFFECT_PRIORITY, sessionId)
        } catch (e: Exception) {
            Log.w(TAG, "Virtualizer init failed: ${e.message}")
            null
        }

        return eqOk
    }

    fun apply(
        eqEnabled: Boolean,
        target5Db: FloatArray,
        bassBoostPercent: Int,
        virtualizerPercent: Int,
        listeningContext: ListeningContext = ListeningContext.CUSTOM
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing?.let { dp ->
                applyDynamicsProcessing(dp, eqEnabled, target5Db, listeningContext)
            }
        }

        equalizer?.let { eq ->
            applyLegacyEqualizer(eq, eqEnabled, target5Db)
        }

        bassBoost?.let { bb ->
            try {
                bb.enabled = eqEnabled && bassBoostPercent > 0
                if (bb.strengthSupported) {
                    val strength = (bassBoostPercent * 10).coerceIn(0, 1000).toShort()
                    bb.setStrength(strength)
                }
            } catch (e: Exception) {
                Log.w(TAG, "BassBoost apply failed: ${e.message}")
            }
            Unit
        }

        virtualizer?.let { virt ->
            try {
                virt.enabled = eqEnabled && virtualizerPercent > 0
                if (virt.strengthSupported) {
                    val strength = (virtualizerPercent * 10).coerceIn(0, 1000).toShort()
                    virt.setStrength(strength)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Virtualizer apply failed: ${e.message}")
            }
            Unit
        }
    }

    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            releaseDynamicsProcessing()
        }
        try {
            equalizer?.release()
        } catch (_: Exception) {
        }
        equalizer = null

        try {
            bassBoost?.release()
        } catch (_: Exception) {
        }
        bassBoost = null

        try {
            virtualizer?.release()
        } catch (_: Exception) {
        }
        virtualizer = null
    }

    fun hasActiveEq(): Boolean = dynamicsProcessing != null || equalizer != null

    fun activeEqBandCount(): Int = when {
        dynamicsProcessing != null -> DP_BAND_COUNT
        equalizer != null -> equalizer?.numberOfBands?.toInt() ?: 0
        else -> 0
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun attachDynamicsProcessingSafely(sessionId: Int): Boolean {
        return try {
            val postEq = DynamicsProcessing.Eq(true, true, DP_BAND_COUNT).apply {
                for (i in 0 until DP_BAND_COUNT) {
                    setBand(i, DynamicsProcessing.EqBand(true, DP_CUTOFFS_HZ[i], 0f))
                }
            }
            val limiter = DynamicsProcessing.Limiter(
                true,
                true,
                0,
                1.0f,
                60.0f,
                10.0f,
                -0.1f,
                0.0f
            )
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                DP_CHANNEL_COUNT,
                false,
                0,
                false,
                0,
                true,
                DP_BAND_COUNT,
                true
            )
                .setPostEqAllChannelsTo(postEq)
                .setLimiterAllChannelsTo(limiter)
                .build()

            dynamicsProcessing = DynamicsProcessing(EFFECT_PRIORITY, sessionId, config).apply {
                enabled = true
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "DynamicsProcessing init failed for session $sessionId: ${e.message}")
            releaseDynamicsProcessing()
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applyDynamicsProcessing(
        dp: DynamicsProcessing,
        eqEnabled: Boolean,
        target5Db: FloatArray,
        listeningContext: ListeningContext
    ) {
        try {
            dp.enabled = eqEnabled
            if (!eqEnabled) {
                dp.setInputGainAllChannelsTo(0f)
                return
            }
            dp.setInputGainAllChannelsTo(computeInputGainDb(target5Db, listeningContext))
            for (i in 0 until DP_BAND_COUNT) {
                val gainDb = target5Db.getOrElse(i) { 0f }.coerceIn(-12f, 12f)
                dp.setPostEqBandAllChannelsTo(
                    i,
                    DynamicsProcessing.EqBand(true, DP_CUTOFFS_HZ[i], gainDb)
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "DynamicsProcessing apply failed: ${e.message}")
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun releaseDynamicsProcessing() {
        try {
            dynamicsProcessing?.enabled = false
            dynamicsProcessing?.release()
        } catch (_: Exception) {
        }
        dynamicsProcessing = null
    }

    private fun attachLegacyEqualizerSafely(sessionId: Int): Boolean {
        return try {
            equalizer = Equalizer(EFFECT_PRIORITY, sessionId).apply { enabled = true }
            true
        } catch (e: Exception) {
            Log.w(TAG, "Equalizer init failed for session $sessionId: ${e.message}")
            equalizer = null
            false
        }
    }

    private fun applyLegacyEqualizer(
        eq: Equalizer,
        eqEnabled: Boolean,
        target5Db: FloatArray
    ) {
        try {
            eq.enabled = eqEnabled
            val range = eq.bandLevelRange
            val minMb = range[0].toInt()
            val maxMb = range[1].toInt()
            val numBands = eq.numberOfBands.toInt()
            for (i in 0 until numBands) {
                val centerHz = (eq.getCenterFreq(i.toShort()) / 1000f).coerceAtLeast(20f)
                val db = interpolate5BandDb(centerHz, target5Db)
                val targetMb = (db * 100f).roundToInt().coerceIn(minMb, maxMb).toShort()
                eq.setBandLevel(i.toShort(), targetMb)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Equalizer apply failed: ${e.message}")
        }
    }

    private fun interpolate5BandDb(freqHz: Float, bands5Db: FloatArray): Float {
        if (bands5Db.size < 5) return 0f
        if (freqHz <= REF_FREQS_HZ[0]) return bands5Db[0]
        if (freqHz >= REF_FREQS_HZ[4]) return bands5Db[4]

        val logTarget = ln(freqHz)
        for (i in 0 until 4) {
            val f0 = REF_FREQS_HZ[i]
            val f1 = REF_FREQS_HZ[i + 1]
            if (freqHz in f0..f1) {
                val t = (logTarget - ln(f0)) / (ln(f1) - ln(f0))
                return bands5Db[i] + (bands5Db[i + 1] - bands5Db[i]) * t
            }
        }
        return bands5Db[2]
    }

    companion object {
        private const val TAG = "SoundiffDspEffects"
        private const val EFFECT_PRIORITY = 1000
        private const val DP_BAND_COUNT = 5
        private const val DP_CHANNEL_COUNT = 2
        private const val DP_HEADROOM_COMPENSATION_DB = 2.5f
        private const val MIN_MAKEUP_GAIN_DB = -4.0f
        private const val MAX_MAKEUP_GAIN_DB = 8.0f
        private val REF_FREQS_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        private val DP_CUTOFFS_HZ = floatArrayOf(120f, 460f, 1800f, 7100f, 20000f)
        private val LOUDNESS_WEIGHTS = floatArrayOf(0.15f, 0.25f, 0.30f, 0.20f, 0.10f)

        /**
         * Điều chỉnh Input Gain theo ngữ cảnh nghe:
         * - Ban đêm (`NIGHT`): tắt Auto Makeup Gain và hạ Preamp -4.0 dB để tự làm dịu âm lượng dễ ngủ.
         * - Ngoài phố (`STREET`): tắt Auto Makeup Gain (0.0 dB) để giữ nhạc thoáng, không đẩy to át tiếng xe.
         * - Tùy chỉnh (`CUSTOM`) & `FPS`: dùng Auto Makeup Gain cân bằng độ lớn dưới Limiter -0.1 dB.
         */
        internal fun computeInputGainDb(
            target5Db: FloatArray,
            listeningContext: ListeningContext
        ): Float = when (listeningContext) {
            ListeningContext.NIGHT -> -4.0f
            ListeningContext.STREET -> 0.0f
            ListeningContext.CUSTOM,
            ListeningContext.FPS -> computeAutoMakeupGainDb(target5Db)
        }

        /**
         * Tu dong bu do lon khi bat DynamicsProcessing (API 28+):
         * bu phan headroom he thong Android (~2.5 dB) + bu nguoc trung binh co trong so 5 dai tan
         * de bat/tat EQ va do gu A/B giu am luong tuong duong, van an toan duoi Limiter -0.1 dB.
         */
        internal fun computeAutoMakeupGainDb(target5Db: FloatArray): Float {
            var weightedAvg = 0f
            for (i in 0 until DP_BAND_COUNT) {
                val g = target5Db.getOrElse(i) { 0f }
                    .takeIf { it.isFinite() }
                    ?.coerceIn(-12f, 12f)
                    ?: 0f
                weightedAvg += g * LOUDNESS_WEIGHTS[i]
            }
            return (DP_HEADROOM_COMPENSATION_DB - weightedAvg)
                .coerceIn(MIN_MAKEUP_GAIN_DB, MAX_MAKEUP_GAIN_DB)
        }
    }
}
