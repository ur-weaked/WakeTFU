package com.waketfu.alarm

/**
 * Validates alarm delivery timing against the scheduled timestamp.
 * - Up to 5 seconds early: waits out the difference so rescheduling never re-arms the same minute.
 * - Over 10 minutes late (or more than 5 seconds early): stops early and lets the service post
 *   a missed-alarm notification instead of ringing unexpectedly hours later.
 */
object AlarmDeliveryValidator {
    const val EARLY_LAUNCH_TOLERANCE_MS = 5_000L
    const val LATE_LAUNCH_TOLERANCE_MS = 10 * 60 * 1000L

    sealed interface Verdict {
        data class Ring(val waitMillis: Long) : Verdict
        data class StopEarly(val reason: String, val isMissed: Boolean) : Verdict
    }

    fun validate(scheduledAtMillis: Long, nowMillis: Long, isTest: Boolean): Verdict {
        if (isTest || scheduledAtMillis <= 0L) {
            return Verdict.Ring(waitMillis = 0L)
        }
        val deltaMillis = nowMillis - scheduledAtMillis
        return when {
            deltaMillis < -EARLY_LAUNCH_TOLERANCE_MS ->
                Verdict.StopEarly(reason = "too_early (${deltaMillis / 1000L}s)", isMissed = false)
            deltaMillis > LATE_LAUNCH_TOLERANCE_MS ->
                Verdict.StopEarly(reason = "missed (+${deltaMillis / 1000L}s)", isMissed = true)
            else ->
                Verdict.Ring(waitMillis = (-deltaMillis).coerceAtLeast(0L))
        }
    }
}
