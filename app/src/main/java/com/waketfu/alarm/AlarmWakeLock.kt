package com.waketfu.alarm

import android.content.Context
import android.os.PowerManager

/**
 * Shared PARTIAL_WAKE_LOCK across the AlarmReceiver -> AlarmService handoff so
 * Android cannot stall or sleep the CPU between broadcast delivery and audio playback.
 */
object AlarmWakeLock {
    private const val TAG = "WakeTFU:AlarmWakeLock"
    private const val MAX_HOLD_MILLIS = 10 * 60 * 1000L // 10-minute safety timeout

    @Volatile
    private var wakeLock: PowerManager.WakeLock? = null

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
    fun release() {
        runCatching {
            val existing = wakeLock
            if (existing != null && existing.isHeld) {
                existing.release()
            }
            wakeLock = null
        }
    }
}
