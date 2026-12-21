package com.waketfu.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.waketfu.WakeTFUApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        val app = context.applicationContext as WakeTFUApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                runCatching {
                    val alarms = app.repository.getEnabledAlarms()
                    alarms.forEach { alarm ->
                        AlarmScheduler.scheduleAlarm(app, alarm)
                    }
                    AlarmEventLog.record(
                        app,
                        "Rescheduled ${alarms.size} alarm(s) (${action.substringAfterLast('.')})"
                    )
                }.onFailure { err ->
                    AlarmEventLog.record(app, "Boot reschedule failed: ${err.javaClass.simpleName}")
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )
    }
}
