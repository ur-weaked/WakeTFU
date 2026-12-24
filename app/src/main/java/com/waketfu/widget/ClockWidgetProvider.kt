package com.waketfu.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.widget.RemoteViews
import com.waketfu.MainActivity
import com.waketfu.R
import com.waketfu.WakeTFUApp
import com.waketfu.data.SettingsStore
import com.waketfu.domain.AlarmScheduleCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Flush-left home-screen clock widget with three tap targets:
 * - Big clock -> device's stock Clock app (excluding WakeTFU! to avoid chooser; falls back to WakeTFU!)
 * - Date (EEE, dd MMM) -> device Calendar app opened to today
 * - Next alarm / "Set alarm" -> WakeTFU! (opens New Alarm editor when no alarm is set anywhere)
 */
class ClockWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateAsync(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action in REFRESH_ACTIONS) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, ClockWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                updateAsync(context, manager, ids)
            }
        }
    }

    private fun updateAsync(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
            try {
                val views = buildRemoteViews(appContext)
                appWidgetIds.forEach { widgetId ->
                    manager.updateAppWidget(widgetId, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val REQUEST_CLOCK = 4101
        private const val REQUEST_DATE = 4102
        private const val REQUEST_ALARM = 4103

        private val timeFmt24 = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        private val timeFmt12 = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())
        private val dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.getDefault())

        private val REFRESH_ACTIONS = setOf(
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED
        )

        fun refresh(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(ComponentName(appContext, ClockWidgetProvider::class.java))
                if (ids.isEmpty()) return
                CoroutineScope(Dispatchers.IO + SupervisorJob()).launch {
                    val views = buildRemoteViews(appContext)
                    ids.forEach { widgetId ->
                        manager.updateAppWidget(widgetId, views)
                    }
                }
            }
        }

        private suspend fun buildRemoteViews(context: Context): RemoteViews {
            val use24Hour = SettingsStore.readUse24HourFormat(context)
            val views = RemoteViews(context.packageName, R.layout.clock_widget)

            val clockPattern = if (use24Hour) "HH:mm" else "h:mm"
            views.setCharSequence(R.id.widget_clock, "setFormat12Hour", clockPattern)
            views.setCharSequence(R.id.widget_clock, "setFormat24Hour", clockPattern)

            val nextInfo = runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
                am.nextAlarmClock
            }.getOrNull()

            val alarmText = if (nextInfo != null) {
                val zoned = Instant.ofEpochMilli(nextInfo.triggerTime).atZone(ZoneId.systemDefault())
                val timePart = (if (use24Hour) timeFmt24 else timeFmt12).format(zoned)
                val dayPart = if (zoned.toLocalDate() != LocalDate.now()) "${dayFmt.format(zoned)} " else ""
                val ownLabel = if (nextInfo.showIntent?.creatorPackage == context.packageName) {
                    resolveWakeTfuNextLabel(context)
                } else {
                    null
                }
                if (!ownLabel.isNullOrBlank()) {
                    "$ownLabel $dayPart$timePart"
                } else {
                    "$dayPart$timePart"
                }
            } else {
                "Set alarm"
            }

            views.setTextViewText(R.id.widget_alarm_text, alarmText)
            views.setOnClickPendingIntent(R.id.widget_clock, buildClockPendingIntent(context))
            views.setOnClickPendingIntent(R.id.widget_date, buildCalendarPendingIntent(context))
            views.setOnClickPendingIntent(
                R.id.widget_alarm_container,
                buildWakeTfuPendingIntent(context, openNewAlarm = nextInfo == null)
            )
            return views
        }

        private suspend fun resolveWakeTfuNextLabel(context: Context): String? = runCatching {
            val app = context.applicationContext as? WakeTFUApp ?: return@runCatching null
            val enabled = app.repository.getEnabledAlarms()
            val next = AlarmScheduleCalculator.getNextAlarmAcrossAll(enabled, ZonedDateTime.now())
            next?.first?.label?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()

        private fun buildClockPendingIntent(context: Context): PendingIntent {
            val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val externalClock = runCatching {
                context.packageManager.queryIntentActivities(showAlarms, 0)
                    .firstOrNull { it.activityInfo.packageName != context.packageName }
            }.getOrNull()

            val targetIntent = if (externalClock != null) {
                Intent(AlarmClock.ACTION_SHOW_ALARMS).apply {
                    setClassName(externalClock.activityInfo.packageName, externalClock.activityInfo.name)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_CLOCK,
                targetIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildCalendarPendingIntent(context: Context): PendingIntent {
            val calendarIntent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("content://com.android.calendar/time/${System.currentTimeMillis()}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_DATE,
                calendarIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun buildWakeTfuPendingIntent(context: Context, openNewAlarm: Boolean): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(MainActivity.EXTRA_OPEN_NEW_ALARM, openNewAlarm)
            }
            return PendingIntent.getActivity(
                context,
                REQUEST_ALARM,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
