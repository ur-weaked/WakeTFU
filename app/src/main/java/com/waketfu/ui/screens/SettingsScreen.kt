package com.waketfu.ui.screens

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DoNotDisturbOff
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waketfu.BuildConfig
import com.waketfu.alarm.AlarmEventLog
import com.waketfu.alarm.AlarmScheduler
import com.waketfu.alarm.AlarmService
import com.waketfu.alarm.DeviceDiagnostics
import com.waketfu.data.AlarmEntity
import com.waketfu.data.AppSettings
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.ThemeMode
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.ui.components.ExpressiveSwitch
import com.waketfu.ui.components.LeadingCircleBadge
import com.waketfu.ui.components.SlidingSegmentedControl
import com.waketfu.ui.components.groupedItemShape
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class PermissionEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val granted: Boolean?,
    val onClick: () -> Unit
)

@Composable
fun SettingsScreen(
    settings: AppSettings,
    alarms: List<AlarmEntity>,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUse24HourChange: (Boolean) -> Unit,
    onFocusLockChange: (Boolean) -> Unit,
    onMathSettingsChange: (GlobalMathSettings) -> Unit,
    onTestRing: (AlarmEntity) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val math = settings.mathSettings

    var refreshTick by remember { mutableIntStateOf(0) }
    var showEventsDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshTick += 1 }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { refreshTick += 1 }

    val cameraGranted = remember(context, refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }
    val notificationsGranted = remember(context, refreshTick) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) true
        else ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val exactAlarmsGranted = remember(context, refreshTick) {
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.canScheduleExactAlarms()
        } else {
            true
        }
    }
    val fullScreenGranted = remember(context, refreshTick) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) true
        else {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.canUseFullScreenIntent()
        }
    }
    val lockScreenAlertsReady = remember(context, refreshTick, notificationsGranted) {
        if (!notificationsGranted) false
        else {
            runCatching {
                AlarmService.ensureRingingChannel(context)
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = nm.getNotificationChannel(AlarmService.CHANNEL_ID)
                channel != null &&
                    channel.importance >= NotificationManager.IMPORTANCE_HIGH &&
                    channel.lockscreenVisibility != Notification.VISIBILITY_SECRET
            }.getOrDefault(false)
        }
    }
    val batteryUnrestricted = remember(context, refreshTick) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        pm.isIgnoringBatteryOptimizations(context.packageName)
    }
    val dndGranted = remember(context, refreshTick) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.isNotificationPolicyAccessGranted
    }
    val nextSystemAlarm = remember(context, refreshTick, alarms) {
        AlarmScheduler.getNextSystemAlarmInfo(context)
    }
    val eventLog = remember(context, refreshTick, showEventsDialog) {
        AlarmEventLog.readAll(context)
    }
    val diagnosticsSummary = remember(context, refreshTick, showEventsDialog) {
        DeviceDiagnostics.buildSummary(context)
    }
    val eventsNow = remember(refreshTick, showEventsDialog) { ZonedDateTime.now() }
    val upcomingAlarms = remember(alarms, eventsNow) {
        alarms.filter { it.enabled }
            .mapNotNull { alarm ->
                AlarmScheduleCalculator.getNextOccurrence(alarm, eventsNow)?.let { next -> alarm to next }
            }
            .sortedBy { it.second }
    }

    fun openAppDetails() {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
            )
        }
    }

    fun openAutoStartSettings() {
        val candidates = listOf(
            // Transsion (itel, Tecno, Infinix) Phone Master
            Intent().setComponent(
                ComponentName("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity")
            ),
            Intent().setComponent(
                ComponentName("com.transsion.phonemanager", "com.cyin.himgr.autostart.AutoStartActivity")
            ),
            Intent().setComponent(
                ComponentName("com.itel.phonemanager", "com.cyin.himgr.autostart.AutoStartActivity")
            ),
            // Common OEM auto-start screens
            Intent().setComponent(
                ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            ),
            Intent().setComponent(
                ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")
            ),
            Intent().setComponent(
                ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity")
            ),
            Intent().setComponent(
                ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")
            ),
            Intent().setComponent(
                ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
            )
        )
        val launched = candidates.any { intent ->
            runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }
        if (!launched) {
            openAppDetails()
        }
    }

    fun toggleOp(target: String) {
        val next = when (target) {
            "add" -> math.copy(add = !math.add)
            "sub" -> math.copy(subtract = !math.subtract)
            "mul" -> math.copy(multiply = !math.multiply)
            "div" -> math.copy(divide = !math.divide)
            else -> math
        }
        if (next.add || next.subtract || next.multiply || next.divide) {
            onMathSettingsChange(next)
        }
    }

    val permissions = buildList {
        add(
            PermissionEntry(
                title = "Camera",
                subtitle = "Pick \"While using the app\" for instant scans.",
                icon = Icons.Default.CameraAlt,
                granted = cameraGranted,
                onClick = {
                    if (cameraGranted) openAppDetails()
                    else cameraLauncher.launch(Manifest.permission.CAMERA)
                }
            )
        )
        add(
            PermissionEntry(
                title = "Notifications",
                subtitle = "Shows ringing alarms over your lock screen.",
                icon = Icons.Default.Notifications,
                granted = notificationsGranted,
                onClick = {
                    if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                            )
                        }.onFailure { openAppDetails() }
                    }
                }
            )
        )
        add(
            PermissionEntry(
                title = "Lock-screen alerts",
                subtitle = "Verify \"Show on lock screen\" is enabled for alarms.",
                icon = Icons.Default.ScreenLockPortrait,
                granted = lockScreenAlertsReady,
                onClick = {
                    runCatching {
                        AlarmService.ensureRingingChannel(context)
                        context.startActivity(
                            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                putExtra(Settings.EXTRA_CHANNEL_ID, AlarmService.CHANNEL_ID)
                            }
                        )
                    }.onFailure {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                }
                            )
                        }.onFailure { openAppDetails() }
                    }
                }
            )
        )
        // Exact alarms toggle only applies on Android 12 / 12L (API 31–32).
        // Android 13+ auto-grants USE_EXACT_ALARM as a non-toggleable alarm clock permission.
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2) {
            add(
                PermissionEntry(
                    title = "Exact alarms",
                    subtitle = "Lets alarms ring at the exact time.",
                    icon = Icons.Default.Alarm,
                    granted = exactAlarmsGranted,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                            )
                        }.onFailure { openAppDetails() }
                    }
                )
            )
        }
        // Full-screen intent toggle was introduced in Android 14 (API 34).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            add(
                PermissionEntry(
                    title = "Full-screen alarms",
                    subtitle = "Opens the alarm screen automatically.",
                    icon = Icons.Default.Fullscreen,
                    granted = fullScreenGranted,
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                            )
                        }.onFailure { openAppDetails() }
                    }
                )
            )
        }
        add(
            PermissionEntry(
                title = "Battery & background",
                subtitle = "Stops your phone from closing WakeTFU!",
                icon = Icons.Default.BatteryAlert,
                granted = batteryUnrestricted,
                onClick = {
                    if (!batteryUnrestricted) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                }
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                            }.onFailure { openAppDetails() }
                        }
                    } else {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }.onFailure { openAppDetails() }
                    }
                }
            )
        )
        add(
            PermissionEntry(
                title = "Auto start",
                subtitle = "Allow WakeTFU! to wake up after long idle periods.",
                icon = Icons.Default.RocketLaunch,
                granted = null,
                onClick = { openAutoStartSettings() }
            )
        )
    }
    val detectablePermissions = permissions.filter { it.granted != null }
    val grantedCount = detectablePermissions.count { it.granted == true }

    val testTarget = alarms.firstOrNull { it.enabled } ?: alarms.firstOrNull()
    val nextAlarmLabel = nextSystemAlarm?.let { (millis, ownerPkg) ->
        val pattern = if (settings.use24HourFormat) "EEE, MMM d · HH:mm" else "EEE, MMM d · h:mm a"
        val fmt = DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        val timeText = fmt.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
        val owner = when (ownerPkg) {
            context.packageName -> "WakeTFU!"
            null -> "unknown app"
            else -> ownerPkg
        }
        "$timeText ($owner)"
    } ?: "No alarm registered with Android"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Preferences",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Surface(
                    shape = groupedItemShape(0, 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LeadingCircleBadge(
                                icon = Icons.Default.Palette,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Theme",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        SlidingSegmentedControl(
                            items = ThemeMode.entries,
                            selectedItem = settings.themeMode,
                            label = { it.label },
                            onSelect = onThemeModeChange
                        )
                    }
                }

                Surface(
                    shape = groupedItemShape(1, 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    onClick = { onUse24HourChange(!settings.use24HourFormat) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LeadingCircleBadge(
                                icon = Icons.Default.Schedule,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Column {
                                Text("24-hour clock", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (settings.use24HourFormat) "18:30 format" else "6:30 PM format",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        ExpressiveSwitch(
                            checked = settings.use24HourFormat,
                            onCheckedChange = onUse24HourChange
                        )
                    }
                }

                Surface(
                    shape = groupedItemShape(2, 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    onClick = { onFocusLockChange(!settings.focusLockEnabled) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LeadingCircleBadge(
                                icon = Icons.Default.Lock,
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Column {
                                Text("Focus lock", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "Brings the alarm screen back if you try to switch apps.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        ExpressiveSwitch(
                            checked = settings.focusLockEnabled,
                            onCheckedChange = onFocusLockChange
                        )
                    }
                }

                Surface(
                    shape = groupedItemShape(3, 4),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                        }.onFailure { openAppDetails() }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LeadingCircleBadge(
                            icon = Icons.Default.DoNotDisturbOff,
                            containerColor = if (dndGranted) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            contentColor = if (dndGranted) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "DND volume override",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (dndGranted) {
                                    "Full volume even in Do Not Disturb."
                                } else {
                                    "Keeps full volume in Do Not Disturb."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (dndGranted) "On" else "Allow",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (dndGranted) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            }
                        )
                    }
                }
            }
        }

        // Group 2: Permissions block with circular check badges
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Permissions",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "$grantedCount of ${detectablePermissions.size} ready",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                permissions.forEachIndexed { index, entry ->
                    Surface(
                        shape = groupedItemShape(index, permissions.size),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        onClick = entry.onClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LeadingCircleBadge(
                                icon = entry.icon,
                                containerColor = when {
                                    entry.granted == true -> if (isDark) Color(0xFF1A4D33) else Color(0xFFDCFCE7)
                                    entry.granted == false -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                contentColor = when {
                                    entry.granted == true -> if (isDark) Color(0xFF86EFAC) else Color(0xFF15803D)
                                    entry.granted == false -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = entry.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = when (entry.granted) {
                                    true -> "On"
                                    false -> "Allow"
                                    null -> "Open"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (entry.granted == false) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        // Group 3: Test alarm & system check
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Alarm check",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Surface(
                    shape = groupedItemShape(0, 2),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    enabled = testTarget != null,
                    onClick = { testTarget?.let(onTestRing) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LeadingCircleBadge(
                            icon = Icons.Default.PlayArrow,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Test alarm",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (testTarget != null) "Test next alarm" else "Create an alarm first.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Surface(
                    shape = groupedItemShape(1, 2),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    onClick = { showEventsDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LeadingCircleBadge(
                            icon = Icons.Default.History,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Alarms Events",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "View recent alarm activity & device status",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Group 4: Emergency math exit rules
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Emergency exit rules",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LeadingCircleBadge(
                            icon = Icons.Default.Calculate,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Column {
                            Text("Math fallback", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Used whenever you tap the emergency exit.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Equations to solve", fontWeight = FontWeight.Medium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = {
                                onMathSettingsChange(math.copy(problemCount = (math.problemCount - 1).coerceAtLeast(1)))
                            }) { Text("−") }
                            Text(
                                text = math.problemCount.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            OutlinedButton(onClick = {
                                onMathSettingsChange(math.copy(problemCount = (math.problemCount + 1).coerceAtMost(20)))
                            }) { Text("+") }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Allowed operators", fontWeight = FontWeight.Medium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val ops = listOf(
                                Triple("add", "+", math.add) to "Addition",
                                Triple("sub", "−", math.subtract) to "Subtraction",
                                Triple("mul", "×", math.multiply) to "Multiplication",
                                Triple("div", "÷", math.divide) to "Division"
                            )
                            ops.forEach { (item, a11yLabel) ->
                                val (key, symbol, selected) = item
                                FilledTonalButton(
                                    onClick = { toggleOp(key) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(54.dp)
                                        .semantics { contentDescription = a11yLabel }
                                ) {
                                    Text(
                                        text = symbol,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Reset progress on mistake", fontWeight = FontWeight.Medium)
                            Text(
                                "Start back at equation 1 after a wrong answer.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ExpressiveSwitch(
                            checked = math.resetOnMistake,
                            onCheckedChange = { onMathSettingsChange(math.copy(resetOnMistake = it)) }
                        )
                    }
                }
            }
        }

        // Centered two-line footer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Wake The F*ck Up!",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = "${BuildConfig.VERSION_NAME} • weaked",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showEventsDialog) {
        AlertDialog(
            onDismissRequest = { showEventsDialog = false },
            title = { Text("Alarms Events") },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Next OS alarm: $nextAlarmLabel",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = diagnosticsSummary,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (upcomingAlarms.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "WakeTFU! active alarms",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        upcomingAlarms.forEach { (alarm, nextDate) ->
                            val (t, p) = formatClock(alarm.hour, alarm.minute, settings.use24HourFormat)
                            val clockText = if (p.isNotEmpty()) "$t $p" else t
                            val labelPart = alarm.label.ifBlank { "Untitled alarm" }
                            val rel = AlarmScheduleCalculator.formatRelativeDate(nextDate, eventsNow)
                            val countdown = AlarmScheduleCalculator.formatCountdown(nextDate, eventsNow)
                            Text(
                                text = "$clockText · $labelPart — $rel ($countdown)",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    )
                    if (eventLog.isEmpty()) {
                        Text(
                            text = "No events recorded yet. Schedule or test an alarm to see delivery timing here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        eventLog.forEach { entry ->
                            Text(
                                text = entry,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEventsDialog = false }) { Text("Close") }
            },
            dismissButton = {
                if (eventLog.isNotEmpty()) {
                    TextButton(onClick = {
                        AlarmEventLog.clear(context)
                        refreshTick += 1
                    }) {
                        Text("Clear")
                    }
                }
            }
        )
    }
}
