package com.waketfu

import android.app.Application
import com.waketfu.alarm.AlarmNotifications
import com.waketfu.alarm.AlarmService
import com.waketfu.data.AlarmRepository
import com.waketfu.data.SettingsStore
import com.waketfu.data.WakeTFUDatabase

class WakeTFUApp : Application() {
    lateinit var database: WakeTFUDatabase
        private set
    lateinit var repository: AlarmRepository
        private set
    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        database = WakeTFUDatabase.getInstance(this)
        repository = AlarmRepository(database)
        settingsStore = SettingsStore(this)
        runCatching { AlarmService.ensureRingingChannel(this) }
        runCatching { AlarmNotifications.ensureUpcomingChannel(this) }
        runCatching { AlarmNotifications.ensureSnoozeChannel(this) }
    }
}
