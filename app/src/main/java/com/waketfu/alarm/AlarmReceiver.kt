package com.waketfu.alarm

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.waketfu.R
import com.waketfu.WakeTFUApp
import com.waketfu.data.RepeatMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Direct-Boot-aware broadcast receiver handling:
 * - Alarm wake-ups from AlarmManager.setAlarmClock() (with audible fallback if FGS start fails)
 * - 1-hour upcoming alarm notifications
 * - Active snooze cancellation from the snooze notification action button
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return

        when (intent.action) {
            AlarmService.ACTION_START_RINGING -> handleStartRinging(app, intent, alarmId)
            AlarmScheduler.ACTION_UPCOMING_REMINDER -> handleUpcomingReminder(app, intent, alarmId)
            AlarmScheduler.ACTION_CANCEL_SNOOZE -> handleCancelSnooze(app, alarmId)
        }
    }

    private fun handleStartRinging(app: Context, intent: Intent, alarmId: Long) {
        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "WakeTFU!" } ?: "WakeTFU!"
        val hour = intent.getIntExtra(AlarmScheduler.EXTRA_HOUR, 4)
        val minute = intent.getIntExtra(AlarmScheduler.EXTRA_MINUTE, 0)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)

        // Clear any pending status notifications as ringing begins.
        AlarmNotifications.cancelUpcomingNotification(app, alarmId)
        AlarmNotifications.cancelSnoozeNotification(app, alarmId)

        val lockedOrScreenOff = isDeviceLockedOrScreenOff(app)
        AlarmWakeLock.acquire(app)
        if (lockedOrScreenOff) {
            AlarmWakeLock.acquireScreenWake(app)
        }

        val nowMillis = System.currentTimeMillis()
        val deltaSec = if (scheduledAt > 0L) (nowMillis - scheduledAt) / 1000L else 0L
        val screenState = currentScreenState(app)
        AlarmEventLog.record(
            app,
            "Alarm bcast #$alarmId (${if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"}, $screenState)"
        )

        val serviceIntent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
            putExtra(AlarmScheduler.EXTRA_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_HOUR, hour)
            putExtra(AlarmScheduler.EXTRA_MINUTE, minute)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, scheduledAt)
        }

        val startError = runCatching {
            ContextCompat.startForegroundService(app, serviceIntent)
        }.exceptionOrNull()

        if (startError != null) {
            AlarmEventLog.record(app, "FGS blocked #$alarmId: ${startError.javaClass.simpleName}")
            triggerFallbackAlarm(app, alarmId, label, isTest, launchDirectly = lockedOrScreenOff)
        }
    }

    private fun handleUpcomingReminder(app: Context, intent: Intent, alarmId: Long) {
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)
        if (scheduledAt <= System.currentTimeMillis()) return
        val fallbackLabel = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "WakeTFU!" } ?: "WakeTFU!"

        val pendingResult = goAsync()
        val wakeApp = app as? WakeTFUApp
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                val alarm = runCatching { wakeApp?.repository?.getAlarm(alarmId) }.getOrNull()
                if (alarm != null && alarm.enabled) {
                    val label = alarm.label.ifBlank { fallbackLabel }
                    AlarmNotifications.showUpcomingNotification(app, alarmId, label, scheduledAt)
                    AlarmEventLog.record(app, "Upcoming #$alarmId (${AlarmNotifications.formatClockTime(app, scheduledAt)})")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleCancelSnooze(app: Context, alarmId: Long) {
        AlarmScheduler.cancelSnooze(app, alarmId)
        AlarmEventLog.record(app, "Snooze cancelled #$alarmId")

        val pendingResult = goAsync()
        val wakeApp = app as? WakeTFUApp
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                val alarm = runCatching { wakeApp?.repository?.getAlarm(alarmId) }.getOrNull()
                if (alarm != null) {
                    if (alarm.repeatModeEnum() == RepeatMode.ONCE) {
                        wakeApp?.repository?.setAlarmEnabled(alarm.id, false)
                        AlarmScheduler.cancelAlarm(app, alarm.id)
                    } else if (alarm.enabled) {
                        AlarmScheduler.scheduleAlarm(app, alarm)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive == true
        val locked = km?.isKeyguardLocked == true
        return !interactive || locked
    }

    private fun currentScreenState(context: Context): String {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive == true
        val locked = km?.isKeyguardLocked == true
        return when {
            !interactive -> "screen=off"
            locked -> "screen=locked"
            else -> "screen=on"
        }
    }

    private fun triggerFallbackAlarm(
        context: Context,
        alarmId: Long,
        label: String,
        isTest: Boolean,
        launchDirectly: Boolean
    ) {
        val activityIntent = Intent(context, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
        }

        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val channel = NotificationChannel(
                FALLBACK_CHANNEL_ID,
                "Emergency alarm alert",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Audible backup alert if background service launch is blocked."
                setSound(alarmUri, audioAttrs)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }
            manager.createNotificationChannel(channel)

            val fullScreenPending = PendingIntent.getActivity(
                context,
                alarmId.toInt() + 7000,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, FALLBACK_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm_notif)
                .setContentTitle(label)
                .setContentText("Tap to open alarm and scan QR to stop")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setFullScreenIntent(fullScreenPending, true)
                .setContentIntent(fullScreenPending)
                .build()
            manager.notify(alarmId.toInt() + 7000, notification)
        }

        if (launchDirectly) {
            runCatching { context.startActivity(activityIntent) }
        }
    }

    companion object {
        const val FALLBACK_CHANNEL_ID = "waketfu_fallback_alarm_channel"
    }
}
