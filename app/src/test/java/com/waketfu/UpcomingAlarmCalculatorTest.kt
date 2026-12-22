package com.waketfu

import com.waketfu.alarm.UpcomingAlarmCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class UpcomingAlarmCalculatorTest {
    private val now = 1_700_000_000_000L
    private val leadTime = UpcomingAlarmCalculator.LEAD_TIME_MILLIS

    @Test
    fun leadTimeIsThirtyMinutes() {
        assertEquals(30 * 60 * 1000L, leadTime)
    }

    @Test
    fun schedulesThirtyMinutesBeforeWhenMoreThanHalfHourAway() {
        val trigger = now + 2 * leadTime + 15 * 60_000L
        assertEquals(
            UpcomingAlarmCalculator.Action.Schedule(notifyAtMillis = trigger - leadTime),
            UpcomingAlarmCalculator.decide(trigger, now)
        )
    }

    @Test
    fun showsImmediatelyWhenWithinThirtyMinutes() {
        assertEquals(
            UpcomingAlarmCalculator.Action.ShowNow,
            UpcomingAlarmCalculator.decide(now + leadTime, now)
        )
        assertEquals(
            UpcomingAlarmCalculator.Action.ShowNow,
            UpcomingAlarmCalculator.decide(now + 10 * 60_000L, now)
        )
    }

    @Test
    fun returnsNoneWhenAlarmIsPastOrNow() {
        assertEquals(
            UpcomingAlarmCalculator.Action.None,
            UpcomingAlarmCalculator.decide(now, now)
        )
        assertEquals(
            UpcomingAlarmCalculator.Action.None,
            UpcomingAlarmCalculator.decide(now - 5_000L, now)
        )
    }

    @Test
    fun formatsUpcomingSubtextWithOptionalLabel() {
        assertEquals("07:00", UpcomingAlarmCalculator.formatSubtext("", "07:00"))
        assertEquals("7:00 AM", UpcomingAlarmCalculator.formatSubtext("   ", "7:00 AM"))
        assertEquals("Gym • 07:00", UpcomingAlarmCalculator.formatSubtext(" Gym ", "07:00"))
    }
}
