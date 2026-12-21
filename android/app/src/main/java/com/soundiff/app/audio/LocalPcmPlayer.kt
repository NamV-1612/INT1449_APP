package com.soundiff.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Bộ phát nhạc chọn từ máy dạng PCM thuần (`MediaExtractor` + `MediaCodec` + `AudioTrack`).
 * Giải mã nén (MP3/M4A/AAC/FLAC/OGG) ra PCM trên `MixerThread` thay vì đường Compressed Audio Offload
 * của phần cứng — giúp nút âm lượng `STREAM_MUSIC` và `DynamicsProcessing` hoạt động chính xác như file WAV.
 */
internal class LocalPcmPlayer(
    private val appContext: Context,
    private val uri: Uri,
    private val onSessionReady: (sessionId: Int, durationMs: Int) -> Unit,
    private val onError: (Throwable) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateLock = Object()

    @Volatile
    private var released = false

    @Volatile
    private var playing = false

    @Volatile
    private var pendingSeekUs = -1L

    @Volatile
    private var durationMsCached = 0

    @Volatile
    private var currentSampleRate = 44100

    @Volatile
    private var anchorTimeUs = 0L

    @Volatile
    private var headFramesAtAnchor = 0L

    private var audioTrack: AudioTrack? = null
    private var decodeThread: Thread? = null

    val isPlaying: Boolean
        get() = playing && !released

    val audioSessionId: Int
        get() = audioTrack?.audioSessionId ?: -1

    fun start() {
        if (released || decodeThread != null) return
        playing = true
        decodeThread = Thread({ runDecodeLoop() }, "soundiff-pcm-player").apply {
            isDaemon = true
            start()
        }
    }

    fun pause() {
        synchronized(stateLock) {
            if (!playing) return
            playing = false
            runCatching { audioTrack?.pause() }
            stateLock.notifyAll()
        }
    }

    fun resume() {
        synchronized(stateLock) {
            if (released || playing) return
            playing = true
            runCatching { audioTrack?.play() }
            stateLock.notifyAll()
        }
    }

    fun seekTo(positionMs: Int) {
        val clampedMs = positionMs.coerceIn(0, durationMsCached.coerceAtLeast(0))
        pendingSeekUs = clampedMs.toLong() * 1000L
        anchorTimeUs = pendingSeekUs
        synchronized(stateLock) {
            stateLock.notifyAll()
        }
    }

    fun currentPositionMs(): Int {
        val pending = pendingSeekUs
        if (pending >= 0L) return (pending / 1000L).toInt()
        val track = audioTrack ?: return 0
        val headFrames = track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        val elapsedFrames = (headFrames - headFramesAtAnchor).coerceAtLeast(0L)
        val posMs = ((anchorTimeUs + elapsedFrames * 1_000_000L / currentSampleRate.coerceAtLeast(8000)) / 1000L).toInt()
        val dur = durationMsCached
        return if (dur > 0) posMs.coerceIn(0, dur) else posMs.coerceAtLeast(0)
    }

    fun durationMs(): Int = durationMsCached

    fun release() {
        released = true
        playing = false
        synchronized(stateLock) {
            runCatching { audioTrack?.pause() }
            stateLock.notifyAll()
        }
        decodeThread?.let { t ->
            if (Thread.currentThread() !== t) {
                runCatching { t.join(350L) }
            }
        }
        decodeThread = null
        synchronized(stateLock) {
            releaseTrackOnly()
        }
    }

    private fun runDecodeLoop() {
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        var notifiedReady = false
        try {
            extractor = MediaExtractor().apply { setDataSource(appContext, uri, null) }
            val trackIdx = findAudioTrackIndex(extractor)
            require(trackIdx >= 0) { "No audio track found in $uri" }
            extractor.selectTrack(trackIdx)

            val inputFormat = extractor.getTrackFormat(trackIdx)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: error("Missing MIME type for $uri")
            durationMsCached = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                (inputFormat.getLong(MediaFormat.KEY_DURATION) / 1000L).toInt().coerceAtLeast(0)
            } else {
                0
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(inputFormat, null, null, 0)
                start()
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var inputEos = false
            var announcedSession = -1

            while (!released) {
                waitIfPaused()
                if (released) break

                val seekTarget = pendingSeekUs
                if (seekTarget >= 0L) {
                    extractor.seekTo(seekTarget, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    codec.flush()
                    synchronized(stateLock) {
                        runCatching { audioTrack?.flush() }
                        headFramesAtAnchor = audioTrack?.playbackHeadPosition?.toLong()?.and(0xFFFFFFFFL) ?: 0L
                        anchorTimeUs = seekTarget
                    }
                    inputEos = false
                    pendingSeekUs = -1L
                }

                if (!inputEos) {
                    val inIdx = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputEos = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newSession = ensureAudioTrackForFormat(codec.outputFormat)
                        if (newSession > 0 && newSession != announcedSession) {
                            announcedSession = newSession
                            notifiedReady = true
                            notifySessionReadyAndPlay(newSession)
                        }
                    }
                    outIdx >= 0 -> {
                        if (audioTrack == null) {
                            val newSession = ensureAudioTrackForFormat(codec.outputFormat)
                            if (newSession > 0 && newSession != announcedSession) {
                                announcedSession = newSession
                                notifiedReady = true
                                notifySessionReadyAndPlay(newSession)
                            }
                        }
                        if (bufferInfo.size > 0 && !released) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                writeDecodedBuffer(outBuf, bufferInfo)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)

                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 && !released) {
                            // Lặp lại bài nhạc giống MediaPlayer.isLooping = true
                            extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                            codec.flush()
                            headFramesAtAnchor = audioTrack?.playbackHeadPosition?.toLong()?.and(0xFFFFFFFFL) ?: 0L
                            anchorTimeUs = 0L
                            inputEos = false
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (!released) {
                Log.w(TAG, "PCM decode fallback needed for $uri: ${t.message}")
                if (!notifiedReady) {
                    mainHandler.post { onError(t) }
                }
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor?.release() }
            synchronized(stateLock) {
                releaseTrackOnly()
            }
        }
    }

    private fun waitIfPaused() {
        synchronized(stateLock) {
            while (!released && !playing && pendingSeekUs < 0L) {
                runCatching { stateLock.wait(250L) }
            }
        }
    }

    private fun ensureAudioTrackForFormat(format: MediaFormat): Int {
        val sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192000)
        } else {
            44100
        }
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
        } else {
            2
        }
        val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }
        val channelMask = if (channels == 1) {
            AudioFormat.CHANNEL_OUT_MONO
        } else {
            AudioFormat.CHANNEL_OUT_STEREO
        }
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, encoding)
            .coerceAtLeast(4096)
        val bufferSize = (minBuf * 2).coerceAtLeast(8192)

        val audioFormat = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .setEncoding(encoding)
            .build()

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val newTrack = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(audioFormat)
            .setBufferSizeInBytes(bufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        synchronized(stateLock) {
            releaseTrackOnly()
            currentSampleRate = sampleRate
            headFramesAtAnchor = 0L
            audioTrack = newTrack
        }
        return newTrack.audioSessionId
    }

    private fun notifySessionReadyAndPlay(sessionId: Int) {
        if (released) return
        val latch = CountDownLatch(1)
        mainHandler.post {
            try {
                if (!released) {
                    onSessionReady(sessionId, durationMsCached)
                }
            } finally {
                latch.countDown()
            }
        }
        runCatching { latch.await(300L, TimeUnit.MILLISECONDS) }
        synchronized(stateLock) {
            if (!released && playing) {
                runCatching { audioTrack?.play() }
            }
        }
    }

    private fun writeDecodedBuffer(outBuf: ByteBuffer, info: MediaCodec.BufferInfo) {
        outBuf.position(info.offset)
        outBuf.limit(info.offset + info.size)
        while (!released && outBuf.hasRemaining()) {
            waitIfPaused()
            if (released || pendingSeekUs >= 0L) break
            val track = audioTrack ?: break
            val written = track.write(outBuf, outBuf.remaining(), AudioTrack.WRITE_BLOCKING)
            if (written <= 0) break
        }
    }

    private fun releaseTrackOnly() {
        val old = audioTrack ?: return
        audioTrack = null
        runCatching { old.pause() }
        runCatching { old.flush() }
        runCatching { old.stop() }
        runCatching { old.release() }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)
            if (mime != null && mime.startsWith("audio/")) return i
        }
        return -1
    }

    companion object {
        private const val TAG = "LocalPcmPlayer"
        private const val TIMEOUT_US = 10_000L
    }
}
