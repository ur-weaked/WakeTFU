package com.waketfu.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.waketfu.WakeTFUApp
import com.waketfu.data.AlarmEntity
import com.waketfu.data.AppSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.data.ThemeMode
import com.waketfu.ui.screens.RingingScreen
import com.waketfu.ui.theme.WakeTFUTheme
import kotlinx.coroutines.launch

class AlarmActivity : ComponentActivity() {
    private var focusLockActive = false
    private var leavingForSystemPrompt = false
    private var isRinging = true
    private var lastRelaunchAttemptElapsed = 0L
    private var currentAlarmId by mutableLongStateOf(-1L)
    private var intentVersion by mutableIntStateOf(0)
    private var currentIsTest by mutableStateOf(false)
    private var currentIsSnooze by mutableStateOf(false)
    private var backdropBlurWanted by mutableStateOf(true)
    private var isCrossWindowBlurActive by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        enableLockScreenFlags()

        val app = application as WakeTFUApp
        currentAlarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        currentIsTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)
        currentIsSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, false)
        handleCancelSnoozeIfRequested(intent)

        lifecycleScope.launch {
            AlarmService.stopEvents.collect { stoppedId ->
                if (stoppedId <= 0L || stoppedId == currentAlarmId) {
                    isRinging = false
                    finishAndRemoveTask()
                }
            }
        }

        setContent {
            val settings by app.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val servicePauseState by AlarmService.pauseState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(Unit) {
                // Ringing screen backdrop is always dark regardless of system Light/Dark mode.
                val darkBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = darkBarStyle, navigationBarStyle = darkBarStyle)
            }

            LaunchedEffect(settings.focusLockEnabled) {
                focusLockActive = settings.focusLockEnabled
            }

            var alarm by remember { mutableStateOf<AlarmEntity?>(null) }
            var assignedCode by remember { mutableStateOf<QrCodeEntity?>(null) }

            LaunchedEffect(currentAlarmId, intentVersion) {
                val loaded = app.repository.getAlarm(currentAlarmId)
                alarm = loaded
                assignedCode = loaded?.assignedCodeId?.let { app.repository.getQrCode(it) }
            }

            WakeTFUTheme(darkTheme = darkTheme) {
                BackHandler(enabled = true) {
                    // Prevent accidental back dismissal while ringing
                }
                key(currentAlarmId) {
                    val initialPhaseHint = remember(currentAlarmId) {
                        val snap = AlarmService.pauseState.value
                        if (snap.hasActiveSession && snap.alarmId == currentAlarmId) {
                            snap.phaseHint
                        } else {
                            AlarmService.PHASE_RINGING
                        }
                    }
                    val effectiveIsSnooze = currentIsSnooze ||
                        (servicePauseState.hasActiveSession &&
                            servicePauseState.alarmId == currentAlarmId &&
                            servicePauseState.isSnooze)
                    RingingScreen(
                        alarm = alarm,
                        activeAlarmId = currentAlarmId,
                        assignedCode = assignedCode,
                        mathSettings = settings.mathSettings,
                        use24HourFormat = settings.use24HourFormat,
                        isSnooze = effectiveIsSnooze,
                        blurActive = isCrossWindowBlurActive,
                        initialPhaseHint = initialPhaseHint,
                        servicePauseState = servicePauseState,
                        onRingingBackdropChange = { wantBlur ->
                            backdropBlurWanted = wantBlur
                            applyWindowBackdropBlur(wantBlur)
                        },
                        onPauseRinging = { phaseHint ->
                            sendServiceAction(
                                action = AlarmService.ACTION_PAUSE_RINGING,
                                phaseHint = phaseHint
                            )
                        },
                        onResumeRinging = { phaseHint ->
                            sendServiceAction(
                                action = AlarmService.ACTION_RESUME_RINGING,
                                phaseHint = phaseHint
                            )
                        },
                        onDismiss = {
                            completeAlarm(isTest = currentIsTest, alarm = alarm)
                        },
                        onSnooze = {
                            val loaded = alarm
                            if (!effectiveIsSnooze && loaded != null && loaded.snoozeEnabled) {
                                AlarmScheduler.scheduleSnooze(
                                    context = this,
                                    alarmId = loaded.id,
                                    minutes = loaded.snoozeMinutes,
                                    label = loaded.label.ifBlank { "WakeTFU!" },
                                    vibrate = loaded.vibrate
                                )
                                stopServiceAndFinish()
                            }
                        },
                        onOpeningSystemSettings = { leavingForSystemPrompt = true },
                        onRequestCameraPermission = { launchPrompt ->
                            requestUnlockedThen(launchPrompt)
                        },
                        onPermissionPromptFinished = {
                            leavingForSystemPrompt = false
                        }
                    )
                }
            }
        }
    }

    // Block hardware volume buttons while an alarm is active
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isRinging && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        currentAlarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
        currentIsTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, currentIsTest)
        currentIsSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_SNOOZE, currentIsSnooze)
        intentVersion += 1
        isRinging = true
        handleCancelSnoozeIfRequested(intent)
    }

    private fun handleCancelSnoozeIfRequested(incoming: Intent?) {
        if (incoming == null || !incoming.getBooleanExtra(EXTRA_CANCEL_SNOOZE, false)) return
        incoming.removeExtra(EXTRA_CANCEL_SNOOZE)
        currentIsSnooze = true
        val alarmId = currentAlarmId
        if (alarmId <= 0L) return

        val app = applicationContext
        AlarmScheduler.cancelSnooze(app, alarmId)
        AlarmEventLog.record(app, "Snooze ended #$alarmId (re-ringing)")

        val label = incoming.getStringExtra(AlarmScheduler.EXTRA_LABEL)?.ifBlank { "Alarm" } ?: "Alarm"
        val vibrate = incoming.getBooleanExtra(AlarmScheduler.EXTRA_VIBRATE, true)
        val ringIntent = Intent(app, AlarmService::class.java).apply {
            action = AlarmService.ACTION_START_RINGING
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, true)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, false)
            putExtra(AlarmScheduler.EXTRA_OPEN_IMMEDIATELY, false)
            putExtra(AlarmScheduler.EXTRA_LABEL, label)
            putExtra(AlarmScheduler.EXTRA_VIBRATE, vibrate)
            putExtra(AlarmScheduler.EXTRA_SNOOZE_ENABLED, false)
            putExtra(AlarmScheduler.EXTRA_SCHEDULED_AT_MILLIS, System.currentTimeMillis())
        }
        runCatching { ContextCompat.startForegroundService(app, ringIntent) }
    }

    override fun onResume() {
        super.onResume()
        leavingForSystemPrompt = false
        AlarmService.isAlarmScreenVisible = true
        if (isRinging) {
            sendServiceAction(AlarmService.ACTION_QUIET_NOTIFICATION)
        }
        applyWindowBackdropBlur(backdropBlurWanted)
    }

    override fun onPause() {
        AlarmService.isAlarmScreenVisible = false
        super.onPause()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        enforceFocusLock()
    }

    override fun onStop() {
        super.onStop()
        enforceFocusLock()
    }

    private fun enforceFocusLock() {
        if (isFinishing || isChangingConfigurations) return
        if (!focusLockActive || leavingForSystemPrompt || !isRinging || currentAlarmId <= 0L) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return

        // Always cancel any active pause immediately so switching apps never buys silence,
        // even on Android 14+ / OEMs that block pulling the UI back over the launcher.
        val now = SystemClock.elapsedRealtime()
        if (now - lastRelaunchAttemptElapsed < 400L) return
        lastRelaunchAttemptElapsed = now

        sendServiceAction(
            action = AlarmService.ACTION_RESUME_RINGING,
            fromFocusLock = true
        )

        val relaunch = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, currentIsTest)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, currentIsSnooze)
        }
        runCatching { startActivity(relaunch) }
    }

    private fun requestUnlockedThen(action: () -> Unit) {
        leavingForSystemPrompt = true
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguardManager != null && keyguardManager.isKeyguardLocked) {
            keyguardManager.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        leavingForSystemPrompt = true
                        action()
                    }

                    override fun onDismissCancelled() {
                        leavingForSystemPrompt = false
                    }

                    override fun onDismissError() {
                        leavingForSystemPrompt = false
                    }
                }
            )
        } else {
            action()
        }
    }

    private fun sendServiceAction(
        action: String,
        phaseHint: String? = null,
        fromFocusLock: Boolean = false
    ) {
        val intent = Intent(this, AlarmService::class.java).apply {
            this.action = action
            if (phaseHint != null) {
                putExtra(AlarmService.EXTRA_PHASE_HINT, phaseHint)
            }
            if (fromFocusLock) {
                putExtra(AlarmService.EXTRA_FROM_FOCUS_LOCK, true)
            }
        }
        try {
            startService(intent)
        } catch (_: IllegalStateException) {
            if (action == AlarmService.ACTION_STOP_RINGING) {
                runCatching { stopService(Intent(this, AlarmService::class.java)) }
            }
        }
    }

    private fun completeAlarm(isTest: Boolean, alarm: AlarmEntity?) {
        // Immediately kill playback & mark inactive before any async DB work so the pause timer cannot race.
        isRinging = false
        sendServiceAction(AlarmService.ACTION_STOP_RINGING)

        if (isTest || alarm == null) {
            finishAndRemoveTask()
            return
        }

        val app = application as WakeTFUApp
        lifecycleScope.launch {
            try {
                if (alarm.repeatModeEnum() == RepeatMode.ONCE) {
                    AlarmScheduler.cancelAlarm(this@AlarmActivity, alarm.id)
                    if (alarm.deleteAfterRinging) {
                        app.repository.deleteAlarm(alarm)
                    } else {
                        app.repository.setAlarmEnabled(alarm.id, false)
                    }
                } else {
                    AlarmScheduler.cancelSnooze(this@AlarmActivity, alarm.id)
                    app.repository.setSkipEpochDay(alarm.id, null)
                    AlarmScheduler.scheduleAlarm(this@AlarmActivity, alarm.copy(skipEpochDay = null))
                }
            } finally {
                finishAndRemoveTask()
            }
        }
    }

    private fun stopServiceAndFinish() {
        isRinging = false
        sendServiceAction(AlarmService.ACTION_STOP_RINGING)
        finishAndRemoveTask()
    }

    private fun enableLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
        @Suppress("DEPRECATION")
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        applyWindowBackdropBlur(backdropBlurWanted)
    }

    private fun applyWindowBackdropBlur(wantBlur: Boolean) {
        if (!wantBlur) {
            // SCANNING and MATH must be crisp, opaque, and never blurred through SurfaceView holes.
            window.clearFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER or
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                }
            }
            window.attributes = window.attributes.apply {
                dimAmount = 0f
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    blurBehindRadius = 0
                }
            }
            isCrossWindowBlurActive = false
            return
        }

        window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        // 40% of previous 48dp blur = ~19dp for a lighter frosted look where wallpaper remains recognizable.
        val blurPx = (19f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
        var blurApplied = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val enabled = windowManager.isCrossWindowBlurEnabled
                if (enabled) {
                    window.addFlags(
                        WindowManager.LayoutParams.FLAG_BLUR_BEHIND or
                            WindowManager.LayoutParams.FLAG_DIM_BEHIND
                    )
                    window.setBackgroundBlurRadius(blurPx)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = blurPx
                        dimAmount = 0.20f
                    }
                    blurApplied = true
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                    window.setBackgroundBlurRadius(0)
                }
            }
        }
        if (!blurApplied) {
            // Non-blur devices: let RingingScreen draw ONE balanced dark navy scrim (~53%) without stacking window dim.
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.attributes = window.attributes.apply {
                dimAmount = 0f
            }
        }
        isCrossWindowBlurActive = blurApplied
    }

    companion object {
        const val EXTRA_CANCEL_SNOOZE = "extra_cancel_snooze"
    }
}
