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
import android.media.audiofx.AudioEffect
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.soundiff.app.MainActivity
import com.soundiff.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * ForegroundService giu bo EQ cho ung dung ngoai:
 * - Gan Global Session 0 (audioSessionId = 0) voi priority cao.
 * - Dong thoi lang nghe OPEN_AUDIO_EFFECT_CONTROL_SESSION de bat dung sessionId rieng
 *   khi SoundCloud / Spotify / Zing MP3 bat dau phat nhac.
 */
class EqForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateObserveJob: Job? = null
    private var receiverRegistered = false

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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        registerExternalSessionReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Phai goi startForeground ngay khi nhan lenh tu startForegroundService (Android 8+)
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )

        if (intent?.action == ACTION_STOP) {
            stopSelfAndRelease()
            return START_NOT_STICKY
        }

        val engine = AudioEngine.getInstance(this)
        engine.attachGlobalSession(true)
        startObservingEqState(engine)
        return START_STICKY
    }

    private fun startObservingEqState(engine: AudioEngine) {
        if (stateObserveJob?.isActive == true) return
        stateObserveJob = serviceScope.launch {
            EqStateHolder.state.collect {
                engine.applyCurrentState()
            }
        }
    }

    private fun registerExternalSessionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(
            this,
            externalSessionReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterExternalSessionReceiver() {
        if (!receiverRegistered) return
        try {
            unregisterReceiver(externalSessionReceiver)
        } catch (_: Exception) {
        }
        receiverRegistered = false
    }

    private fun stopSelfAndRelease() {
        stateObserveJob?.cancel()
        AudioEngine.getInstance(this).attachGlobalSession(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stateObserveJob?.cancel()
        unregisterExternalSessionReceiver()
        AudioEngine.getInstance(this).attachGlobalSession(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.tab2_notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.tab2_notif_text)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, EqForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.tab2_notif_text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.tab2_notif_stop),
                stopPending
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "soundiff_session0"
        private const val NOTIFICATION_ID = 2026
        private const val ACTION_START = "com.soundiff.app.action.START_SESSION0"
        private const val ACTION_STOP = "com.soundiff.app.action.STOP_SESSION0"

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
