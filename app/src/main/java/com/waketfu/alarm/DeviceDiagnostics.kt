package com.waketfu.alarm

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * Builds a concise runtime OS restriction snapshot for the Alarms Events dialog
 * so background freezes or standby bucketing can be diagnosed immediately.
 */
object DeviceDiagnostics {
    fun buildSummary(context: Context): String {
        val app = context.applicationContext
        val device = "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"

        val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = runCatching { pm?.isIgnoringBatteryOptimizations(app.packageName) == true }.getOrDefault(false)
        val powerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)

        val bgRestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                am?.isBackgroundRestricted == true
            }.getOrDefault(false)
        } else {
            false
        }

        val standbyLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val usm = app.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                when (usm?.appStandbyBucket) {
                    UsageStatsManager.STANDBY_BUCKET_ACTIVE -> "active"
                    UsageStatsManager.STANDBY_BUCKET_WORKING_SET -> "working"
                    UsageStatsManager.STANDBY_BUCKET_FREQUENT -> "frequent"
                    UsageStatsManager.STANDBY_BUCKET_RARE -> "rare"
                    45 -> "restricted" // STANDBY_BUCKET_RESTRICTED (API 30+)
                    5 -> "exempted" // STANDBY_BUCKET_EXEMPTED
                    else -> "unknown"
                }
            }.getOrDefault("unknown")
        } else {
            "n/a"
        }

        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val fullScreenAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { nm?.canUseFullScreenIntent() == true }.getOrDefault(false)
        } else {
            true
        }
        val exactAllowed = if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2) {
            runCatching {
                val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                alarmManager?.canScheduleExactAlarms() == true
            }.getOrDefault(false)
        } else {
            true
        }
        val ringImp = runCatching {
            nm?.getNotificationChannel(AlarmService.CHANNEL_ID)?.importance?.toString() ?: "missing"
        }.getOrDefault("err")

        return buildString {
            appendLine(device)
            append("bgRestricted=$bgRestricted · standby=$standbyLabel · powerSave=$powerSave · battOptOff=$batteryUnrestricted")
            appendLine()
            append("exact=$exactAllowed · fsi=$fullScreenAllowed · ringImp=$ringImp")
        }
    }

    fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive == true
        val locked = km?.isKeyguardLocked == true
        return !interactive || locked
    }

    fun currentScreenState(context: Context): String {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val interactive = pm?.isInteractive == true
        val locked = km?.isKeyguardLocked == true
        return when {
            !interactive -> "screen=off"
            locked -> "screen=locked"
            else -> "screen=on"
        }
    }
}
