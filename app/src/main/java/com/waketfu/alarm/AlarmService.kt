package com.waketfu.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.waketfu.R
import com.waketfu.WakeTFUApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground alarm service for WakeTFU.
 * - Starts audio, vibration, and full-screen notification immediately using bundled Intent extras
 *   (no blocking Room DB wait before ringing).
 * - Holds a partial WakeLock for the full ringing session and requests transient alarm AudioFocus.
 * - Guards ACTION_RESUME_RINGING with isSessionActive so a stale pause-timer callback can never
 *   restart audio after dismissal.
 */
class AlarmService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var previousAlarmVolume: Int? = null
    private var shouldVibrate: Boolean = true
    private var isSessionActive: Boolean = false
    private var activeAlarmId: Long = -1L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()

        when (intent?.action) {
            ACTION_PAUSE_RINGING -> {
                if (!isSessionActive) return START_NOT_STICKY
                pausePlayback()
                return START_STICKY
            }

            ACTION_RESUME_RINGING -> {
                // Critical race-condition guard: ignore trailing resume commands after dismissal.
                if (!isSessionActive || activeAlarmId <= 0L) {
                    AlarmEventLog.record(this, "Ignored stale resume")
                    return START_NOT_STICKY
                }
                forceMaxAlarmVolume()
                requestAlarmAudioFocus()
                startAudioWithFallback()
                if (shouldVibrate) startVibration()
                return START_STICKY
            }

            ACTION_STOP_RINGING -> {
                val stoppedId = activeAlarmId
                isSessionActive = false
                activeAlarmId = -1L
                stopPlaybackAndRestoreVolume()
                AlarmWakeLock.release()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                if (stoppedId > 0L) {
                    AlarmEventLog.record(this, "Stopped #$stoppedId")
                }
                return START_NOT_STICKY
            }

            ACTION_START_RINGING -> {
                val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
                val bundledLabel = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "WakeTFU!" } ?: "WakeTFU!"
                val bundledVibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
                val notificationId = if (alarmId > 0L) alarmId.toInt() + 1000 else FALLBACK_NOTIFICATION_ID

                if (alarmId <= 0L) {
                    isSessionActive = false
                    activeAlarmId = -1L
                    stopPlaybackAndRestoreVolume()
                    AlarmWakeLock.release()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }

                // Mark session active and hold wake lock immediately.
                AlarmWakeLock.acquire(this)
                isSessionActive = true
                activeAlarmId = alarmId
                shouldVibrate = bundledVibrate

                startForegroundSafe(
                    notificationId,
                    buildNotification(alarmId = alarmId, label = bundledLabel, isTest = isTest)
                )

                // Start ringing immediately without blocking on a Room DB query.
                forceMaxAlarmVolume()
                requestAlarmAudioFocus()
                startAudioWithFallback()
                if (shouldVibrate) startVibration()
                AlarmEventLog.record(this, if (isTest) "Test ring #$alarmId" else "Ringing #$alarmId")

                launchAlarmActivity(alarmId, isTest)

                // Background sanity check: update label or stop if the alarm was deleted/disabled right as it fired.
                if (!isTest) {
                    val app = application as WakeTFUApp
                    serviceScope.launch {
                        val alarm = runCatching { app.repository.getAlarm(alarmId) }.getOrNull()
                        if (!isSessionActive || activeAlarmId != alarmId) return@launch
                        if (alarm == null || (!isSnooze && !alarm.enabled)) {
                            AlarmEventLog.record(this@AlarmService, "Cancelled #$alarmId (disabled/deleted)")
                            isSessionActive = false
                            activeAlarmId = -1L
                            stopPlaybackAndRestoreVolume()
                            AlarmWakeLock.release()
                            stopForeground(STOP_FOREGROUND_REMOVE)
                            stopSelf()
                            return@launch
                        }
                        shouldVibrate = alarm.vibrate
                        val title = alarm.label.ifBlank { "WakeTFU!" }
                        if (title != bundledLabel) {
                            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            manager.notify(notificationId, buildNotification(alarmId, title, isTest = false))
                        }
                    }
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        isSessionActive = false
        activeAlarmId = -1L
        stopPlaybackAndRestoreVolume()
        AlarmWakeLock.release()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun launchAlarmActivity(alarmId: Long, isTest: Boolean) {
        val activityIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
        }
        runCatching { startActivity(activityIntent) }
            .onFailure { err ->
                AlarmEventLog.record(this, "Activity launch deferred: ${err.javaClass.simpleName}")
            }
    }

    private fun forceMaxAlarmVolume() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (previousAlarmVolume == null) {
            previousAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        }
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        // Strict "Total Silence" DND can throw SecurityException without notification policy access
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVolume, 0)
        }
    }

    private fun restorePreviousAlarmVolume() {
        val saved = previousAlarmVolume ?: return
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching {
            audioManager.setStreamVolume(AudioManager.STREAM_ALARM, saved, 0)
        }
        previousAlarmVolume = null
    }

    private fun requestAlarmAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioFocusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonAlarmAudioFocus() {
        val req = audioFocusRequest ?: return
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { audioManager.abandonAudioFocusRequest(req) }
        audioFocusRequest = null
    }

    private fun startForegroundSafe(notificationId: Int, notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    notificationId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    notificationId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(notificationId, notification)
            }
        } catch (err: Exception) {
            AlarmEventLog.record(this, "FGS fallback: ${err.javaClass.simpleName}")
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        notificationId,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(notificationId, notification)
                }
            }
        }
    }

    private fun startAudioWithFallback() {
        if (mediaPlayer?.isPlaying == true) return
        val existing = mediaPlayer
        if (existing != null) {
            val restarted = runCatching {
                existing.start()
                true
            }.getOrDefault(false)
            if (restarted) return
            runCatching { existing.release() }
            mediaPlayer = null
        }

        val candidates = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ).distinct()

        for (uri in candidates) {
            val started = runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(this@AlarmService, uri)
                    setVolume(1f, 1f)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                true
            }.onFailure { err ->
                AlarmEventLog.record(this, "Audio try failed: ${err.javaClass.simpleName}")
            }.getOrDefault(false)
            if (started) return
        }
        AlarmEventLog.record(this, "No playable alarm sound found")
    }

    private fun pausePlayback() {
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
        runCatching { vibrator?.cancel() }
    }

    private fun startVibration() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        vibrator = vib
        if (vib.hasVibrator()) {
            vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 700), 0))
        }
    }

    private fun stopPlaybackAndRestoreVolume() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        abandonAlarmAudioFocus()
        restorePreviousAlarmVolume()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.alarm_channel_description)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(alarmId: Long, label: String, isTest: Boolean): Notification {
        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            if (alarmId > 0L) alarmId.toInt() + 2000 else FALLBACK_NOTIFICATION_ID + 1,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notif)
            .setContentTitle(if (isTest) "Test · $label" else label)
            .setContentText("Tap to open alarm and scan QR to stop")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)

        if (isTest) {
            val stopIntent = Intent(this, AlarmService::class.java).apply { action = ACTION_STOP_RINGING }
            val stopPending = PendingIntent.getService(
                this,
                FALLBACK_NOTIFICATION_ID + 2,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop test", stopPending)
        }

        return builder.build()
    }

    companion object {
        const val CHANNEL_ID = "waketfu_ringing_channel"
        const val ACTION_START_RINGING = "com.waketfu.ACTION_START_RINGING"
        const val ACTION_PAUSE_RINGING = "com.waketfu.ACTION_PAUSE_RINGING"
        const val ACTION_RESUME_RINGING = "com.waketfu.ACTION_RESUME_RINGING"
        const val ACTION_STOP_RINGING = "com.waketfu.ACTION_STOP_RINGING"
        private const val FALLBACK_NOTIFICATION_ID = 900_001
    }
}
