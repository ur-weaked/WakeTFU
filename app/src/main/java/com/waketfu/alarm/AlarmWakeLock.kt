package com.waketfu.alarm

import android.content.Context
import android.os.PowerManager

/**
 * Shared wake locks held by AlarmService during alarm delivery and playback so
 * Android cannot stall the CPU or leave the screen dark when an alarm starts ringing.
 */
object AlarmWakeLock {
    private const val TAG = "WakeTFU:AlarmWakeLock"
    private const val SCREEN_TAG = "WakeTFU:AlarmScreenWake"
    private const val MAX_HOLD_MILLIS = 10 * 60 * 1000L // 10-minute safety timeout
    private const val SCREEN_WAKE_MILLIS = 10 * 1000L // brief 10-second display wakeup pulse

    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null

    @Volatile
    private var screenWakeLock: PowerManager.WakeLock? = null

    @Synchronized
    fun acquire(context: Context, timeoutMillis: Long = MAX_HOLD_MILLIS) {
        runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val existing = wakeLock
            if (existing != null && existing.isHeld) {
                existing.release()
            }
            val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, TAG).apply {
                setReferenceCounted(false)
                acquire(timeoutMillis)
            }
            wakeLock = lock
        }
    }

    @Synchronized
    fun acquireScreenWake(context: Context, timeoutMillis: Long = SCREEN_WAKE_MILLIS) {
        runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as PowerManager
            val existing = screenWakeLock
            if (existing != null && existing.isHeld) {
                existing.release()
            }
            @Suppress("DEPRECATION")
            val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
            val lock = pm.newWakeLock(flags, SCREEN_TAG).apply {
                setReferenceCounted(false)
                acquire(timeoutMillis)
            }
            screenWakeLock = lock
        }
    }

    @Synchronized
    fun release() {
        runCatching {
            val existing = wakeLock
            if (existing != null && existing.isHeld) {
                existing.release()
            }
            wakeLock = null
        }
        runCatching {
            val existingScreen = screenWakeLock
            if (existingScreen != null && existingScreen.isHeld) {
                existingScreen.release()
            }
            screenWakeLock = null
        }
    }
}
