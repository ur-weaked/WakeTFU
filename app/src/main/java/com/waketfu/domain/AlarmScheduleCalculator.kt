package com.waketfu.domain

import com.waketfu.data.AlarmEntity
import com.waketfu.data.RepeatMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object AlarmScheduleCalculator {
    private val shortDateFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())

    fun getNextOccurrence(
        alarm: AlarmEntity,
        now: ZonedDateTime,
        ignoreEnabled: Boolean = false,
        ignoreSkip: Boolean = false
    ): ZonedDateTime? {
        if (!ignoreEnabled && !alarm.enabled) return null

        val alarmTime = LocalTime.of(alarm.hour.coerceIn(0, 23), alarm.minute.coerceIn(0, 59))
        val today = now.toLocalDate()
        val skipDate = if (ignoreSkip) null else alarm.skipEpochDay?.let(LocalDate::ofEpochDay)

        return when (alarm.repeatModeEnum()) {
            RepeatMode.ONCE -> {
                var candidate = ZonedDateTime.of(today, alarmTime, now.zone)
                if (!candidate.isAfter(now)) {
                    candidate = ZonedDateTime.of(today.plusDays(1), alarmTime, now.zone)
                }
                candidate
            }

            RepeatMode.DAYS -> {
                val days = alarm.daysList().toSet()
                if (days.isEmpty()) return null
                for (offset in 0L..14L) {
                    val date = today.plusDays(offset)
                    if (date.dayOfWeek.value !in days) continue
                    val candidate = ZonedDateTime.of(date, alarmTime, now.zone)
                    if (!candidate.isAfter(now)) continue
                    if (skipDate != null && date == skipDate) continue
                    return candidate
                }
                null
            }

            RepeatMode.INTERVAL -> {
                val interval = alarm.intervalDays.coerceIn(2, 365).toLong()
                val anchor = alarm.anchorEpochDay?.let(LocalDate::ofEpochDay) ?: today
                val delta = ChronoUnit.DAYS.between(anchor, today)
                val startOffset = when {
                    delta <= 0L -> 0L
                    delta % interval == 0L -> delta
                    else -> delta + (interval - (delta % interval))
                }

                var date = anchor.plusDays(startOffset)
                var candidate = ZonedDateTime.of(date, alarmTime, now.zone)
                while (!candidate.isAfter(now) || (skipDate != null && date == skipDate)) {
                    date = date.plusDays(interval)
                    candidate = ZonedDateTime.of(date, alarmTime, now.zone)
                }
                candidate
            }
        }
    }

    fun getUpcomingOccurrences(
        alarm: AlarmEntity,
        now: ZonedDateTime,
        count: Int
    ): List<ZonedDateTime> {
        val results = mutableListOf<ZonedDateTime>()
        var cursor = now
        val limit = if (alarm.repeatModeEnum() == RepeatMode.ONCE) 1 else count
        repeat(limit) {
            val next = getNextOccurrence(alarm, cursor, ignoreEnabled = true, ignoreSkip = true) ?: return results
            results.add(next)
            cursor = next.plusSeconds(1)
        }
        return results
    }

    fun getNextAlarmAcrossAll(
        alarms: List<AlarmEntity>,
        now: ZonedDateTime
    ): Pair<AlarmEntity, ZonedDateTime>? =
        alarms
            .mapNotNull { alarm -> getNextOccurrence(alarm, now)?.let { alarm to it } }
            .minByOrNull { (_, trigger) -> trigger.toInstant().toEpochMilli() }

    fun formatRelativeDate(target: ZonedDateTime, now: ZonedDateTime): String {
        val days = ChronoUnit.DAYS.between(now.toLocalDate(), target.toLocalDate())
        return when (days) {
            0L -> "Today"
            1L -> "Tomorrow"
            else -> target.format(shortDateFormatter)
        }
    }

    fun formatShortDate(target: ZonedDateTime): String = target.format(shortDateFormatter)

    fun formatCountdown(target: ZonedDateTime, now: ZonedDateTime): String {
        val totalMinutes = ChronoUnit.MINUTES.between(now, target).coerceAtLeast(0)
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0 -> "${days}d ${hours}h ${minutes}m"
            hours > 0 -> "${hours}h ${minutes}m"
            totalMinutes == 0L -> "< 1m"
            else -> "${minutes}m"
        }
    }

    fun isWithinLockWindow(
        alarm: AlarmEntity,
        now: ZonedDateTime,
        windowMinutes: Long = 60L,
        snoozeUntilMillis: Long? = null
    ): Boolean {
        if (snoozeUntilMillis != null && snoozeUntilMillis > now.toInstant().toEpochMilli()) {
            return true
        }
        if (!alarm.enabled) return false
        val next = getNextOccurrence(alarm, now) ?: return false
        val diffMillis = next.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()
        return diffMillis in 0L..(windowMinutes * 60_000L)
    }

    /**
     * Picks Today's weekday (1=Mon..7=Sun) if the chosen time is still ahead of [now],
     * otherwise Tomorrow's weekday.
     */
    fun smartDefaultDay(hour: Int, minute: Int, now: ZonedDateTime): Int {
        val chosen = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return if (chosen.isAfter(now.toLocalTime())) {
            now.dayOfWeek.value
        } else {
            now.toLocalDate().plusDays(1).dayOfWeek.value
        }
    }

    fun formatScheduleSummary(alarm: AlarmEntity): String =
        when (alarm.repeatModeEnum()) {
            RepeatMode.ONCE -> "Once"
            RepeatMode.INTERVAL -> "Every ${alarm.intervalDays.coerceIn(2, 365)} days"
            RepeatMode.DAYS -> {
                val days = alarm.daysList()
                when {
                    days.size == 7 -> "Every day"
                    days == listOf(1, 2, 3, 4, 5) -> "Weekdays"
                    days == listOf(6, 7) -> "Weekends"
                    days.isEmpty() -> "No days"
                    else -> days.joinToString(", ") {
                        DayOfWeek.of(it).name.take(3).lowercase(Locale.getDefault())
                            .replaceFirstChar { c -> c.titlecase(Locale.getDefault()) }
                    }
                }
            }
        }
}
