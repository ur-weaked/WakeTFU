package com.waketfu.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.waketfu.WakeTFUApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Direct-Boot-aware broadcast receiver handling:
 * - 30-minute upcoming alarm notifications
 * - Active snooze cancellation from the snooze notification action button
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val alarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        if (alarmId <= 0L) return

        when (intent.action) {
            AlarmScheduler.ACTION_UPCOMING_REMINDER -> handleUpcomingReminder(app, intent, alarmId)
            AlarmScheduler.ACTION_CANCEL_SNOOZE -> handleCancelSnooze(app, intent, alarmId)
        }
    }

    private fun handleUpcomingReminder(app: Context, intent: Intent, alarmId: Long) {
        val scheduledAt = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, 0L)
        if (scheduledAt <= System.currentTimeMillis()) return
        val fallbackLabel = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL).orEmpty()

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

    private fun handleCancelSnooze(app: Context, intent: Intent, alarmId: Long) {
        AlarmScheduler.cancelSnooze(app, alarmId)
        AlarmEventLog.record(app, "Snooze ended #$alarmId (re-ringing)")

        // Re-open the ringing screen immediately so QR/math dismissal cannot be bypassed via the notification.
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "Alarm" } ?: "Alarm"
        val vibrate = intent.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val snoozeEnabled = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, true)
        val ringIntent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, true)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, false)
            putExtra(AlarmScheduler.EXTRA_OPEN_IMMEDIATELY, true)
            putExtra(AlarmScheduler.EXTRA_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, snoozeEnabled)
            putExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, System.currentTimeMillis())
        }
        runCatching { ContextCompat.startForegroundService(app, ringIntent) }
    }
}
