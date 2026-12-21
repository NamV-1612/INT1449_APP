package com.soundiff.app.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.soundiff.app.MainActivity
import com.soundiff.app.R
import com.soundiff.app.data.HeadphoneRepository
import com.soundiff.app.data.ListeningContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * ForegroundService giữ bộ EQ thống nhất cho ứng dụng:
 * - Gắn Global Session 0 + AudioPlaybackCallback + OPEN_AUDIO_EFFECT_CONTROL_SESSION.
 * - Hiển thị thanh thông báo chỉnh nhanh 4 môi trường nghe (RemoteViews an toàn đa ROM + fallback).
 */
class EqForegroundService : Service() {

    private data class NotifUiKey(
        val context: ListeningContext,
        val eqEnabled: Boolean,
        val headphoneName: String?,
        val basicSummary: String
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var audioManager: AudioManager
    private var receiverRegistered = false
    private var playbackCallbackRegistered = false
    private var pulseJob: Job? = null
    @Volatile
    private var usePulseFrame = false

    private val externalSessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            val engine = AudioEngine.getInstance(this@EqForegroundService)

            when (action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    engine.attachExternalAppSession(sessionId, pkg)
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    engine.detachExternalAppSession(sessionId)
                }
            }
        }
    }

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val hasMedia = configs?.any { cfg ->
                cfg.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
            } == true
            AudioEngine.getInstance(this@EqForegroundService)
                .onExternalPlaybackActivityDetected(hasMedia)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        registerExternalSessionReceiver()
        registerPlaybackCallback()

        serviceScope.launch {
            EqStateHolder.state
                .distinctUntilChangedBy { st ->
                    val b = st.displayedBasicOffsets()
                    NotifUiKey(
                        context = st.context,
                        eqEnabled = st.eqEnabled,
                        headphoneName = st.selectedHeadphone?.name,
                        basicSummary = String.format(
                            Locale.US,
                            "%+.1f/%+.1f/%+.1f",
                            b.getOrElse(0) { 0f },
                            b.getOrElse(1) { 0f },
                            b.getOrElse(2) { 0f }
                        )
                    )
                }
                .collect { st ->
                    if (st.eqEnabled) {
                        postNotificationUpdate()
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startForegroundSafely()) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_STOP -> {
                HeadphoneRepository.saveEqEnabled(this, false)
                EqStateHolder.update { it.copy(eqEnabled = false) }
                stopSelfAndRelease()
                return START_NOT_STICKY
            }
            ACTION_SET_CONTEXT -> {
                val ctxName = intent.getStringExtra(EXTRA_CONTEXT)
                val targetContext = ListeningContext.entries.firstOrNull { it.name == ctxName }
                if (targetContext != null) {
                    HeadphoneRepository.saveListeningContext(this, targetContext)
                    HeadphoneRepository.saveEqEnabled(this, true)
                    EqStateHolder.update { it.copy(context = targetContext, eqEnabled = true) }
                    triggerWavePulseEffect()
                }
            }
        }

        val engine = AudioEngine.getInstance(this)
        engine.onForegroundServiceStarted()
        val hasActiveMedia = runCatching {
            audioManager.activePlaybackConfigurations.any {
                it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA
            }
        }.getOrDefault(false)
        engine.onExternalPlaybackActivityDetected(hasActiveMedia)
        return START_STICKY
    }

    private fun startForegroundSafely(): Boolean {
        val richOk = runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildRichNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
            true
        }.getOrElse { err ->
            Log.w(TAG, "Rich foreground notification rejected, using fallback: ${err.message}")
            false
        }
        if (richOk) return true

        return runCatching {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                buildMinimalFallbackNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
            true
        }.getOrElse { err ->
            Log.w(TAG, "Fallback foreground service start blocked safely: ${err.message}")
            false
        }
    }

    private fun triggerWavePulseEffect() {
        pulseJob?.cancel()
        pulseJob = serviceScope.launch {
            usePulseFrame = true
            postNotificationUpdate()
            delay(280L)
            usePulseFrame = false
            postNotificationUpdate()
        }
    }

    private fun registerExternalSessionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                externalSessionReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
    }

    private fun unregisterExternalSessionReceiver() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(externalSessionReceiver) }
        receiverRegistered = false
    }

    private fun registerPlaybackCallback() {
        if (playbackCallbackRegistered) return
        runCatching {
            audioManager.registerAudioPlaybackCallback(
                playbackCallback,
                Handler(Looper.getMainLooper())
            )
            playbackCallbackRegistered = true
        }
    }

    private fun unregisterPlaybackCallback() {
        if (!playbackCallbackRegistered) return
        runCatching { audioManager.unregisterAudioPlaybackCallback(playbackCallback) }
        playbackCallbackRegistered = false
    }

    private fun stopSelfAndRelease() {
        AudioEngine.getInstance(this).onForegroundServiceStopped()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        pulseJob?.cancel()
        serviceScope.cancel()
        unregisterPlaybackCallback()
        unregisterExternalSessionReceiver()
        AudioEngine.getInstance(this).onForegroundServiceStopped()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.tab2_notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.tab2_notif_text)
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun postNotificationUpdate() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val postedRich = runCatching {
            manager.notify(NOTIFICATION_ID, buildRichNotification())
            true
        }.getOrDefault(false)
        if (!postedRich) {
            runCatching {
                manager.notify(NOTIFICATION_ID, buildMinimalFallbackNotification())
            }
        }
    }

    private fun buildRichNotification(): Notification {
        val openPending = buildOpenAppPendingIntent()
        val state = EqStateHolder.state.value
        val activeContext = state.context
        val hpName = state.selectedHeadphone?.name ?: getString(R.string.app_name)
        val contextLabel = getString(contextLabelRes(activeContext))
        val basic = state.displayedBasicOffsets()
        val eqSummary = String.format(
            Locale.US,
            "%s · %s (%+.1f / %+.1f / %+.1f dB)",
            hpName,
            contextLabel,
            basic.getOrElse(0) { 0f },
            basic.getOrElse(1) { 0f },
            basic.getOrElse(2) { 0f }
        )

        val isNight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val subInk = if (isNight) COLOR_DARK_SUB else COLOR_LIGHT_SUB
        val chipMutedInk = if (isNight) COLOR_DARK_TEXT else COLOR_LIGHT_TEXT

        val remoteViews = RemoteViews(packageName, R.layout.notification_context_bar).apply {
            setImageViewResource(
                R.id.notif_iv_wave,
                if (usePulseFrame) R.drawable.ic_notif_wave_pulse else R.drawable.ic_notif_wave
            )
            setTextViewText(R.id.notif_tv_status, eqSummary)
            setTextColor(R.id.notif_tv_status, subInk)
            setOnClickPendingIntent(R.id.notif_btn_off, buildStopPendingIntent())

            listOf(
                Triple(R.id.notif_ctx_custom, ListeningContext.CUSTOM, 10),
                Triple(R.id.notif_ctx_night, ListeningContext.NIGHT, 11),
                Triple(R.id.notif_ctx_street, ListeningContext.STREET, 12),
                Triple(R.id.notif_ctx_fps, ListeningContext.FPS, 13)
            ).forEach { (viewId, ctx, reqCode) ->
                val isSelected = ctx == activeContext
                setInt(
                    viewId,
                    "setBackgroundResource",
                    if (isSelected) R.drawable.bg_notif_ctx_active else R.drawable.bg_notif_ctx_normal
                )
                setTextColor(viewId, if (isSelected) Color.WHITE else chipMutedInk)
                setOnClickPendingIntent(viewId, buildSetContextPendingIntent(ctx, reqCode))
            }
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_wave)
            .setColor(COLOR_COPPER_ACCENT)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_status_fmt, hpName, contextLabel))
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .build()
    }

    private fun buildMinimalFallbackNotification(): Notification {
        val state = EqStateHolder.state.value
        val hpName = state.selectedHeadphone?.name ?: getString(R.string.app_name)
        val contextLabel = getString(contextLabelRes(state.context))
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_wave)
            .setColor(COLOR_COPPER_ACCENT)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_status_fmt, hpName, contextLabel))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(buildOpenAppPendingIntent())
            .addAction(0, getString(R.string.notif_turn_off_eq), buildStopPendingIntent())
            .build()
    }

    private fun buildOpenAppPendingIntent(): PendingIntent {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildStopPendingIntent(): PendingIntent {
        val stopIntent = Intent(this, EqForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        return PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildSetContextPendingIntent(ctx: ListeningContext, requestCode: Int): PendingIntent {
        val intent = Intent(this, EqForegroundService::class.java).apply {
            action = ACTION_SET_CONTEXT
            putExtra(EXTRA_CONTEXT, ctx.name)
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun contextLabelRes(ctx: ListeningContext): Int = when (ctx) {
        ListeningContext.CUSTOM -> R.string.tab1_profile_custom
        ListeningContext.NIGHT -> R.string.tab1_profile_night
        ListeningContext.STREET -> R.string.tab1_profile_street
        ListeningContext.FPS -> R.string.tab1_profile_fps
    }

    companion object {
        private const val TAG = "EqForegroundService"
        private const val CHANNEL_ID = "soundiff_eq_bar"
        private const val NOTIFICATION_ID = 2026
        private const val ACTION_START = "com.soundiff.app.action.START_SESSION0"
        private const val ACTION_STOP = "com.soundiff.app.action.STOP_SESSION0"
        private const val ACTION_SET_CONTEXT = "com.soundiff.app.action.SET_CONTEXT"
        private const val EXTRA_CONTEXT = "extra_listening_context"

        private const val COLOR_COPPER_ACCENT = 0xFFA77962.toInt()
        private const val COLOR_LIGHT_TEXT = 0xFF4A4641.toInt()
        private const val COLOR_LIGHT_SUB = 0xFF6E6963.toInt()
        private const val COLOR_DARK_TEXT = 0xFFEDEAE4.toInt()
        private const val COLOR_DARK_SUB = 0xFFB8BCC6.toInt()

        fun start(context: Context) {
            val intent = Intent(context, EqForegroundService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, EqForegroundService::class.java))
        }
    }
}
