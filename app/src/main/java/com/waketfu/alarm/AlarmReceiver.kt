package com.waketfu.alarm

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

/**
 * Direct-Boot-aware high-priority broadcast receiver invoked by AlarmManager.setAlarmClock().
 *
 * Using PendingIntent.getBroadcast() with FLAG_RECEIVER_FOREGROUND instead of
 * PendingIntent.getForegroundService() ensures Android 12-15 and OEM standby managers
 * deliver the alarm on time while granting the transient background-allowlist token to
 * launch AlarmService safely. If starting the foreground service is ever blocked, it falls
 * back immediately to an audible CATEGORY_ALARM full-screen notification and direct Activity start.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmService.ACTION_START_RINGING) return

        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return

        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "WakeTFU!" } ?: "WakeTFU!"
        val hour = intent.getIntExtra(AlarmScheduler.EXTRA_HOUR, 4)
        val minute = intent.getIntExtra(AlarmScheduler.EXTRA_MINUTE, 0)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)

        // Hold CPU and display wakeup locks across the broadcast -> foreground service handoff.
        AlarmWakeLock.acquire(app)
        AlarmWakeLock.acquireScreenWake(app)

        val nowMillis = System.currentTimeMillis()
        val deltaSec = if (scheduledAt > 0L) (nowMillis - scheduledAt) / 1000L else 0L
        val interactive = (app.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == true
        AlarmEventLog.record(
            app,
            "Alarm bcast #$alarmId (${if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"}, screen=${if (interactive) "on" else "off"})"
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
            triggerFallbackAlarm(app, alarmId, label, isTest)
        }
    }

    private fun triggerFallbackAlarm(context: Context, alarmId: Long, label: String, isTest: Boolean) {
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

        runCatching { context.startActivity(activityIntent) }
    }

    companion object {
        const val FALLBACK_CHANNEL_ID = "waketfu_fallback_alarm_channel"
    }
}
