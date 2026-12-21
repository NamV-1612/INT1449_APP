package com.soundiff.app.audio

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaPlayer
import android.media.audiofx.AudioEffect
import android.media.audiofx.Visualizer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.soundiff.app.R
import com.soundiff.app.data.ListeningContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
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
        val context: ListeningContext,
        val bands5Db: List<Float>,
        val bassBoostPercent: Int,
        val virtualizerPercent: Int
    )

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var localPcmPlayer: LocalPcmPlayer? = null
    private val dspEffects = DspSessionEffects()
    private var visualizer: Visualizer? = null

    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private var currentSampleIndex = 0
    private var currentTrackLabel: String = ""
    private var isExternalSession0 = false
    private var internalPlayingSessionId = -1
    private var externalSessionId = -1
    private var externalSessionPackage: String? = null
    @Volatile
    private var hostForegroundReady = false
    @Volatile
    private var abTestBypass = false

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

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            refreshOutputDeviceWarning()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            refreshOutputDeviceWarning()
        }
    }

    private val externalSessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> attachExternalAppSession(sessionId, pkg)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> detachExternalAppSession(sessionId)
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val hasMedia = configs?.any { cfg ->
                cfg.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
            } == true
            onExternalPlaybackActivityDetected(hasMedia)
        }
    }

    init {
        runCatching {
            audioManager.registerAudioDeviceCallback(
                audioDeviceCallback,
                Handler(Looper.getMainLooper())
            )
            refreshOutputDeviceWarning()
        }
        runCatching {
            val filter = IntentFilter().apply {
                addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            }
            ContextCompat.registerReceiver(
                appContext,
                externalSessionReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
        }
        runCatching {
            audioManager.registerAudioPlaybackCallback(
                playbackCallback,
                Handler(Looper.getMainLooper())
            )
        }
        // Tu dong nap DSP moi khi EqStateHolder doi tu bat ky Tab nao (Tab 1 / Tab 2 / Tab 3 / A-B)
        engineScope.launch {
            EqStateHolder.state
                .distinctUntilChangedBy { st ->
                    DspSignature(
                        eqEnabled = st.eqEnabled,
                        context = st.context,
                        bands5Db = st.effective5BandsDb().toList(),
                        bassBoostPercent = st.bassBoostPercent,
                        virtualizerPercent = st.virtualizerPercent
                    )
                }
                .collect {
                    applyCurrentState()
                }
        }
        engineScope.launch {
            EqStateHolder.state
                .distinctUntilChangedBy { it.eqEnabled }
                .collect { st ->
                    syncExternalServiceWithMasterEq(st.eqEnabled)
                }
        }
    }

    /**
     * Bat/tat phat nhac mau noi bo (res/raw/).
     * Neu dang bat nhac may thi van co the pause/resume tai day.
     */
    fun togglePlayPauseSample() {
        val pcm = localPcmPlayer
        if (pcm != null) {
            if (pcm.isPlaying) {
                pauseInternalPlayback()
            } else {
                resumeInternalPlayback()
            }
            return
        }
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
        playRawResId(track.resId, track.title)
    }

    /** Phat truc tiep mot resource am thanh trong res/raw/ (dung cho tung buoc do gu A/B). */
    fun playRawResId(resId: Int, customTitle: String? = null) {
        val label = customTitle?.takeIf { it.isNotBlank() }
            ?: sampleTracks.firstOrNull { it.resId == resId }?.title
            ?: "Sample"

        prepareInternalSessionIfNeeded()
        releaseMediaPlayerOnly()

        try {
            val mp = MediaPlayer.create(appContext, resId)
            if (mp == null) {
                _status.value = _status.value.copy(trackTitle = "Audio error")
                return
            }
            mp.isLooping = true
            mediaPlayer = mp
            currentTrackLabel = label
            startPreparedPlayback(mp, label)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play raw track resId=$resId", e)
        }
    }

    /** Tam dung nhac mau noi bo neu dang phat (dung khi dong man hinh do gu A/B). */
    fun pauseIfPlaying() {
        if (localPcmPlayer?.isPlaying == true || mediaPlayer?.isPlaying == true) {
            pauseInternalPlayback()
        }
    }

    /** Chuyen sang bai nhac mau tiep theo trong res/raw/. */
    fun nextSample() {
        playSample(currentSampleIndex + 1)
    }

    /** Quay lai bai nhac mau truoc do trong res/raw/. */
    fun previousSample() {
        playSample(currentSampleIndex - 1)
    }

    /** Phat file MP3/M4A/FLAC/WAV chon tu may thong qua SAF Uri (giai ma PCM tranh Audio Offload max volume). */
    fun playUri(uri: Uri, displayName: String?) {
        prepareInternalSessionIfNeeded()
        releaseMediaPlayerOnly()

        val title = displayName?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.tab2_local_track_fallback)

        val pcm = LocalPcmPlayer(
            appContext = appContext,
            uri = uri,
            onSessionReady = { sessionId, _ ->
                if (localPcmPlayer != null) {
                    currentTrackLabel = title
                    onLocalPcmSessionReady(sessionId, title)
                }
            },
            onError = {
                if (localPcmPlayer != null) {
                    localPcmPlayer?.release()
                    localPcmPlayer = null
                    playUriFallbackMediaPlayer(uri, title)
                }
            }
        )
        localPcmPlayer = pcm
        currentTrackLabel = title
        _status.value = _status.value.copy(trackTitle = title)
        pcm.start()
    }

    private fun playUriFallbackMediaPlayer(uri: Uri, title: String) {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .build()

            val mp = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(appContext, uri)
                isLooping = true
                setOnPreparedListener { prepared ->
                    if (mediaPlayer === prepared) {
                        currentTrackLabel = title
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
     * Giu EqForegroundService song lien tuc khi EQ bat de tranh race condition huy nham EQ.
     */
    fun attachGlobalSession(enable: Boolean): Boolean {
        if (enable) {
            if (internalPlayingSessionId > 0) return true
            isExternalSession0 = true
            val targetSession = if (externalSessionId > 0) externalSessionId else 0
            val ok = attachEffects(targetSession, allowVisualizer = false)
            val blockedMsg = if (!ok && targetSession == 0) appContext.getString(R.string.tab2_session0_blocked) else null
            EqStateHolder.update { it.copy(externalAppsEnabled = true) }
            _status.value = _status.value.copy(
                isGlobalSessionActive = true,
                session0BlockedReason = blockedMsg,
                activeAudioSessionId = if (ok) targetSession else -1,
                externalPackageName = if (targetSession > 0) externalSessionPackage else null,
                equalizerBandCount = activeEqBandCount()
            )
            return ok
        } else {
            isExternalSession0 = false
            EqStateHolder.update { it.copy(externalAppsEnabled = false) }
            if (internalPlayingSessionId > 0) {
                return true
            }
            releaseEffects()
            _status.value = _status.value.copy(
                isGlobalSessionActive = false,
                session0BlockedReason = null,
                activeAudioSessionId = -1,
                externalPackageName = null,
                equalizerBandCount = 0
            )
            return true
        }
    }

    /**
     * Khi SoundCloud / Spotify / Zing MP3 phat nhac, Android gui broadcast kem audioSessionId rieng.
     * Gan Equalizer truc tiep vao sessionId do giup hoat dong on dinh ngay ca khi may chan Session 0.
     */
    fun attachExternalAppSession(sessionId: Int, packageName: String?) {
        if (sessionId <= 0 || packageName == appContext.packageName) return
        externalSessionId = sessionId
        externalSessionPackage = packageName
        if (internalPlayingSessionId > 0 || !EqStateHolder.state.value.eqEnabled || abTestBypass) return

        isExternalSession0 = true
        val ok = attachEffects(sessionId, allowVisualizer = false)
        if (ok) {
            EqStateHolder.update { it.copy(externalAppsEnabled = true) }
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
        if (externalSessionId == sessionId) {
            externalSessionId = -1
            externalSessionPackage = null
        }
        if (internalPlayingSessionId > 0) return
        if (!isExternalSession0 && _status.value.activeAudioSessionId != sessionId) return
        if (EqStateHolder.state.value.eqEnabled && !abTestBypass) {
            attachGlobalSession(true)
        }
    }

    fun onForegroundServiceStarted() {
        if (internalPlayingSessionId > 0 || !EqStateHolder.state.value.eqEnabled || abTestBypass) return
        if (_status.value.activeAudioSessionId <= 0 && !isExternalSession0) {
            attachGlobalSession(true)
        } else if (externalSessionId > 0 && _status.value.activeAudioSessionId != externalSessionId) {
            attachGlobalSession(true)
        }
    }

    fun onForegroundServiceStopped() {
        if (internalPlayingSessionId > 0) {
            isExternalSession0 = false
            EqStateHolder.update { it.copy(externalAppsEnabled = false) }
            return
        }
        attachGlobalSession(false)
    }

    fun onExternalPlaybackActivityDetected(hasActiveMedia: Boolean) {
        if (!hasActiveMedia || internalPlayingSessionId > 0 || externalSessionId > 0) return
        val st = EqStateHolder.state.value
        if (!st.eqEnabled || abTestBypass) return
        if (_status.value.activeAudioSessionId != 0 || !hasActiveEqEffect()) {
            attachGlobalSession(true)
        }
    }

    /** Tam tat DSP Session 0 khi mo man hinh Do gu A/B de tranh chong EQ kep. */
    fun setAbTestBypass(bypass: Boolean) {
        if (abTestBypass == bypass) return
        abTestBypass = bypass
        applyCurrentState()
        if (!bypass) {
            syncExternalServiceWithMasterEq(EqStateHolder.state.value.eqEnabled)
        }
    }

    /**
     * Doc trang thai moi nhat tu EqStateHolder va nap xuong phan cung DSP:
     * - API 28+ (Android 9+): DynamicsProcessing (PostEq 5 dai + Limiter chong meo).
     * - API 26-27 (Android 8) hoac may chan DP: Equalizer (don vi millibel, 1 dB = 100 mB).
     */
    fun applyCurrentState() {
        val state = EqStateHolder.state.value
        val target5Db = state.effective5BandsDb()
        dspEffects.apply(
            eqEnabled = state.eqEnabled && !abTestBypass,
            target5Db = target5Db,
            bassBoostPercent = state.bassBoostPercent,
            virtualizerPercent = state.virtualizerPercent,
            listeningContext = if (abTestBypass) ListeningContext.CUSTOM else state.context
        )
    }

    /**
     * Chỉ khởi chạy EqForegroundService khi Activity đã vào onStart() để tuân thủ
     * giới hạn ForegroundService trên Android 13/14 (Samsung OneUI / OEM).
     */
    fun onHostForeground() {
        hostForegroundReady = true
        syncExternalServiceWithMasterEq(EqStateHolder.state.value.eqEnabled)
    }

    /**
     * Đồng bộ EqForegroundService theo công tắc EQ chính (`eqEnabled`):
     * - Luôn giữ Service sống khi EQ bật để chạy Session 0, AudioPlaybackCallback và thanh thông báo 4 môi trường.
     */
    fun syncExternalServiceWithMasterEq(eqEnabled: Boolean = EqStateHolder.state.value.eqEnabled) {
        if (eqEnabled && !abTestBypass) {
            if (!hostForegroundReady) return
            try {
                EqForegroundService.start(appContext)
            } catch (e: Exception) {
                Log.w(TAG, "Cannot start EqForegroundService automatically: ${e.message}")
            }
        } else {
            isExternalSession0 = false
            runCatching { EqForegroundService.stop(appContext) }
            EqStateHolder.update { it.copy(externalAppsEnabled = false) }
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
        localPcmPlayer?.let { pcm ->
            pcm.seekTo(positionMs)
            return
        }
        try {
            mediaPlayer?.seekTo(positionMs)
        } catch (_: Exception) {
        }
    }

    fun currentPositionMs(): Int {
        localPcmPlayer?.let { return it.currentPositionMs() }
        return try {
            mediaPlayer?.currentPosition ?: 0
        } catch (_: Exception) {
            0
        }
    }

    fun durationMs(): Int {
        localPcmPlayer?.let { return it.durationMs() }
        return try {
            mediaPlayer?.duration ?: 0
        } catch (_: Exception) {
            0
        }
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
                AudioDeviceInfo.TYPE_USB_DEVICE -> true
                else -> (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    dev.type == AudioDeviceInfo.TYPE_HEARING_AID) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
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
        isExternalSession0 = false
        EqStateHolder.update { it.copy(externalAppsEnabled = false) }
    }

    private fun startPreparedPlayback(mp: MediaPlayer, title: String) {
        prepareInternalSessionIfNeeded()
        val sessionId = mp.audioSessionId
        internalPlayingSessionId = sessionId
        if (_status.value.activeAudioSessionId != sessionId || !hasActiveEqEffect()) {
            attachEffects(sessionId, allowVisualizer = sessionId > 0)
        }
        requestAudioFocus()
        registerNoisyReceiver()
        refreshOutputDeviceWarning()
        applyCurrentState()
        mp.start()
        EqStateHolder.update { it.copy(isPlaying = true) }
        _status.value = _status.value.copy(
            trackTitle = title,
            isGlobalSessionActive = false,
            session0BlockedReason = null,
            activeAudioSessionId = sessionId,
            externalPackageName = null,
            equalizerBandCount = activeEqBandCount()
        )
    }

    private fun onLocalPcmSessionReady(sessionId: Int, title: String) {
        prepareInternalSessionIfNeeded()
        internalPlayingSessionId = sessionId
        if (_status.value.activeAudioSessionId != sessionId || !hasActiveEqEffect()) {
            attachEffects(sessionId, allowVisualizer = sessionId > 0)
        }
        requestAudioFocus()
        registerNoisyReceiver()
        refreshOutputDeviceWarning()
        applyCurrentState()
        EqStateHolder.update { it.copy(isPlaying = true) }
        _status.value = _status.value.copy(
            trackTitle = title,
            isGlobalSessionActive = false,
            session0BlockedReason = null,
            activeAudioSessionId = sessionId,
            externalPackageName = null,
            equalizerBandCount = activeEqBandCount()
        )
    }

    private fun resumeInternalPlayback() {
        val pcm = localPcmPlayer
        if (pcm != null) {
            prepareInternalSessionIfNeeded()
            val sid = pcm.audioSessionId
            if (sid > 0) {
                internalPlayingSessionId = sid
                if (_status.value.activeAudioSessionId != sid || !hasActiveEqEffect()) {
                    attachEffects(sid, allowVisualizer = true)
                }
            }
            requestAudioFocus()
            registerNoisyReceiver()
            pcm.resume()
            applyCurrentState()
            EqStateHolder.update { it.copy(isPlaying = true) }
            return
        }
        val mp = mediaPlayer ?: return
        startPreparedPlayback(mp, currentTrackLabel.ifEmpty { sampleTracks.firstOrNull()?.title ?: "" })
    }

    private fun pauseInternalPlayback() {
        localPcmPlayer?.pause()
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {
        }
        internalPlayingSessionId = -1
        unregisterNoisyReceiver()
        abandonAudioFocus()
        EqStateHolder.update { it.copy(isPlaying = false) }
        if (EqStateHolder.state.value.eqEnabled && !abTestBypass) {
            attachGlobalSession(true)
            syncExternalServiceWithMasterEq(true)
        }
    }

    private fun attachEffects(sessionId: Int, allowVisualizer: Boolean = sessionId > 0): Boolean {
        releaseEffects()
        val eqOk = dspEffects.attach(sessionId)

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
        dspEffects.release()
    }

    private fun hasActiveEqEffect(): Boolean = dspEffects.hasActiveEq()

    private fun activeEqBandCount(): Int = dspEffects.activeEqBandCount()

    private fun releaseMediaPlayerOnly() {
        internalPlayingSessionId = -1
        unregisterNoisyReceiver()
        abandonAudioFocus()
        localPcmPlayer?.release()
        localPcmPlayer = null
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

        @Volatile
        private var instance: AudioEngine? = null

        fun getInstance(context: Context): AudioEngine {
            return instance ?: synchronized(this) {
                instance ?: AudioEngine(context).also { instance = it }
            }
        }
    }
}
