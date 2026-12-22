package com.waketfu.alarm

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import com.waketfu.data.SettingsStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lightweight on-device ring buffer storing the last 30 alarm scheduling/firing events
 * in device-protected storage so Direct Boot alarms can log events safely.
 */
object AlarmEventLog {
    private const val PREFS_NAME = "waketfu_alarm_events"
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 30
    private const val SEP = "\n"

    private val timeFormatter24 = DateTimeFormatter.ofPattern("MMM d HH:mm:ss", Locale.getDefault())
    private val timeFormatter12 = DateTimeFormatter.ofPattern("MMM d h:mm:ss a", Locale.getDefault())

    @Volatile
    private var migrated = false

    private fun getPrefs(context: Context): SharedPreferences {
        val appContext = context.applicationContext
        val deContext = appContext.createDeviceProtectedStorageContext()
        if (!migrated) {
            runCatching {
                val userManager = appContext.getSystemService(Context.USER_SERVICE) as? UserManager
                if (userManager?.isUserUnlocked == true) {
                    deContext.moveSharedPreferencesFrom(appContext, PREFS_NAME)
                    migrated = true
                }
            }
        }
        return deContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Synchronized
    fun record(context: Context, message: String) {
        runCatching {
            val prefs = getPrefs(context)
            val formatter = if (SettingsStore.readUse24HourFormat(context)) timeFormatter24 else timeFormatter12
            val stamp = formatter.format(Instant.now().atZone(ZoneId.systemDefault()))
            val entry = "$stamp · $message"
            val existing = prefs.getString(KEY_EVENTS, "")
                .orEmpty()
                .split(SEP)
                .filter { it.isNotBlank() }
            val updated = (listOf(entry) + existing).take(MAX_EVENTS)
            prefs.edit().putString(KEY_EVENTS, updated.joinToString(SEP)).commit()
        }
    }

    @Synchronized
    fun readAll(context: Context): List<String> = runCatching {
        getPrefs(context).getString(KEY_EVENTS, "")
            .orEmpty()
            .split(SEP)
            .filter { it.isNotBlank() }
    }.getOrDefault(emptyList())

    @Synchronized
    fun clear(context: Context) {
        runCatching {
            getPrefs(context)
                .edit()
                .remove(KEY_EVENTS)
                .apply()
        }
    }
}
