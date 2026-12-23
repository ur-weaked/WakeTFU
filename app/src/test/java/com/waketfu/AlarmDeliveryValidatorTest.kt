package com.waketfu

import com.waketfu.alarm.AlarmDeliveryValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmDeliveryValidatorTest {
    private val scheduled = 1_700_000_000_000L

    @Test
    fun ringsImmediatelyOnTimeOrSlightlyLate() {
        assertEquals(
            AlarmDeliveryValidator.Verdict.Ring(waitMillis = 0L),
            AlarmDeliveryValidator.validate(scheduled, scheduled, isTest = false)
        )
        assertEquals(
            AlarmDeliveryValidator.Verdict.Ring(waitMillis = 0L),
            AlarmDeliveryValidator.validate(scheduled, scheduled + 120_000L, isTest = false)
        )
        assertEquals(
            AlarmDeliveryValidator.Verdict.Ring(waitMillis = 0L),
            AlarmDeliveryValidator.validate(scheduled, scheduled + 10 * 60_000L, isTest = false)
        )
    }

    @Test
    fun waitsOutSlightlyEarlyDelivery() {
        assertEquals(
            AlarmDeliveryValidator.Verdict.Ring(waitMillis = 2_500L),
            AlarmDeliveryValidator.validate(scheduled, scheduled - 2_500L, isTest = false)
        )
    }

    @Test
    fun stopsEarlyWhenTooEarlyOrMissed() {
        val tooEarly = AlarmDeliveryValidator.validate(scheduled, scheduled - 15_000L, isTest = false)
        assertTrue(tooEarly is AlarmDeliveryValidator.Verdict.StopEarly)
        assertFalse((tooEarly as AlarmDeliveryValidator.Verdict.StopEarly).isMissed)

        val justPastWindow = AlarmDeliveryValidator.validate(scheduled, scheduled + 10 * 60_000L + 1L, isTest = false)
        assertTrue(justPastWindow is AlarmDeliveryValidator.Verdict.StopEarly)
        assertTrue((justPastWindow as AlarmDeliveryValidator.Verdict.StopEarly).isMissed)

        val missed = AlarmDeliveryValidator.validate(scheduled, scheduled + 11 * 60_000L, isTest = false)
        assertTrue(missed is AlarmDeliveryValidator.Verdict.StopEarly)
        assertTrue((missed as AlarmDeliveryValidator.Verdict.StopEarly).isMissed)
    }

    @Test
    fun testAlarmsAlwaysRingImmediately() {
        assertEquals(
            AlarmDeliveryValidator.Verdict.Ring(waitMillis = 0L),
            AlarmDeliveryValidator.validate(scheduled, scheduled + 99_999_999L, isTest = true)
        )
    }
}
