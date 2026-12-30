package com.waketfu.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.waketfu.MainActivity
import com.waketfu.R
import com.waketfu.data.SettingsStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Centralized notification helper for WakeTFU! upcoming and active snooze alerts.
 * All ID ranges are offset per alarm ID to avoid collisions with active ringing or missed alerts.
 */
object AlarmNotifications {
    const val UPCOMING_CHANNEL_ID = "waketfu_upcoming_channel"
    const val SNOOZE_CHANNEL_ID = "waketfu_snooze_channel"
    const val NOTIFICATION_ACCENT_COLOR = 0xFF2452B3.toInt()

    private const val UPCOMING_OFFSET = 8000
    private const val SNOOZE_OFFSET = 9000

    private val fmt12 = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
    private val fmt24 = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    fun ensureUpcomingChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            UPCOMING_CHANNEL_ID,
            "Upcoming alarms",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Quiet reminder shown 30 minutes before an enabled alarm rings."
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun ensureSnoozeChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            SNOOZE_CHANNEL_ID,
            "Active snooze",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Shows when an alarm is snoozed with a button to cancel the snooze."
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun showUpcomingNotification(
        context: Context,
        alarmId: Long,
        label: String,
        triggerMillis: Long
    ) {
        if (alarmId <= 0L) return
        runCatching {
            ensureUpcomingChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val timeText = formatClockTime(context, triggerMillis)
            val subtext = UpcomingAlarmCalculator.formatSubtext(label, timeText)
            val openPending = PendingIntent.getActivity(
                context,
                alarmId.toInt() + UPCOMING_OFFSET,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // Informational only — no Skip/Dismiss action so the 1-hour QR/math lock stays enforced.
            val notification = NotificationCompat.Builder(context, UPCOMING_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm_notif)
                .setColor(NOTIFICATION_ACCENT_COLOR)
                .setContentTitle("Upcoming Alarm")
                .setContentText(subtext)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setSilent(true)
                .setContentIntent(openPending)
                .build()
            manager.notify(alarmId.toInt() + UPCOMING_OFFSET, notification)
        }
    }

    fun cancelUpcomingNotification(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(alarmId.toInt() + UPCOMING_OFFSET)
        }
    }

    fun showSnoozeNotification(
        context: Context,
        alarmId: Long,
        label: String,
        triggerMillis: Long,
        vibrate: Boolean = true
    ) {
        if (alarmId <= 0L) return
        runCatching {
            ensureSnoozeChannel(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val timeText = formatClockTime(context, triggerMillis)
            val displayLabel = label.ifBlank { "Alarm" }
            val openPending = PendingIntent.getActivity(
                context,
                alarmId.toInt() + SNOOZE_OFFSET,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val cancelIntent = buildCancelSnoozeIntent(context, alarmId, displayLabel, vibrate)
            val cancelPending = PendingIntent.getActivity(
                context,
                (alarmId.toInt() * 10) + 4,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, SNOOZE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_alarm_notif)
                .setColor(NOTIFICATION_ACCENT_COLOR)
                .setContentTitle("Snoozed until $timeText")
                .setContentText(displayLabel)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setSilent(true)
                .setContentIntent(openPending)
                .addAction(0, "Tap to stop now", cancelPending)
                .build()
            manager.notify(alarmId.toInt() + SNOOZE_OFFSET, notification)
        }
    }

    fun buildCancelSnoozeIntent(
        context: Context,
        alarmId: Long,
        label: String,
        vibrate: Boolean
    ): Intent = Intent(context, AlarmActivity::class.java).apply {
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION
        )
        putExtra(AlarmActivity.EXTRA_CANCEL_SNOOZE, true)
        putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
        putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, true)
        putExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        putExtra(AlarmScheduler.EXTRA_LABEL, label.ifBlank { "Alarm" })
        putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
        putExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, false)
    }

    fun cancelSnoozeNotification(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        runCatching {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(alarmId.toInt() + SNOOZE_OFFSET)
        }
    }

    fun cancelAllForAlarm(context: Context, alarmId: Long) {
        cancelUpcomingNotification(context, alarmId)
        cancelSnoozeNotification(context, alarmId)
    }

    fun formatClockTime(context: Context, triggerMillis: Long): String {
        val zoned = Instant.ofEpochMilli(triggerMillis).atZone(ZoneId.systemDefault())
        val formatter = if (SettingsStore.readUse24HourFormat(context)) fmt24 else fmt12
        return formatter.format(zoned)
    }

    fun formatRingingBannerText(snoozeEnabled: Boolean): String =
        if (snoozeEnabled) "Tap to stop or snooze" else "Tap to stop"
}
