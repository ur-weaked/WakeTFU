package com.waketfu

import com.waketfu.alarm.UpcomingAlarmCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class UpcomingAlarmCalculatorTest {
    private val now = 1_700_000_000_000L
    private val oneHour = UpcomingAlarmCalculator.LEAD_TIME_MILLIS

    @Test
    fun schedulesOneHourBeforeWhenMoreThanHourAway() {
        val trigger = now + 2 * oneHour + 15 * 60_000L
        assertEquals(
            UpcomingAlarmCalculator.Action.Schedule(notifyAtMillis = trigger - oneHour),
            UpcomingAlarmCalculator.decide(trigger, now)
        )
    }

    @Test
    fun showsImmediatelyWhenWithinOneHour() {
        assertEquals(
            UpcomingAlarmCalculator.Action.ShowNow,
            UpcomingAlarmCalculator.decide(now + oneHour, now)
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
}
