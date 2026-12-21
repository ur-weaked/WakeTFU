package com.waketfu.alarm

import android.content.Context
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lightweight on-device ring buffer storing the last 12 alarm scheduling/firing events
 * so users can verify real wake-up timing without any internet or analytics.
 */
object AlarmEventLog {
    private const val PREFS_NAME = "waketfu_alarm_events"
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 12
    private const val SEP = "\n"

    private val timeFormatter = DateTimeFormatter.ofPattern("MMM d HH:mm:ss", Locale.getDefault())

    @Synchronized
    fun record(context: Context, message: String) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val stamp = timeFormatter.format(Instant.now().atZone(ZoneId.systemDefault()))
            val entry = "$stamp · $message"
            val existing = prefs.getString(KEY_EVENTS, "")
                .orEmpty()
                .split(SEP)
                .filter { it.isNotBlank() }
            val updated = (listOf(entry) + existing).take(MAX_EVENTS)
            prefs.edit().putString(KEY_EVENTS, updated.joinToString(SEP)).apply()
        }
    }

    @Synchronized
    fun readAll(context: Context): List<String> = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_EVENTS, "")
            .orEmpty()
            .split(SEP)
            .filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    @Synchronized
    fun clear(context: Context) {
        runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_EVENTS)
                .apply()
        }
    }
}
