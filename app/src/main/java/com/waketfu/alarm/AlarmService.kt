package com.waketfu.alarm

import android.app.KeyguardManager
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
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.waketfu.MainActivity
import com.waketfu.R
import com.waketfu.WakeTFUApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground alarm service started by AlarmReceiver (or Test Alarm).
 * - Uses START_NOT_STICKY + stopSelfResult(lastStartId) + pendingDeliveryCount so a finishing
 *   alarm never kills a newly arriving alarm.
 * - Uses systemExempted + mediaPlayback foreground service types on Android 14+ (falling back
 *   safely to mediaPlayback if needed) for maximum reliability under strict OEM standby rules.
 * - Validates delivery timing via AlarmDeliveryValidator (waits out up to 5s early, posts a
 *   missed-alarm notification instead of ringing >60m late).
 * - Starts audio, vibration, and full-screen notification immediately using bundled Intent extras.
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
    private var lastStartId: Int = 0
    private var pendingDeliveryCount: Int = 0
    private var activeDeliveryJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        ensureRingingChannel(this)

        when (intent?.action) {
            ACTION_PAUSE_RINGING -> {
                if (!isSessionActive) {
                    stopSelfIfIdle()
                    return START_NOT_STICKY
                }
                pausePlayback()
            }

            ACTION_RESUME_RINGING -> {
                // Race-condition guard: ignore trailing resume commands after dismissal.
                if (!isSessionActive || activeAlarmId <= 0L) {
                    AlarmEventLog.record(this, "Ignored stale resume")
                    stopSelfIfIdle()
                    return START_NOT_STICKY
                }
                forceMaxAlarmVolume()
                requestAlarmAudioFocus()
                startAudioWithFallback()
                if (shouldVibrate) startVibration()
            }

            ACTION_STOP_RINGING -> {
                val stoppedId = activeAlarmId
                activeDeliveryJob?.cancel()
                activeDeliveryJob = null
                pendingDeliveryCount = 0
                shutdownPlaybackAndSession()
                stopSelfIfIdle()
                if (stoppedId > 0L) {
                    AlarmEventLog.record(this, "Stopped #$stoppedId")
                }
            }

            ACTION_START_RINGING -> handleStartRinging(intent)

            else -> stopSelfIfIdle()
        }

        return START_NOT_STICKY
    }

    private fun handleStartRinging(intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        val bundledLabel = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "WakeTFU!" } ?: "WakeTFU!"
        val bundledVibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)
        val notificationId = if (alarmId > 0L) alarmId.toInt() + 1000 else FALLBACK_NOTIFICATION_ID

        if (alarmId <= 0L) {
            stopSelfIfIdle()
            return
        }

        // Acquire wake lock and enter foreground immediately (within Android's 5s FGS contract).
        AlarmWakeLock.acquire(this)
        startForegroundSafe(
            notificationId,
            buildNotification(alarmId = alarmId, label = bundledLabel, isTest = isTest)
        )

        val nowMillis = System.currentTimeMillis()
        val deltaSec = if (scheduledAt > 0L) (nowMillis - scheduledAt) / 1000L else 0L
        val screenState = currentScreenState()
        AlarmEventLog.record(
            this,
            "${if (isTest) "Test wake" else "Alarm wake"} #$alarmId (${if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"}, $screenState)"
        )

        when (val verdict = AlarmDeliveryValidator.validate(scheduledAt, nowMillis, isTest)) {
            is AlarmDeliveryValidator.Verdict.StopEarly -> {
                AlarmEventLog.record(this, "Stopped early #$alarmId (${verdict.reason})")
                if (verdict.isMissed) {
                    postMissedAlarmNotification(alarmId, bundledLabel)
                }
                stopSelfIfIdle()
            }

            is AlarmDeliveryValidator.Verdict.Ring -> {
                if (verdict.waitMillis > 0L) {
                    pendingDeliveryCount += 1
                    activeDeliveryJob?.cancel()
                    activeDeliveryJob = serviceScope.launch {
                        try {
                            delay(verdict.waitMillis)
                            beginRingingSession(
                                alarmId = alarmId,
                                isSnooze = isSnooze,
                                isTest = isTest,
                                bundledLabel = bundledLabel,
                                bundledVibrate = bundledVibrate,
                                notificationId = notificationId
                            )
                        } finally {
                            pendingDeliveryCount = (pendingDeliveryCount - 1).coerceAtLeast(0)
                            activeDeliveryJob = null
                        }
                    }
                } else {
                    beginRingingSession(
                        alarmId = alarmId,
                        isSnooze = isSnooze,
                        isTest = isTest,
                        bundledLabel = bundledLabel,
                        bundledVibrate = bundledVibrate,
                        notificationId = notificationId
                    )
                }
            }
        }
    }

    private fun beginRingingSession(
        alarmId: Long,
        isSnooze: Boolean,
        isTest: Boolean,
        bundledLabel: String,
        bundledVibrate: Boolean,
        notificationId: Int
    ) {
        isSessionActive = true
        activeAlarmId = alarmId
        shouldVibrate = bundledVibrate

        AlarmNotifications.cancelUpcomingNotification(this, alarmId)
        AlarmNotifications.cancelSnoozeNotification(this, alarmId)

        forceMaxAlarmVolume()
        requestAlarmAudioFocus()
        startAudioWithFallback()
        if (shouldVibrate) startVibration()

        val launchFullScreen = isTest || isDeviceLockedOrScreenOff()
        AlarmEventLog.record(
            this,
            "${if (isTest) "Test ring" else "Ringing"} #$alarmId (${if (launchFullScreen) "full" else "banner"})"
        )

        if (launchFullScreen) {
            AlarmWakeLock.acquireScreenWake(this)
            launchAlarmActivity(alarmId, isTest)
        }

        // Background sanity check against device-protected Room DB (no blocking wait before ringing).
        if (!isTest) {
            val app = application as WakeTFUApp
            serviceScope.launch {
                val alarm = runCatching { app.repository.getAlarm(alarmId) }.getOrNull()
                if (!isSessionActive || activeAlarmId != alarmId) return@launch
                if (alarm == null || (!isSnooze && !alarm.enabled)) {
                    AlarmEventLog.record(this@AlarmService, "Cancelled #$alarmId (disabled/deleted)")
                    shutdownPlaybackAndSession()
                    stopSelfIfIdle()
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

    private fun isDeviceLockedOrScreenOff(): Boolean {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive == true
        val locked = km?.isKeyguardLocked == true
        return !interactive || locked
    }

    private fun currentScreenState(): String {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive == true
        val locked = km?.isKeyguardLocked == true
        return when {
            !interactive -> "screen=off"
            locked -> "screen=locked"
            else -> "screen=on"
        }
    }

    override fun onDestroy() {
        activeDeliveryJob?.cancel()
        activeDeliveryJob = null
        pendingDeliveryCount = 0
        shutdownPlaybackAndSession()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun launchAlarmActivity(alarmId: Long, isTest: Boolean) {
        val activityIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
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
        val fgsType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            else -> 0
        }
        val err = runCatching {
            ServiceCompat.startForeground(this, notificationId, notification, fgsType)
        }.exceptionOrNull()
        if (err != null) {
            // Retry with mediaPlayback alone if systemExempted is ever rejected by the OS.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                runCatching {
                    ServiceCompat.startForeground(
                        this,
                        notificationId,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                }.onFailure { fallbackErr ->
                    AlarmEventLog.record(this, "FGS start failed: ${fallbackErr.javaClass.simpleName}")
                }
            } else {
                AlarmEventLog.record(this, "FGS start failed: ${err.javaClass.simpleName}")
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

    private fun shutdownPlaybackAndSession() {
        val endingAlarmId = activeAlarmId
        isSessionActive = false
        activeAlarmId = -1L
        if (endingAlarmId > 0L) {
            AlarmNotifications.cancelFallbackNotification(this, endingAlarmId)
        }
        stopPlaybackAndRestoreVolume()
        AlarmWakeLock.release()
    }

    private fun stopSelfIfIdle() {
        if (isSessionActive || pendingDeliveryCount > 0) return
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelfResult(lastStartId)
    }

    private fun stopPlaybackAndRestoreVolume() {
        val player = mediaPlayer
        mediaPlayer = null
        runCatching { player?.stop() }
        runCatching { player?.release() }
        runCatching { vibrator?.cancel() }
        vibrator = null
        abandonAlarmAudioFocus()
        restorePreviousAlarmVolume()
    }

    private fun postMissedAlarmNotification(alarmId: Long, label: String) {
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                MISSED_CHANNEL_ID,
                "Missed alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when an alarm was delayed by the system."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)

            val openIntent = PendingIntent.getActivity(
                this,
                alarmId.toInt() + 5000,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(this, MISSED_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm_notif)
                .setContentTitle("Missed alarm · $label")
                .setContentText("Your phone delayed this alarm past its window.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()
            manager.notify(alarmId.toInt() + 5000, notification)
        }
    }

    private fun buildNotification(alarmId: Long, label: String, isTest: Boolean): Notification {
        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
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
        const val MISSED_CHANNEL_ID = "waketfu_missed_alarm_channel"
        const val ACTION_START_RINGING = "com.waketfu.ACTION_START_RINGING"
        const val ACTION_PAUSE_RINGING = "com.waketfu.ACTION_PAUSE_RINGING"
        const val ACTION_RESUME_RINGING = "com.waketfu.ACTION_RESUME_RINGING"
        const val ACTION_STOP_RINGING = "com.waketfu.ACTION_STOP_RINGING"
        private const val FALLBACK_NOTIFICATION_ID = 900_001

        fun ensureRingingChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.alarm_channel_description)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)
        }
    }
}
