package com.waketfu.alarm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.waketfu.R

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return

        // Hold a partial wake lock immediately so the CPU cannot stall between broadcast return and AlarmService start.
        AlarmWakeLock.acquire(context)

        val isSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: "WakeTFU!"
        val hour = intent.getIntExtra(AlarmScheduler.EXTRA_HOUR, 4)
        val minute = intent.getIntExtra(AlarmScheduler.EXTRA_MINUTE, 0)
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)
        val deltaSec = if (scheduledAt > 0L) (System.currentTimeMillis() - scheduledAt) / 1000L else 0L

        AlarmEventLog.record(
            context,
            "Receiver fired #$alarmId (${if (deltaSec >= 0) "+${deltaSec}s" else "${deltaSec}s"})"
        )

        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
            putExtra(AlarmScheduler.EXTRA_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_HOUR, hour)
            putExtra(AlarmScheduler.EXTRA_MINUTE, minute)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
        }

        try {
            ContextCompat.startForegroundService(context, serviceIntent)
        } catch (err: Exception) {
            AlarmEventLog.record(context, "FGS start failed #$alarmId: ${err.javaClass.simpleName}")
            postFallbackNotification(context, alarmId, label)
            AlarmWakeLock.release()
        }
    }

    private fun postFallbackNotification(context: Context, alarmId: Long, label: String) {
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val fallbackChannelId = "waketfu_fallback_alarm_channel"
            val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val channel = NotificationChannel(
                fallbackChannelId,
                "Fallback alarm alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.alarm_channel_description)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                enableVibration(true)
                if (alarmSound != null) {
                    setSound(
                        alarmSound,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
            }
            manager.createNotificationChannel(channel)

            val launchIntent = Intent(context, AlarmActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            }
            val pending = PendingIntent.getActivity(
                context,
                alarmId.toInt() + 4000,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, fallbackChannelId)
                .setSmallIcon(R.drawable.ic_alarm_notif)
                .setContentTitle(label)
                .setContentText("Tap to open alarm")
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setFullScreenIntent(pending, true)
                .setContentIntent(pending)
                .build()
            manager.notify(alarmId.toInt() + 1000, notification)
        }
    }
}
