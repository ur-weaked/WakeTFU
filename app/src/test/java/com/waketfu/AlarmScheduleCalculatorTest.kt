package com.waketfu

import com.waketfu.data.AlarmEntity
import com.waketfu.data.RepeatMode
import com.waketfu.domain.AlarmScheduleCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmScheduleCalculatorTest {
    private val zone = ZoneId.of("America/New_York")

    @Test
    fun intervalAlarmRepeatsEveryXDaysAnchoredToStartDate() {
        val anchor = LocalDate.of(2026, 12, 18)
        val alarm = AlarmEntity(
            id = 1L,
            label = "Shift",
            hour = 7,
            minute = 0,
            enabled = true,
            repeatMode = RepeatMode.INTERVAL.name,
            intervalDays = 3,
            anchorEpochDay = anchor.toEpochDay()
        )

        val nowSameDayAfter = ZonedDateTime.of(2026, 12, 18, 8, 0, 0, 0, zone)
        val next = AlarmScheduleCalculator.getNextOccurrence(alarm, nowSameDayAfter)
        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 21), next!!.toLocalDate())
        assertEquals(7, next.hour)
        assertEquals(0, next.minute)
    }

    @Test
    fun intervalAlarmHonorsSkipEpochDay() {
        val anchor = LocalDate.of(2026, 12, 18)
        val skipped = LocalDate.of(2026, 12, 20)
        val alarm = AlarmEntity(
            id = 2L,
            hour = 6,
            minute = 30,
            enabled = true,
            repeatMode = RepeatMode.INTERVAL.name,
            intervalDays = 2,
            anchorEpochDay = anchor.toEpochDay(),
            skipEpochDay = skipped.toEpochDay()
        )

        val now = ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone)
        val next = AlarmScheduleCalculator.getNextOccurrence(alarm, now)
        assertEquals(LocalDate.of(2026, 12, 22), next!!.toLocalDate())
    }

    @Test
    fun daysAlarmReturnsNullWhenDisabled() {
        val alarm = AlarmEntity(
            id = 3L,
            enabled = false,
            repeatMode = RepeatMode.DAYS.name,
            daysOfWeekCsv = "1,2,3,4,5"
        )
        val now = ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone)
        assertNull(AlarmScheduleCalculator.getNextOccurrence(alarm, now))
    }

    @Test
    fun intervalAlarmStaysWallClockAccurateAcrossDstSpringForward() {
        val anchor = LocalDate.of(2026, 3, 7)
        val alarm = AlarmEntity(
            id = 4L,
            hour = 7,
            minute = 0,
            enabled = true,
            repeatMode = RepeatMode.INTERVAL.name,
            intervalDays = 2,
            anchorEpochDay = anchor.toEpochDay()
        )
        val beforeDst = ZonedDateTime.of(2026, 3, 7, 12, 0, 0, 0, zone)
        val next = AlarmScheduleCalculator.getNextOccurrence(alarm, beforeDst)
        assertEquals(LocalDate.of(2026, 3, 9), next!!.toLocalDate())
        assertEquals(7, next.hour)
        assertEquals(0, next.minute)
    }

    @Test
    fun formatRelativeDateAndShortDateWork() {
        val now = ZonedDateTime.of(2026, 12, 19, 10, 0, 0, 0, zone)
        val tomorrow = ZonedDateTime.of(2026, 12, 20, 7, 0, 0, 0, zone)
        assertEquals("Tomorrow", AlarmScheduleCalculator.formatRelativeDate(tomorrow, now))
        assertEquals("Today", AlarmScheduleCalculator.formatRelativeDate(now.plusHours(1), now))
        assertEquals("Every 3 days", AlarmScheduleCalculator.formatScheduleSummary(
            AlarmEntity(repeatMode = RepeatMode.INTERVAL.name, intervalDays = 3)
        ))
    }

    @Test
    fun onceAlarmWithStalePastAnchorStillSchedulesForToday() {
        val yesterday = LocalDate.of(2026, 12, 19)
        val alarm = AlarmEntity(
            id = 5L,
            hour = 19,
            minute = 16,
            enabled = true,
            repeatMode = RepeatMode.ONCE.name,
            anchorEpochDay = yesterday.toEpochDay()
        )
        val now = ZonedDateTime.of(2026, 12, 20, 18, 0, 0, 0, zone)
        val next = AlarmScheduleCalculator.getNextOccurrence(alarm, now)
        assertNotNull(next)
        assertEquals(LocalDate.of(2026, 12, 20), next!!.toLocalDate())
        assertEquals(19, next.hour)
        assertEquals(16, next.minute)
    }

    @Test
    fun smartDefaultDayPicksTodayWhenAheadAndTomorrowWhenPassed() {
        // 2026-12-20 is a Sunday (dayOfWeek = 7); next day is Monday (1)
        val now = ZonedDateTime.of(2026, 12, 20, 22, 0, 0, 0, zone)
        assertEquals(7, AlarmScheduleCalculator.smartDefaultDay(23, 0, now))
        assertEquals(1, AlarmScheduleCalculator.smartDefaultDay(21, 0, now))
        assertEquals(1, AlarmScheduleCalculator.smartDefaultDay(22, 0, now))
    }
}
