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
import android.os.SystemClock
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Foreground alarm service launched directly by AlarmManager.setAlarmClock() (or Test Alarm).
 * - Uses START_NOT_STICKY + stopSelfResult(lastStartId) + pendingDeliveryCount so a finishing
 *   alarm never kills a newly arriving alarm.
 * - Uses mediaPlayback foreground service type on Android 10+ for reliable alarm wakeup.
 * - Validates delivery timing via AlarmDeliveryValidator (waits out up to 5s early, posts a
 *   missed-alarm notification instead of ringing >10m late).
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
    private var pauseTimerJob: Job? = null
    private var isPaused: Boolean = false
    private var pauseEndsAtElapsedMillis: Long = 0L
    private var lastPhaseHint: String = PHASE_RINGING
    private var activeIsSnooze: Boolean = false
    private var activeIsTest: Boolean = false
    private var activeLabel: String = "WakeTFU!"
    private var activeSnoozeEnabled: Boolean = false
    private var activeNotificationId: Int = FALLBACK_NOTIFICATION_ID

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        ensureRingingChannel(this)

        when (intent?.action) {
            ACTION_PAUSE_RINGING -> {
                if (!isSessionActive || activeAlarmId <= 0L) {
                    stopSelfIfIdle()
                    return START_NOT_STICKY
                }
                val hint = intent.getStringExtra(EXTRA_PHASE_HINT)
                if (!hint.isNullOrBlank()) {
                    lastPhaseHint = hint
                } else if (lastPhaseHint == PHASE_RINGING) {
                    lastPhaseHint = PHASE_SCANNING
                }
                startPauseWindow()
            }

            ACTION_RESUME_RINGING -> {
                // Race-condition guard: ignore trailing resume commands after dismissal.
                if (!isSessionActive || activeAlarmId <= 0L) {
                    AlarmEventLog.record(this, "Ignored stale resume")
                    stopSelfIfIdle()
                    return START_NOT_STICKY
                }
                val hint = intent.getStringExtra(EXTRA_PHASE_HINT)
                if (!hint.isNullOrBlank()) {
                    lastPhaseHint = hint
                }
                resumeRingingNow(fromFocusLock = intent.getBooleanExtra(EXTRA_FROM_FOCUS_LOCK, false))
            }

            ACTION_STOP_RINGING -> {
                val stoppedId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, activeAlarmId)
                    .takeIf { it > 0L } ?: activeAlarmId
                activeDeliveryJob?.cancel()
                activeDeliveryJob = null
                pendingDeliveryCount = 0
                shutdownPlaybackAndSession()
                _stopEvents.tryEmit(stoppedId)
                stopSelfIfIdle()
                if (stoppedId > 0L) {
                    AlarmEventLog.record(this, "Stopped #$stoppedId")
                }
            }

            ACTION_QUIET_NOTIFICATION -> {
                if (isSessionActive && activeAlarmId > 0L) {
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(
                        activeNotificationId,
                        buildNotification(
                            alarmId = activeAlarmId,
                            label = activeLabel,
                            isTest = activeIsTest,
                            snoozeEnabled = activeSnoozeEnabled,
                            isSnooze = activeIsSnooze,
                            quiet = true
                        )
                    )
                } else {
                    stopSelfIfIdle()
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
        val openImmediately = intent.getBooleanExtra(AlarmScheduler.EXTRA_OPEN_IMMEDIATELY, false)
        val bundledLabel = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "WakeTFU!" } ?: "WakeTFU!"
        val bundledVibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val bundledSnoozeEnabled = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, false)
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)
        val notificationId = if (alarmId > 0L) alarmId.toInt() + 1000 else FALLBACK_NOTIFICATION_ID

        if (alarmId <= 0L) {
            stopSelfIfIdle()
            return
        }

        activeLabel = bundledLabel
        activeSnoozeEnabled = bundledSnoozeEnabled && !isSnooze
        activeNotificationId = notificationId
        val useQuietInitially = isTest || isAlarmScreenVisible

        // Acquire wake lock and enter foreground immediately (within Android's 5s FGS contract).
        AlarmWakeLock.acquire(this)
        startForegroundSafe(
            notificationId,
            buildNotification(
                alarmId = alarmId,
                label = bundledLabel,
                isTest = isTest,
                snoozeEnabled = activeSnoozeEnabled,
                isSnooze = isSnooze,
                quiet = useQuietInitially
            )
        )

        val nowMillis = System.currentTimeMillis()
        val deltaSec = if (scheduledAt > 0L) (nowMillis - scheduledAt) / 1000L else 0L
        val screenState = DeviceDiagnostics.currentScreenState(this)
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
                                openImmediately = openImmediately,
                                bundledLabel = bundledLabel,
                                bundledVibrate = bundledVibrate,
                                bundledSnoozeEnabled = bundledSnoozeEnabled,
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
                        openImmediately = openImmediately,
                        bundledLabel = bundledLabel,
                        bundledVibrate = bundledVibrate,
                        bundledSnoozeEnabled = bundledSnoozeEnabled,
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
        openImmediately: Boolean,
        bundledLabel: String,
        bundledVibrate: Boolean,
        bundledSnoozeEnabled: Boolean,
        notificationId: Int
    ) {
        isSessionActive = true
        activeAlarmId = alarmId
        shouldVibrate = bundledVibrate
        activeIsSnooze = isSnooze
        activeIsTest = isTest
        cancelPauseTimer()
        isPaused = false
        pauseEndsAtElapsedMillis = 0L
        lastPhaseHint = PHASE_RINGING
        publishPauseState()

        AlarmNotifications.cancelUpcomingNotification(this, alarmId)
        AlarmNotifications.cancelSnoozeNotification(this, alarmId)
        AlarmScheduler.clearSnoozeRecord(this, alarmId)

        forceMaxAlarmVolume()
        requestAlarmAudioFocus()
        startAudioWithFallback()
        if (shouldVibrate) startVibration()

        val launchFullScreen = isTest || openImmediately || DeviceDiagnostics.isDeviceLockedOrScreenOff(this)
        AlarmEventLog.record(
            this,
            "${if (isTest) "Test ring" else "Ringing"} #$alarmId (${if (launchFullScreen) "full" else "banner"})"
        )

        if (launchFullScreen) {
            AlarmWakeLock.acquireScreenWake(this)
            launchAlarmActivity(alarmId, isTest, isSnooze)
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
                val effectiveSnooze = alarm.snoozeEnabled && !isSnooze
                val bundledEffectiveSnooze = bundledSnoozeEnabled && !isSnooze
                if (title != bundledLabel || effectiveSnooze != bundledEffectiveSnooze) {
                    activeLabel = title
                    activeSnoozeEnabled = effectiveSnooze
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(
                        notificationId,
                        buildNotification(
                            alarmId = alarmId,
                            label = title,
                            isTest = false,
                            snoozeEnabled = effectiveSnooze,
                            isSnooze = isSnooze,
                            quiet = isAlarmScreenVisible
                        )
                    )
                }
            }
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

    private fun launchAlarmActivity(alarmId: Long, isTest: Boolean, isSnooze: Boolean) {
        val activityIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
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
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, notificationId, notification, fgsType)
        }.onFailure { err ->
            AlarmEventLog.record(this, "FGS start failed: ${err.javaClass.simpleName}")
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

    private fun startPauseWindow() {
        cancelPauseTimer()
        isPaused = true
        pauseEndsAtElapsedMillis = SystemClock.elapsedRealtime() + PAUSE_DURATION_MILLIS
        pausePlayback()
        publishPauseState()
        pauseTimerJob = serviceScope.launch {
            delay(PAUSE_DURATION_MILLIS)
            if (isSessionActive && isPaused && activeAlarmId > 0L) {
                AlarmEventLog.record(this@AlarmService, "Pause expired #$activeAlarmId")
                resumeRingingNow(fromFocusLock = false)
            }
        }
    }

    private fun resumeRingingNow(fromFocusLock: Boolean) {
        val wasPaused = isPaused
        cancelPauseTimer()
        isPaused = false
        pauseEndsAtElapsedMillis = 0L
        forceMaxAlarmVolume()
        requestAlarmAudioFocus()
        startAudioWithFallback()
        if (shouldVibrate) startVibration()
        publishPauseState()
        if (fromFocusLock && wasPaused && activeAlarmId > 0L) {
            AlarmEventLog.record(this, "Focus lock resumed #$activeAlarmId")
        }
    }

    private fun cancelPauseTimer() {
        pauseTimerJob?.cancel()
        pauseTimerJob = null
    }

    private fun publishPauseState() {
        _pauseState.value = PauseSnapshot(
            alarmId = activeAlarmId,
            isPaused = isPaused,
            pauseEndsAtElapsedMillis = pauseEndsAtElapsedMillis,
            hasActiveSession = isSessionActive,
            phaseHint = lastPhaseHint,
            isSnooze = activeIsSnooze,
            isTest = activeIsTest
        )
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
        cancelPauseTimer()
        isPaused = false
        pauseEndsAtElapsedMillis = 0L
        lastPhaseHint = PHASE_RINGING
        activeIsSnooze = false
        activeIsTest = false
        isSessionActive = false
        activeAlarmId = -1L
        publishPauseState()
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
                .setColor(AlarmNotifications.NOTIFICATION_ACCENT_COLOR)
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

    private fun buildNotification(
        alarmId: Long,
        label: String,
        isTest: Boolean,
        snoozeEnabled: Boolean,
        isSnooze: Boolean,
        quiet: Boolean = false
    ): Notification {
        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            if (alarmId > 0L) alarmId.toInt() + 2000 else FALLBACK_NOTIFICATION_ID + 1,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val channelId = if (quiet) CHANNEL_QUIET_ID else CHANNEL_ID
        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_alarm_notif)
            .setColor(AlarmNotifications.NOTIFICATION_ACCENT_COLOR)
            .setContentTitle(if (isTest) "Test · $label" else label)
            .setContentText(AlarmNotifications.formatRingingBannerText(snoozeEnabled))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(fullScreenPendingIntent)

        if (quiet) {
            builder.setSilent(true)
        } else {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        if (isTest) {
            val stopIntent = Intent(this, AlarmService::class.java).apply {
                action = ACTION_STOP_RINGING
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            }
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

    data class PauseSnapshot(
        val alarmId: Long = -1L,
        val isPaused: Boolean = false,
        val pauseEndsAtElapsedMillis: Long = 0L,
        val hasActiveSession: Boolean = false,
        val phaseHint: String = PHASE_RINGING,
        val isSnooze: Boolean = false,
        val isTest: Boolean = false
    )

    companion object {
        const val CHANNEL_ID = "waketfu_ringing_channel"
        const val CHANNEL_QUIET_ID = "waketfu_ringing_quiet_channel"
        const val MISSED_CHANNEL_ID = "waketfu_missed_alarm_channel"
        const val ACTION_START_RINGING = "com.waketfu.ACTION_START_RINGING"
        const val ACTION_PAUSE_RINGING = "com.waketfu.ACTION_PAUSE_RINGING"
        const val ACTION_RESUME_RINGING = "com.waketfu.ACTION_RESUME_RINGING"
        const val ACTION_STOP_RINGING = "com.waketfu.ACTION_STOP_RINGING"
        const val ACTION_QUIET_NOTIFICATION = "com.waketfu.ACTION_QUIET_NOTIFICATION"
        const val EXTRA_PHASE_HINT = "extra_phase_hint"
        const val EXTRA_FROM_FOCUS_LOCK = "extra_from_focus_lock"
        const val PHASE_RINGING = "RINGING"
        const val PHASE_SCANNING = "SCANNING"
        const val PHASE_MATH = "MATH"
        const val PAUSE_DURATION_MILLIS = 60_000L
        private const val FALLBACK_NOTIFICATION_ID = 900_001
        @Volatile
        var isAlarmScreenVisible: Boolean = false
        private val _stopEvents = MutableSharedFlow<Long>(extraBufferCapacity = 4)
        val stopEvents: SharedFlow<Long> = _stopEvents.asSharedFlow()
        private val _pauseState = MutableStateFlow(PauseSnapshot())
        val pauseState: StateFlow<PauseSnapshot> = _pauseState.asStateFlow()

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
            val quietChannel = NotificationChannel(
                CHANNEL_QUIET_ID,
                "${context.getString(R.string.alarm_channel_name)} (on screen)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps the active alarm alert quiet in the shade while the alarm screen is open."
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)
            manager.createNotificationChannel(quietChannel)
        }
    }
}
