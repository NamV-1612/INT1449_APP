package com.soundiff.app.ui.soundtest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import androidx.annotation.RawRes
import androidx.core.content.ContextCompat
import com.soundiff.app.audio.DspSessionEffects
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Trinh phat am thanh doc lap hoan toan cho man hinh Do gu A/B.
 * Khong dung chung MediaPlayer hay EqStateHolder voi Tab 2 de tranh xung dot trang thai & Session 0.
 */
class SoundTestAudioPlayer(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val dsp = DspSessionEffects()

    private var mediaPlayer: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false

    private var currentBands5Db = FloatArray(5)
    private var currentBassBoost = 0
    private var currentVirtualizer = 0
    private var currentResId: Int = 0

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                pause()
            }
        }
    }

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            pause()
        }
    }

    fun playRaw(@RawRes resId: Int) {
        val existing = mediaPlayer
        if (existing != null && currentResId == resId) {
            if (!existing.isPlaying) {
                startPrepared(existing)
            }
            return
        }

        releasePlayerOnly()
        currentResId = resId

        try {
            val mp = MediaPlayer.create(appContext, resId) ?: return
            mp.isLooping = true
            mediaPlayer = mp
            dsp.attach(mp.audioSessionId)
            applyCurrentPreview()
            startPrepared(mp)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play A/B raw sample resId=$resId", e)
            _isPlaying.value = false
        }
    }

    fun pause() {
        try {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        } catch (_: Exception) {
        }
        unregisterNoisy()
        abandonFocus()
        _isPlaying.value = false
    }

    fun updatePreview(bands5Db: FloatArray, bassBoostPercent: Int, virtualizerPercent: Int) {
        currentBands5Db = bands5Db.copyOf()
        currentBassBoost = bassBoostPercent.coerceIn(0, 100)
        currentVirtualizer = virtualizerPercent.coerceIn(0, 100)
        applyCurrentPreview()
    }

    fun release() {
        pause()
        releasePlayerOnly()
        currentResId = 0
    }

    private fun startPrepared(mp: MediaPlayer) {
        requestFocus()
        registerNoisy()
        mp.start()
        applyCurrentPreview()
        _isPlaying.value = true
    }

    private fun applyCurrentPreview() {
        if (dsp.hasActiveEq()) {
            dsp.apply(
                eqEnabled = true,
                target5Db = currentBands5Db,
                bassBoostPercent = currentBassBoost,
                virtualizerPercent = currentVirtualizer
            )
        }
    }

    private fun releasePlayerOnly() {
        dsp.release()
        unregisterNoisy()
        abandonFocus()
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

    private fun requestFocus() {
        if (focusRequest == null) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
        }
        focusRequest?.let { audioManager.requestAudioFocus(it) }
    }

    private fun abandonFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    }

    private fun registerNoisy() {
        if (noisyReceiverRegistered) return
        ContextCompat.registerReceiver(
            appContext,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        noisyReceiverRegistered = true
    }

    private fun unregisterNoisy() {
        if (!noisyReceiverRegistered) return
        try {
            appContext.unregisterReceiver(noisyReceiver)
        } catch (_: Exception) {
        }
        noisyReceiverRegistered = false
    }

    companion object {
        private const val TAG = "SoundTestAudioPlayer"
    }
}
