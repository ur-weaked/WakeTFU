package com.waketfu.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.waketfu.MainActivity
import com.waketfu.data.AlarmEntity
import com.waketfu.domain.AlarmScheduleCalculator
import java.time.ZonedDateTime

object AlarmScheduler {
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_IS_TEST = "extra_is_test"

    fun scheduleAlarm(context: Context, alarm: AlarmEntity, now: ZonedDateTime = ZonedDateTime.now()): Long? {
        if (!alarm.enabled || alarm.id <= 0L) {
            cancelAlarm(context, alarm.id)
            return null
        }
        val next = AlarmScheduleCalculator.getNextOccurrence(alarm, now) ?: run {
            cancelAlarm(context, alarm.id)
            return null
        }
        val triggerMillis = next.toInstant().toEpochMilli()
        setExactAlarm(context, alarm.id, triggerMillis, isSnooze = false)
        return triggerMillis
    }

    fun scheduleSnooze(context: Context, alarmId: Long, minutes: Int) {
        val triggerMillis = System.currentTimeMillis() + minutes.coerceAtLeast(1) * 60_000L
        setExactAlarm(context, alarmId, triggerMillis, isSnooze = true)
    }

    fun cancelAlarm(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        manager.cancel(buildReceiverIntent(context, alarmId, isSnooze = false))
        manager.cancel(buildReceiverIntent(context, alarmId, isSnooze = true))
    }

    private fun setExactAlarm(context: Context, alarmId: Long, triggerMillis: Long, isSnooze: Boolean) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val operation = buildReceiverIntent(context, alarmId, isSnooze)
        val showIntent = PendingIntent.getActivity(
            context,
            (alarmId.toInt() * 10) + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canUseExact) {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMillis, showIntent), operation)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, operation)
        }
    }

    private fun buildReceiverIntent(context: Context, alarmId: Long, isSnooze: Boolean): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (isSnooze) "com.waketfu.ACTION_SNOOZE_FIRE" else "com.waketfu.ACTION_ALARM_FIRE"
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
        }
        val requestCode = (alarmId.toInt() * 10) + if (isSnooze) 2 else 0
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
