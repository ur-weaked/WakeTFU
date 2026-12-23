package com.waketfu.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.waketfu.WakeTFUApp
import com.waketfu.data.RepeatMode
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
            AlarmScheduler.ACTION_CANCEL_SNOOZE -> handleCancelSnooze(app, alarmId)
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
                        AlarmScheduler.cancelAlarm(app, alarm.id)
                        if (alarm.deleteAfterRinging) {
                            wakeApp?.repository?.deleteAlarm(alarm)
                        } else {
                            wakeApp?.repository?.setAlarmEnabled(alarm.id, false)
                        }
                    } else if (alarm.enabled) {
                        AlarmScheduler.scheduleAlarm(app, alarm)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
