package com.waketfu.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RepeatMode {
    ONCE,
    DAYS,
    INTERVAL
}

enum class EmergencyExitMode(val label: String) {
    NONE("None"),
    EASY("Easy"),
    MEDIUM("Medium"),
    HARD("Hard")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val label: String = "",
    val hour: Int = 4,
    val minute: Int = 0,
    val enabled: Boolean = true,
    val repeatMode: String = RepeatMode.DAYS.name,
    /** Comma-separated DayOfWeek ints: 1=Mon..7=Sun */
    val daysOfWeekCsv: String = "1,2,3,4,5",
    val intervalDays: Int = 2,
    val anchorEpochDay: Long? = null,
    val skipEpochDay: Long? = null,
    /** Null means accept any valid non-empty QR code */
    val assignedCodeId: Long? = null,
    val emergencyExitMode: String = EmergencyExitMode.MEDIUM.name,
    /** Retained for Room schema compatibility; global Focus lock lives in AppSettings. */
    val focusLockEnabled: Boolean = true,
    val snoozeEnabled: Boolean = true,
    val snoozeMinutes: Int = 5,
    val vibrate: Boolean = true
) {
    fun repeatModeEnum(): RepeatMode =
        runCatching { RepeatMode.valueOf(repeatMode) }.getOrDefault(RepeatMode.ONCE)

    fun emergencyExitEnum(): EmergencyExitMode =
        runCatching { EmergencyExitMode.valueOf(emergencyExitMode) }.getOrDefault(EmergencyExitMode.MEDIUM)

    fun daysList(): List<Int> =
        daysOfWeekCsv
            .split(",")
            .mapNotNull { token -> token.trim().toIntOrNull()?.takeIf { it in 1..7 } }
            .distinct()
            .sorted()
}

@Entity(tableName = "qr_codes")
data class QrCodeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val payload: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class GlobalMathSettings(
    val problemCount: Int = 4,
    val add: Boolean = true,
    val subtract: Boolean = true,
    val multiply: Boolean = true,
    val divide: Boolean = true,
    val resetOnMistake: Boolean = false
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val use24HourFormat: Boolean = false,
    val focusLockEnabled: Boolean = true,
    val greetingSeen: Boolean = false,
    val mathSettings: GlobalMathSettings = GlobalMathSettings()
)
