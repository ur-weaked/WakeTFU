package com.waketfu.alarm

/**
 * Pure decision and formatting logic for the 30-minute upcoming alarm notification.
 */
object UpcomingAlarmCalculator {
    const val LEAD_TIME_MILLIS = 30 * 60 * 1000L

    sealed interface Action {
        data class Schedule(val notifyAtMillis: Long) : Action
        data object ShowNow : Action
        data object None : Action
    }

    fun decide(triggerMillis: Long, nowMillis: Long): Action {
        if (triggerMillis <= nowMillis) return Action.None
        val remaining = triggerMillis - nowMillis
        return if (remaining <= LEAD_TIME_MILLIS) {
            Action.ShowNow
        } else {
            Action.Schedule(notifyAtMillis = triggerMillis - LEAD_TIME_MILLIS)
        }
    }

    fun formatSubtext(label: String, timeText: String): String {
        val trimmed = label.trim()
        return if (trimmed.isNotEmpty()) "$trimmed • $timeText" else timeText
    }
}
