package com.waketfu.ui

import android.app.Application
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.waketfu.WakeTFUApp
import com.waketfu.alarm.AlarmScheduler
import com.waketfu.alarm.AlarmService
import com.waketfu.data.AlarmEntity
import com.waketfu.data.AppSettings
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.data.ThemeMode
import com.waketfu.domain.AlarmScheduleCalculator
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZonedDateTime

enum class AppScreen(val title: String) {
    ALARMS("Alarms"),
    QR_CODES("QR Codes"),
    SETTINGS("Settings")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as WakeTFUApp
    private val repository = app.repository
    private val settingsStore = app.settingsStore

    val loadedAlarms: StateFlow<List<AlarmEntity>?> = repository.observeAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val alarms: StateFlow<List<AlarmEntity>> = repository.observeAlarms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val qrCodes: StateFlow<List<QrCodeEntity>> = repository.observeQrCodes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val loadedSettings: StateFlow<AppSettings?> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<AppSettings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    val activeSnoozes: StateFlow<Map<Long, Long>> = AlarmScheduler.observeActiveSnoozes(app)

    init {
        rescheduleAllEnabled()
    }

    private fun rescheduleAllEnabled() {
        viewModelScope.launch {
            val today = LocalDate.now().toEpochDay()
            runCatching {
                repository.getEnabledAlarms().forEach { alarm ->
                    val normalized = if (alarm.repeatModeEnum() == RepeatMode.ONCE && alarm.anchorEpochDay != today) {
                        alarm.copy(anchorEpochDay = today).also { repository.saveAlarm(it) }
                    } else {
                        alarm
                    }
                    AlarmScheduler.scheduleAlarm(app, normalized)
                }
            }
        }
    }

    fun saveAlarm(alarm: AlarmEntity) {
        viewModelScope.launch {
            val today = LocalDate.now().toEpochDay()
            val normalized = alarm.copy(
                label = alarm.label.trim(),
                anchorEpochDay = if (alarm.repeatModeEnum() == RepeatMode.ONCE) {
                    today
                } else {
                    alarm.anchorEpochDay ?: today
                },
                intervalDays = alarm.intervalDays.coerceIn(2, 365),
                skipEpochDay = null
            )
            val id = repository.saveAlarm(normalized)
            val saved = normalized.copy(id = id)
            if (alarm.id > 0L) {
                AlarmScheduler.cancelSnooze(app, saved.id)
            }
            AlarmScheduler.scheduleAlarm(app, saved)
        }
    }

    fun toggleAlarm(alarm: AlarmEntity, enabled: Boolean) {
        viewModelScope.launch {
            repository.setAlarmEnabled(alarm.id, enabled)
            if (enabled) {
                val updated = if (alarm.repeatModeEnum() == RepeatMode.ONCE) {
                    val today = LocalDate.now().toEpochDay()
                    alarm.copy(enabled = true, anchorEpochDay = today, skipEpochDay = null)
                } else {
                    alarm.copy(enabled = true)
                }
                if (updated.repeatModeEnum() == RepeatMode.ONCE) {
                    repository.saveAlarm(updated)
                }
                AlarmScheduler.scheduleAlarm(app, updated)
            } else {
                AlarmScheduler.cancelAlarm(app, alarm.id)
            }
        }
    }

    fun skipNext(alarm: AlarmEntity) {
        viewModelScope.launch {
            val updatedSkip = if (alarm.skipEpochDay != null) {
                null
            } else {
                AlarmScheduleCalculator.getNextOccurrence(alarm, ZonedDateTime.now(), ignoreSkip = true)
                    ?.toLocalDate()
                    ?.toEpochDay()
            }
            repository.setSkipEpochDay(alarm.id, updatedSkip)
            AlarmScheduler.cancelSnooze(app, alarm.id)
            AlarmScheduler.scheduleAlarm(app, alarm.copy(skipEpochDay = updatedSkip))
        }
    }

    fun duplicateAlarm(alarm: AlarmEntity) {
        viewModelScope.launch {
            val copy = alarm.copy(
                id = 0L,
                label = if (alarm.label.isBlank()) "Copy" else "${alarm.label} (Copy)",
                skipEpochDay = null
            )
            val id = repository.saveAlarm(copy)
            if (copy.enabled) {
                AlarmScheduler.scheduleAlarm(app, copy.copy(id = id))
            }
        }
    }

    fun deleteAlarm(alarm: AlarmEntity) {
        viewModelScope.launch {
            AlarmScheduler.cancelAlarm(app, alarm.id)
            repository.deleteAlarm(alarm)
        }
    }

    fun testRing(alarm: AlarmEntity) {
        if (alarm.id <= 0L) return
        val intent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, true)
            putExtra(AlarmScheduler.EXTRA_LABEL, alarm.label.ifBlank { "WakeTFU!" })
            putExtra(AlarmScheduler.EXTRA_HOUR, alarm.hour)
            putExtra(AlarmScheduler.EXTRA_MINUTE, alarm.minute)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, alarm.vibrate)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, alarm.snoozeEnabled)
        }
        runCatching { ContextCompat.startForegroundService(app, intent) }
    }

    fun addQrCode(name: String, payload: String) {
        viewModelScope.launch {
            if (name.isBlank() || payload.isBlank()) return@launch
            repository.saveQrCode(QrCodeEntity(name = name.trim(), payload = payload.trim()))
        }
    }

    fun deleteQrCode(code: QrCodeEntity) {
        viewModelScope.launch {
            repository.deleteQrCode(code)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setUse24HourFormat(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setUse24HourFormat(enabled) }
    }

    fun setFocusLockEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setFocusLockEnabled(enabled) }
    }

    fun markGreetingSeen() {
        viewModelScope.launch { settingsStore.setGreetingSeen(true) }
    }

    fun updateMathSettings(mathSettings: GlobalMathSettings) {
        viewModelScope.launch { settingsStore.updateMathSettings(mathSettings) }
    }

    fun newAlarmTemplate(): AlarmEntity {
        val target = ZonedDateTime.now().plusMinutes(4)
        return AlarmEntity(
            hour = target.hour,
            minute = target.minute,
            repeatMode = RepeatMode.DAYS.name,
            daysOfWeekCsv = target.dayOfWeek.value.toString(),
            intervalDays = 2,
            anchorEpochDay = LocalDate.now().toEpochDay(),
            assignedCodeId = null
        )
    }
}
