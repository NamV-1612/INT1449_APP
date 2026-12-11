package com.soundiff.app.audio

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.soundiff.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SampleTrack(
    val resId: Int,
    val title: String
)

data class AudioEngineStatus(
    val trackTitle: String = "",
    val isGlobalSessionActive: Boolean = false,
    val session0BlockedReason: String? = null,
    val activeAudioSessionId: Int = -1,
    val externalPackageName: String? = null,
    val equalizerBandCount: Int = 0
)

/**
 * Loi xu ly am thanh cua SOUNDIFF:
 * - Phat nhac mau trong res/raw/ hoac MP3 chon tu may qua MediaPlayer.
 * - Gan DynamicsProcessing (API 28+, du phong Equalizer cho API 26-27) + BassBoost + Virtualizer + Visualizer (an toan quyen RECORD_AUDIO).
 * - Ho tro Huong 1 (Global Session 0) de tinh chinh am thanh cho Spotify/YouTube qua EqForegroundService.
 */
class AudioEngine private constructor(context: Context) {

    private data class DspSignature(
        val eqEnabled: Boolean,
        val bands5Db: List<Float>,
        val bassBoostPercent: Int,
        val virtualizerPercent: Int
    )

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var visualizer: Visualizer? = null

    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private var currentSampleIndex = 0
    private var currentTrackLabel: String = ""
    private var isExternalSession0 = false

    val sampleTracks: List<SampleTrack> by lazy { discoverSampleTracks() }

    private val _status = MutableStateFlow(AudioEngineStatus())
    val status: StateFlow<AudioEngineStatus> = _status.asStateFlow()

