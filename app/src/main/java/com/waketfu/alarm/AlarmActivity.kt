package com.waketfu.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    private var currentAlarmId by mutableLongStateOf(-1L)
    private var currentIsTest by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        enableLockScreenFlags()

        val app = application as WakeTFUApp
        currentAlarmId = intent.getLongExtra(AlarmScheduler.EXTRA_ALARM_ID, -1L)
        currentIsTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)

        lifecycleScope.launch {
            AlarmService.stopEvents.collect { stoppedId ->
                if (stoppedId <= 0L || stoppedId == currentAlarmId) {
                    isRinging = false
                    finish()
                }
            }
        }

        setContent {
            val settings by app.settingsStore.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(darkTheme) {
                val style = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LaunchedEffect(settings.focusLockEnabled) {
                focusLockActive = settings.focusLockEnabled
            }

            var alarm by remember { mutableStateOf<AlarmEntity?>(null) }
            var assignedCode by remember { mutableStateOf<QrCodeEntity?>(null) }

            LaunchedEffect(currentAlarmId) {
                val loaded = app.repository.getAlarm(currentAlarmId)
                alarm = loaded
                assignedCode = loaded?.assignedCodeId?.let { app.repository.getQrCode(it) }
            }

            WakeTFUTheme(darkTheme = darkTheme) {
                BackHandler(enabled = true) {
                    // Prevent accidental back dismissal while ringing
                }
                key(currentAlarmId) {
                    RingingScreen(
                        alarm = alarm,
                        assignedCode = assignedCode,
                        mathSettings = settings.mathSettings,
                        use24HourFormat = settings.use24HourFormat,
                        onPauseRinging = { sendServiceAction(AlarmService.ACTION_PAUSE_RINGING) },
                        onResumeRinging = { sendServiceAction(AlarmService.ACTION_RESUME_RINGING) },
                        onDismiss = {
                            completeAlarm(isTest = currentIsTest, alarm = alarm)
                        },
                        onSnooze = {
                            val loaded = alarm
                            if (loaded != null && loaded.snoozeEnabled) {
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
        isRinging = true
    }

    override fun onResume() {
        super.onResume()
        leavingForSystemPrompt = false
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (focusLockActive && !leavingForSystemPrompt && isRinging && currentAlarmId > 0L) {
            val relaunch = Intent(this, AlarmActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
                putExtra(AlarmScheduler.EXTRA_IS_TEST, currentIsTest)
            }
            runCatching { startActivity(relaunch) }
        }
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

    private fun sendServiceAction(action: String) {
        val intent = Intent(this, AlarmService::class.java).apply { this.action = action }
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
            finish()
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
                    app.repository.setSkipEpochDay(alarm.id, null)
                    AlarmScheduler.scheduleAlarm(this@AlarmActivity, alarm.copy(skipEpochDay = null))
                }
            } finally {
                finish()
            }
        }
    }

    private fun stopServiceAndFinish() {
        isRinging = false
        sendServiceAction(AlarmService.ACTION_STOP_RINGING)
        finish()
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
    }
}
