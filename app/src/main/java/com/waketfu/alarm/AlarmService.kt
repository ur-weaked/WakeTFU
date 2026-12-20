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
 * - Forces STREAM_ALARM to 100% volume whenever ringing/resuming.
 * - Restores the user's previous alarm volume cleanly on dismissal or teardown.
 * - Supports ACTION_PAUSE_RINGING / ACTION_RESUME_RINGING for the 1-minute QR/math grace timer.
 */
class AlarmService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var previousAlarmVolume: Int? = null
    private var shouldVibrate: Boolean = true
    private var activeAlarmId: Long = -1L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()

        when (intent?.action) {
            ACTION_PAUSE_RINGING -> {
                pausePlayback()
                return START_STICKY
            }

            ACTION_RESUME_RINGING -> {
                forceMaxAlarmVolume()
                startAudio()
                if (shouldVibrate) startVibration()
                return START_STICKY
            }

            ACTION_STOP_RINGING -> {
                stopPlaybackAndRestoreVolume()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_RINGING -> {
                val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
                val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
                val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
                val notificationId = if (alarmId > 0L) alarmId.toInt() + 1000 else FALLBACK_NOTIFICATION_ID

                startForegroundSafe(
                    notificationId,
                    buildNotification(alarmId = alarmId, label = "WakeTFU!", isTest = isTest)
                )

                if (alarmId <= 0L) {
                    stopPlaybackAndRestoreVolume()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return START_NOT_STICKY
                }

                activeAlarmId = alarmId
                val app = application as WakeTFUApp
                serviceScope.launch {
                    val alarm = app.repository.getAlarm(alarmId)
                    if (alarm == null || (!isTest && !isSnooze && !alarm.enabled)) {
                        stopPlaybackAndRestoreVolume()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        return@launch
                    }

                    shouldVibrate = alarm.vibrate
                    val title = alarm.label.ifBlank { "WakeTFU!" }
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(notificationId, buildNotification(alarmId, title, isTest))

                    forceMaxAlarmVolume()
                    startAudio()
                    if (shouldVibrate) startVibration()

                    val activityIntent = Intent(this@AlarmService, AlarmActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                        putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
                        putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
                    }
                    startActivity(activityIntent)
                }
            }
        }

        return START_STICKY
    }

    override fun onDestroy() {
        stopPlaybackAndRestoreVolume()
        serviceScope.cancel()
        super.onDestroy()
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

    private fun startForegroundSafe(notificationId: Int, notification: Notification) {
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

    private fun startAudio() {
        if (mediaPlayer?.isPlaying == true) return
        val existing = mediaPlayer
        if (existing != null) {
            runCatching {
                existing.start()
                return
            }
        }

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: return

        runCatching {
            mediaPlayer = MediaPlayer().apply {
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
        }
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
        restorePreviousAlarmVolume()
        activeAlarmId = -1L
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_alarm_notif)
            .setContentTitle(label)
            .setContentText("Tap Stop to scan QR and dismiss")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .build()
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