    private val _visualizerLevel = MutableStateFlow(0f)
    val visualizerLevel: StateFlow<Float> = _visualizerLevel.asStateFlow()

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                // Tu tam dung nhac khi rut tai nghe de tranh phat ra loa ngoai dot ngot
                pauseInternalPlayback()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> pauseInternalPlayback()
        }
    }

    init {
        // Tu dong nap DSP moi khi EqStateHolder doi tu bat ky Tab nao (Tab 1 / Tab 2 / Tab 3 / A-B)
        engineScope.launch {
            EqStateHolder.state
                .distinctUntilChangedBy { st ->
                    DspSignature(
                        eqEnabled = st.eqEnabled,
                        bands5Db = st.effective5BandsDb().toList(),
                        bassBoostPercent = st.bassBoostPercent,
                        virtualizerPercent = st.virtualizerPercent
                    )
                }
                .collect {
                    applyCurrentState()
                }
        }
    }

    /**
     * Bat/tat phat nhac mau noi bo (res/raw/).
     * Neu dang bat nhac may thi van co the pause/resume tai day.
     */
    fun togglePlayPauseSample() {
        val player = mediaPlayer
        if (player != null) {
            if (player.isPlaying) {
                pauseInternalPlayback()
            } else {
                resumeInternalPlayback()
            }
            return
        }
        playSample(currentSampleIndex)
    }

    /** Phat bai nhac mau theo chi so trong danh sach res/raw/. */
    fun playSample(index: Int = 0) {
        if (sampleTracks.isEmpty()) {
            _status.value = _status.value.copy(
                trackTitle = appContext.getString(R.string.tab2_no_sample_found)
            )
            return
        }
        val safeIdx = ((index % sampleTracks.size) + sampleTracks.size) % sampleTracks.size
        currentSampleIndex = safeIdx
        val track = sampleTracks[safeIdx]

        prepareInternalSessionIfNeeded()
        releaseMediaPlayerOnly()

        try {
            val mp = MediaPlayer.create(appContext, track.resId)
            if (mp == null) {
                _status.value = _status.value.copy(trackTitle = "Audio error")
                return
            }
            mp.isLooping = true
            mediaPlayer = mp
            currentTrackLabel = track.title
            attachEffects(mp.audioSessionId)
            startPreparedPlayback(mp, track.title)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play sample track", e)
        }
    }

    /** Tam dung nhac mau noi bo neu dang phat (dung khi dong man hinh do gu A/B). */
    fun pauseIfPlaying() {
        if (mediaPlayer?.isPlaying == true) {
            pauseInternalPlayback()
        }
    }

    /** Chuyen sang bai nhac mau tiep theo trong res/raw/. */
    fun nextSample() {
        playSample(currentSampleIndex + 1)
    }

    /** Phat file MP3/FLAC chon tu may thong qua SAF Uri. */
    fun playUri(uri: Uri, displayName: String?) {
        prepareInternalSessionIfNeeded()
        releaseMediaPlayerOnly()

        val title = displayName?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.tab2_local_track_fallback)

        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appContext, uri)
                isLooping = true
                setOnPreparedListener { prepared ->
                    if (mediaPlayer === prepared) {
                        currentTrackLabel = title
                        attachEffects(prepared.audioSessionId)
                        startPreparedPlayback(prepared, title)
                    }
                }
                setOnErrorListener { _, what, extra ->
                    Log.e(TAG, "MediaPlayer error what=$what extra=$extra")
                    EqStateHolder.update { it.copy(isPlaying = false) }
                    _status.value = _status.value.copy(trackTitle = "Cannot play: $title")
                    true
                }
            }
            mediaPlayer = mp
            _status.value = _status.value.copy(trackTitle = title)
            mp.prepareAsync()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open local audio uri", e)
            EqStateHolder.update { it.copy(isPlaying = false) }
        }
    }

    /**
     * Huong 1 (Session 0) + bat Session rieng tu SoundCloud/Spotify/Zing MP3.
     * Khi bat, tu tam dung nhac mau noi bo de am thanh khong bi chong len nhau.
     */
    fun attachGlobalSession(enable: Boolean): Boolean {
        if (enable) {
            pauseInternalPlayback()
            releaseEffects()
            isExternalSession0 = true
            val ok = attachEffects(0, allowVisualizer = false)
            val blockedMsg = if (!ok) appContext.getString(R.string.tab2_session0_blocked) else null
            EqStateHolder.update { it.copy(externalAppsEnabled = true) }
            _status.value = _status.value.copy(
                isGlobalSessionActive = true,
                session0BlockedReason = blockedMsg,
                activeAudioSessionId = if (ok) 0 else -1,
                externalPackageName = null,
                equalizerBandCount = activeEqBandCount()
            )
            return ok
        } else {
            isExternalSession0 = false
            releaseEffects()
            EqStateHolder.update { it.copy(externalAppsEnabled = false) }
            val internalSession = mediaPlayer?.audioSessionId ?: -1
            if (internalSession > 0) {
                attachEffects(internalSession, allowVisualizer = true)
            }
            _status.value = _status.value.copy(
                isGlobalSessionActive = false,
                session0BlockedReason = null,
                activeAudioSessionId = internalSession,
                externalPackageName = null,
                equalizerBandCount = activeEqBandCount()
            )
            return true
        }
    }

    /**
     * Khi SoundCloud / Spotify / Zing MP3 phat nhac, Android gui broadcast kem audioSessionId rieng.
     * Gan Equalizer truc tiep vao sessionId do giup hoat dong on dinh ngay ca khi may chan Session 0.
     */
    fun attachExternalAppSession(sessionId: Int, packageName: String?) {
        if (!isExternalSession0 || sessionId <= 0) return
        if (packageName == appContext.packageName) return
        val ok = attachEffects(sessionId, allowVisualizer = false)
        if (ok) {
            _status.value = _status.value.copy(
                isGlobalSessionActive = true,
                session0BlockedReason = null,
                activeAudioSessionId = sessionId,
                externalPackageName = packageName,
                equalizerBandCount = activeEqBandCount()
            )
        }
    }

    fun detachExternalAppSession(sessionId: Int) {
        if (!isExternalSession0) return
        if (_status.value.activeAudioSessionId != sessionId) return
        // Quay lai du phong Session 0 khi app ngoai tam dung/dong phien
        val ok = attachEffects(0, allowVisualizer = false)
        _status.value = _status.value.copy(
            isGlobalSessionActive = true,
            session0BlockedReason = if (!ok) appContext.getString(R.string.tab2_session0_blocked) else null,
            activeAudioSessionId = if (ok) 0 else -1,
            externalPackageName = null,
            equalizerBandCount = activeEqBandCount()
        )
    }

    /**
     * Doc trang thai moi nhat tu EqStateHolder va nap xuong phan cung DSP:
     * - API 28+ (Android 9+): DynamicsProcessing (PostEq 5 dai + Limiter chong meo).
     * - API 26-27 (Android 8) hoac may chan DP: Equalizer (don vi millibel, 1 dB = 100 mB).
     */
    fun applyCurrentState() {
        val state = EqStateHolder.state.value
        val target5Db = state.effective5BandsDb()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing?.let { dp ->
                applyDynamicsProcessing(dp, state, target5Db)
            }
        }

        equalizer?.let { eq ->
            applyLegacyEqualizer(eq, state, target5Db)
        }

        bassBoost?.let { bb ->
            try {
                val active = state.eqEnabled && state.bassBoostPercent > 0
                bb.enabled = active
                if (bb.strengthSupported) {
                    val strength = (state.bassBoostPercent * 10).coerceIn(0, 1000).toShort()
                    bb.setStrength(strength)
                }
            } catch (e: Exception) {
                Log.w(TAG, "BassBoost apply failed: ${e.message}")
            }
            Unit
        }

        virtualizer?.let { virt ->
            try {
                val active = state.eqEnabled && state.virtualizerPercent > 0
                virt.enabled = active
                if (virt.strengthSupported) {
                    val strength = (state.virtualizerPercent * 10).coerceIn(0, 1000).toShort()
                    virt.setStrength(strength)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Virtualizer apply failed: ${e.message}")
            }
            Unit
        }
    }

    /** Thu gan Visualizer khi nguoi dung da cap quyen RECORD_AUDIO. */
    fun refreshVisualizerPermissionIfNeeded() {
        val sessionId = if (isExternalSession0) 0 else (mediaPlayer?.audioSessionId ?: return)
        if (visualizer == null && hasRecordAudioPermission() && sessionId > 0) {
            attachVisualizerSafely(sessionId)
        }
    }

    fun seekTo(positionMs: Int) {
        try {
            mediaPlayer?.seekTo(positionMs)
        } catch (_: Exception) {
        }
    }

    fun currentPositionMs(): Int = try {
        mediaPlayer?.currentPosition ?: 0
    } catch (_: Exception) {
        0
    }

    fun durationMs(): Int = try {
        mediaPlayer?.duration ?: 0
    } catch (_: Exception) {
        0
    }

    fun refreshOutputDeviceWarning() {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val hasHeadphones = outputs.any { dev ->
            when (dev.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> true
                else -> false
            }
        }
        EqStateHolder.update { it.copy(speakerWarning = !hasHeadphones) }
    }

    fun releaseAll() {
        pauseInternalPlayback()
        releaseEffects()
        releaseMediaPlayerOnly()
        isExternalSession0 = false
        EqStateHolder.update { it.copy(isPlaying = false, externalAppsEnabled = false) }
    }

    private fun prepareInternalSessionIfNeeded() {
        if (isExternalSession0) {
            isExternalSession0 = false
            EqForegroundService.stop(appContext)
            EqStateHolder.update { it.copy(externalAppsEnabled = false) }
        }
    }

    private fun startPreparedPlayback(mp: MediaPlayer, title: String) {
        requestAudioFocus()
        registerNoisyReceiver()
        refreshOutputDeviceWarning()
        mp.start()
        applyCurrentState()
        EqStateHolder.update { it.copy(isPlaying = true) }
        _status.value = _status.value.copy(
            trackTitle = title,
            isGlobalSessionActive = false,
            session0BlockedReason = null,
            activeAudioSessionId = mp.audioSessionId,
            externalPackageName = null,
            equalizerBandCount = activeEqBandCount()
        )
    }

    private fun resumeInternalPlayback() {
        val mp = mediaPlayer ?: return
        prepareInternalSessionIfNeeded()
        if (_status.value.activeAudioSessionId != mp.audioSessionId || !hasActiveEqEffect()) {
            attachEffects(mp.audioSessionId)
        }
        startPreparedPlayback(mp, currentTrackLabel.ifEmpty { sampleTracks.firstOrNull()?.title ?: "" })
    }

    private fun pauseInternalPlayback() {
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {
        }
        unregisterNoisyReceiver()
        abandonAudioFocus()
        EqStateHolder.update { it.copy(isPlaying = false) }
    }

    private fun attachEffects(sessionId: Int, allowVisualizer: Boolean = sessionId > 0): Boolean {
        releaseEffects()
        var eqOk = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            eqOk = attachDynamicsProcessingSafely(sessionId)
        }
        if (!eqOk) {
            eqOk = attachLegacyEqualizerSafely(sessionId)
        }

        try {
            bassBoost = BassBoost(EFFECT_PRIORITY, sessionId)
        } catch (e: Exception) {
            Log.w(TAG, "BassBoost init failed: ${e.message}")
            bassBoost = null
        }

        try {
            virtualizer = Virtualizer(EFFECT_PRIORITY, sessionId)
        } catch (e: Exception) {
            Log.w(TAG, "Virtualizer init failed: ${e.message}")
            virtualizer = null
        }

        // Visualizer chi gan tren phien noi bo va khi da co quyen RECORD_AUDIO de tranh crash
        if (allowVisualizer && sessionId > 0 && hasRecordAudioPermission()) {
            attachVisualizerSafely(sessionId)
        }

        if (eqOk) {
            applyCurrentState()
        }
        return eqOk
    }

    private fun attachVisualizerSafely(sessionId: Int) {
        try {
            visualizer?.release()
            val minSize = Visualizer.getCaptureSizeRange()[0]
            visualizer = Visualizer(sessionId).apply {
                captureSize = minSize
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        vis: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (waveform == null || waveform.isEmpty()) return
                        var sumSq = 0.0
                        for (b in waveform) {
                            val centered = (b.toInt() and 0xFF) - 128
                            sumSq += centered * centered
                        }
                        val rms = (sqrt(sumSq / waveform.size) / 128.0).toFloat().coerceIn(0f, 1f)
                        _visualizerLevel.value = rms
                    }

                    override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {}
                }, Visualizer.getMaxCaptureRate() / 2, true, false)
                enabled = true
            }
        } catch (e: Exception) {
            Log.w(TAG, "Visualizer init failed safely: ${e.message}")
            visualizer = null
        }
    }

    private fun releaseEffects() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {
        }
        visualizer = null
        _visualizerLevel.value = 0f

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

    private fun hasActiveEqEffect(): Boolean = dynamicsProcessing != null || equalizer != null

    private fun activeEqBandCount(): Int = when {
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
                4.0f,
                -1.0f,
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
        state: EqUiState,
        target5Db: FloatArray
    ) {
        try {
            dp.enabled = state.eqEnabled
            if (!state.eqEnabled) return
            for (i in 0 until DP_BAND_COUNT) {
                val gainDb = target5Db[i].coerceIn(-12f, 12f)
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
        state: EqUiState,
        target5Db: FloatArray
    ) {
        try {
            eq.enabled = state.eqEnabled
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

    private fun releaseMediaPlayerOnly() {
        unregisterNoisyReceiver()
        abandonAudioFocus()
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    private fun requestAudioFocus() {
        if (focusRequest == null) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
        }
        focusRequest?.let { audioManager.requestAudioFocus(it) }
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    }

    private fun registerNoisyReceiver() {
        if (noisyReceiverRegistered) return
        ContextCompat.registerReceiver(
            appContext,
            becomingNoisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisyReceiver() {
        if (!noisyReceiverRegistered) return
        try {
            appContext.unregisterReceiver(becomingNoisyReceiver)
        } catch (_: Exception) {
        }
        noisyReceiverRegistered = false
    }

    private fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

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

    private fun discoverSampleTracks(): List<SampleTrack> {
        return R.raw::class.java.fields.mapNotNull { field ->
            try {
                val id = field.getInt(null)
                val cleanTitle = field.name
                    .split('_')
                    .filter { it.isNotBlank() }
                    .joinToString(" ") { part ->
                        part.replaceFirstChar { ch -> ch.uppercase() }
                    }
                SampleTrack(resId = id, title = cleanTitle)
            } catch (_: Exception) {
                null
            }
        }.sortedBy { it.title }
    }

    companion object {
        private const val TAG = "SoundiffAudioEngine"
        private const val EFFECT_PRIORITY = 1000
        private const val DP_BAND_COUNT = 5
        private const val DP_CHANNEL_COUNT = 2
        private val REF_FREQS_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        private val DP_CUTOFFS_HZ = floatArrayOf(120f, 460f, 1800f, 7100f, 20000f)

        @Volatile
        private var instance: AudioEngine? = null

        fun getInstance(context: Context): AudioEngine {
            return instance ?: synchronized(this) {
                instance ?: AudioEngine(context).also { instance = it }
            }
        }
    }
}
