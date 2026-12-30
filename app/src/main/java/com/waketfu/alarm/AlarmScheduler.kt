package com.waketfu.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import com.waketfu.MainActivity
import com.waketfu.data.AlarmEntity
import com.waketfu.data.SettingsStore
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.widget.ClockWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object AlarmScheduler {
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_IS_SNOOZE = "extra_is_snooze"
    const val EXTRA_IS_TEST = "extra_is_test"
    const val EXTRA_LABEL = "extra_label"
    const val EXTRA_HOUR = "extra_hour"
    const val EXTRA_MINUTE = "extra_minute"
    const val EXTRA_VIBRATE = "extra_vibrate"
    const val EXTRA_SNOOZE_ENABLED = "extra_snooze_enabled"
    const val EXTRA_SCHEDULED_AT_MILLIS = "extra_scheduled_at_millis"
    const val EXTRA_OPEN_IMMEDIATELY = "extra_open_immediately"

    const val ACTION_UPCOMING_REMINDER = "com.waketfu.ACTION_UPCOMING_REMINDER"
    const val ACTION_CANCEL_SNOOZE = "com.waketfu.ACTION_CANCEL_SNOOZE"

    private const val SNOOZE_PREFS_NAME = "waketfu_active_snoozes"

    private val shortFmt24 = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.getDefault())
    private val shortFmt12 = DateTimeFormatter.ofPattern("EEE h:mm a", Locale.getDefault())
    private val _activeSnoozes = MutableStateFlow<Map<Long, Long>>(emptyMap())

    @Volatile
    private var snoozesHydrated = false

    private fun getSnoozePrefs(context: Context): SharedPreferences =
        context.applicationContext
            .createDeviceProtectedStorageContext()
            .getSharedPreferences(SNOOZE_PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    private fun ensureSnoozesHydrated(context: Context) {
        if (snoozesHydrated) return
        runCatching {
            val prefs = getSnoozePrefs(context)
            val now = System.currentTimeMillis()
            val loaded = mutableMapOf<Long, Long>()
            var editor: SharedPreferences.Editor? = null
            for ((k, v) in prefs.all) {
                val id = k.toLongOrNull()
                val until = v as? Long
                if (id != null && id > 0L && until != null && until > now) {
                    loaded[id] = until
                } else {
                    if (editor == null) editor = prefs.edit()
                    editor.remove(k)
                }
            }
            editor?.apply()
            _activeSnoozes.value = loaded
        }
        snoozesHydrated = true
    }

    fun observeActiveSnoozes(context: Context): StateFlow<Map<Long, Long>> {
        ensureSnoozesHydrated(context)
        return _activeSnoozes.asStateFlow()
    }

    @Synchronized
    private fun saveSnoozeRecord(context: Context, alarmId: Long, triggerMillis: Long) {
        if (alarmId <= 0L) return
        ensureSnoozesHydrated(context)
        runCatching {
            getSnoozePrefs(context).edit().putLong(alarmId.toString(), triggerMillis).apply()
        }
        _activeSnoozes.value = _activeSnoozes.value + (alarmId to triggerMillis)
    }

    @Synchronized
    fun clearSnoozeRecord(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        ensureSnoozesHydrated(context)
        runCatching {
            getSnoozePrefs(context).edit().remove(alarmId.toString()).apply()
        }
        if (alarmId in _activeSnoozes.value) {
            _activeSnoozes.value = _activeSnoozes.value - alarmId
        }
    }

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
        val rawLabel = alarm.label.trim()
        val exactUsed = setExactAlarm(
            context = context,
            alarmId = alarm.id,
            triggerMillis = triggerMillis,
            isSnooze = false,
            label = rawLabel.ifBlank { "WakeTFU!" },
            hour = alarm.hour,
            minute = alarm.minute,
            vibrate = alarm.vibrate,
            snoozeEnabled = alarm.snoozeEnabled
        )
        syncUpcomingReminder(
            context = context,
            alarmId = alarm.id,
            label = rawLabel,
            triggerMillis = triggerMillis,
            nowMillis = System.currentTimeMillis()
        )
        val shortFmt = if (SettingsStore.readUse24HourFormat(context)) shortFmt24 else shortFmt12
        val whenText = shortFmt.format(Instant.ofEpochMilli(triggerMillis).atZone(ZoneId.systemDefault()))
        val osInfo = getNextSystemAlarmInfo(context)
        val osSummary = if (osInfo != null) {
            val osTime = shortFmt.format(Instant.ofEpochMilli(osInfo.first).atZone(ZoneId.systemDefault()))
            val owner = if (osInfo.second == context.packageName) "WakeTFU!" else osInfo.second ?: "unknown"
            "os=$osTime ($owner)"
        } else {
            "os=none"
        }
        AlarmEventLog.record(
            context,
            "Scheduled #${alarm.id} for $whenText (${if (exactUsed) "alarmClock-fgs" else "fallback-fgs"}, $osSummary)"
        )
        ClockWidgetProvider.refresh(context)
        return triggerMillis
    }

    fun scheduleSnooze(
        context: Context,
        alarmId: Long,
        minutes: Int,
        label: String = "WakeTFU!",
        vibrate: Boolean = true
    ) {
        val safeMinutes = minutes.coerceAtLeast(1)
        val triggerMillis = System.currentTimeMillis() + safeMinutes * 60_000L
        val target = Instant.ofEpochMilli(triggerMillis).atZone(ZoneId.systemDefault())
        val displayLabel = label.ifBlank { "WakeTFU!" }
        cancelUpcomingReminder(context, alarmId)
        AlarmNotifications.cancelUpcomingNotification(context, alarmId)
        setExactAlarm(
            context = context,
            alarmId = alarmId,
            triggerMillis = triggerMillis,
            isSnooze = true,
            label = displayLabel,
            hour = target.hour,
            minute = target.minute,
            vibrate = vibrate,
            snoozeEnabled = false
        )
        saveSnoozeRecord(context, alarmId, triggerMillis)
        AlarmNotifications.showSnoozeNotification(
            context = context,
            alarmId = alarmId,
            label = displayLabel,
            triggerMillis = triggerMillis,
            vibrate = vibrate
        )
        val timeText = AlarmNotifications.formatClockTime(context, triggerMillis)
        AlarmEventLog.record(context, "Snoozed #$alarmId until $timeText (${safeMinutes}m)")
        ClockWidgetProvider.refresh(context)
    }

    fun cancelSnooze(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelPending(context, manager, alarmId, isSnooze = true)
        clearSnoozeRecord(context, alarmId)
        AlarmNotifications.cancelSnoozeNotification(context, alarmId)
        ClockWidgetProvider.refresh(context)
    }

    fun cancelAlarm(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelPending(context, manager, alarmId, isSnooze = false)
        cancelPending(context, manager, alarmId, isSnooze = true)
        clearSnoozeRecord(context, alarmId)
        cancelUpcomingReminder(context, alarmId)
        AlarmNotifications.cancelAllForAlarm(context, alarmId)
        ClockWidgetProvider.refresh(context)
    }

    private fun syncUpcomingReminder(
        context: Context,
        alarmId: Long,
        label: String,
        triggerMillis: Long,
        nowMillis: Long
    ) {
        when (val decision = UpcomingAlarmCalculator.decide(triggerMillis, nowMillis)) {
            UpcomingAlarmCalculator.Action.None -> {
                cancelUpcomingReminder(context, alarmId)
                AlarmNotifications.cancelUpcomingNotification(context, alarmId)
            }

            UpcomingAlarmCalculator.Action.ShowNow -> {
                cancelUpcomingReminder(context, alarmId)
                AlarmNotifications.showUpcomingNotification(context, alarmId, label, triggerMillis)
            }

            is UpcomingAlarmCalculator.Action.Schedule -> {
                AlarmNotifications.cancelUpcomingNotification(context, alarmId)
                val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                val intent = Intent(context, AlarmReceiver::class.java).apply {
                    action = ACTION_UPCOMING_REMINDER
                    putExtra(EXTRA_ALARM_ID, alarmId)
                    putExtra(EXTRA_LABEL, label)
                    putExtra(EXTRA_SCHEDULED_AT_MILLIS, triggerMillis)
                }
                val pending = PendingIntent.getBroadcast(
                    context,
                    upcomingRequestCodeFor(alarmId),
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                // Non-alarm-clock schedule so Android's next-alarm indicator always reflects the real ring time.
                val exactErr = runCatching {
                    manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, decision.notifyAtMillis, pending)
                }.exceptionOrNull()
                if (exactErr != null) {
                    runCatching {
                        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, decision.notifyAtMillis, pending)
                    }
                }
            }
        }
    }

    private fun cancelUpcomingReminder(context: Context, alarmId: Long) {
        if (alarmId <= 0L) return
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_UPCOMING_REMINDER
        }
        val existing = PendingIntent.getBroadcast(
            context,
            upcomingRequestCodeFor(alarmId),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) {
            manager.cancel(existing)
            existing.cancel()
        }
    }

    private fun cancelPending(context: Context, manager: AlarmManager, alarmId: Long, isSnooze: Boolean) {
        val requestCode = requestCodeFor(alarmId, isSnooze)
        val serviceIntent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
        }
        val existingService = PendingIntent.getForegroundService(
            context,
            requestCode,
            serviceIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existingService != null) {
            manager.cancel(existingService)
            existingService.cancel()
        }
    }

    fun getNextSystemAlarmInfo(context: Context): Pair<Long, String?>? = runCatching {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val info = manager.nextAlarmClock ?: return@runCatching null
        info.triggerTime to info.showIntent?.creatorPackage
    }.getOrNull()

    private fun setExactAlarm(
        context: Context,
        alarmId: Long,
        triggerMillis: Long,
        isSnooze: Boolean,
        label: String = "WakeTFU!",
        hour: Int = 4,
        minute: Int = 0,
        vibrate: Boolean = true,
        snoozeEnabled: Boolean = false
    ): Boolean {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val operation = buildServicePendingIntent(
            context = context,
            alarmId = alarmId,
            isSnooze = isSnooze,
            triggerMillis = triggerMillis,
            label = label,
            hour = hour,
            minute = minute,
            vibrate = vibrate,
            snoozeEnabled = snoozeEnabled
        )
        val showIntent = PendingIntent.getActivity(
            context,
            (alarmId.toInt() * 10) + 1,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val exactError = runCatching {
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerMillis, showIntent), operation)
        }.exceptionOrNull()
        if (exactError == null) return true

        val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
            runCatching { manager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
        AlarmEventLog.record(
            context,
            "setAlarmClock failed #$alarmId (canExact=$canUseExact): ${exactError.javaClass.simpleName}"
        )

        val fallbackError = runCatching {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, operation)
        }.exceptionOrNull()
        if (fallbackError != null) {
            AlarmEventLog.record(context, "Fallback failed #$alarmId: ${fallbackError.javaClass.simpleName}")
        }
        return false
    }

    private fun buildServicePendingIntent(
        context: Context,
        alarmId: Long,
        isSnooze: Boolean,
        triggerMillis: Long = 0L,
        label: String = "WakeTFU!",
        hour: Int = 4,
        minute: Int = 0,
        vibrate: Boolean = true,
        snoozeEnabled: Boolean = false
    ): PendingIntent {
        val intent = Intent(context, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_IS_SNOOZE, isSnooze)
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_HOUR, hour)
            putExtra(EXTRA_MINUTE, minute)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_SNOOZE_ENABLED, snoozeEnabled)
            putExtra(EXTRA_SCHEDULED_AT_MILLIS, triggerMillis)
        }
        return PendingIntent.getForegroundService(
            context,
            requestCodeFor(alarmId, isSnooze),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun requestCodeFor(alarmId: Long, isSnooze: Boolean): Int =
        (alarmId.toInt() * 10) + if (isSnooze) 2 else 0

    private fun upcomingRequestCodeFor(alarmId: Long): Int =
        (alarmId.toInt() * 10) + 3
}
