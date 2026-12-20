package com.waketfu

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waketfu.data.AlarmEntity
import com.waketfu.data.ThemeMode
import com.waketfu.ui.AppScreen
import com.waketfu.ui.MainViewModel
import com.waketfu.ui.screens.AlarmEditorDialog
import com.waketfu.ui.screens.AlarmsScreen
import com.waketfu.ui.screens.QrCodesScreen
import com.waketfu.ui.screens.SettingsScreen
import com.waketfu.ui.theme.WakeTFUTheme

class MainActivity : ComponentActivity() {
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            WakeTFUTheme(darkTheme = darkTheme) {
                WakeTFURoot(vm = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WakeTFURoot(vm: MainViewModel) {
    val alarms by vm.alarms.collectAsStateWithLifecycle()
    val qrCodes by vm.qrCodes.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    var currentScreen by remember { mutableStateOf(AppScreen.ALARMS) }
    var menuOpen by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<Pair<AlarmEntity, Boolean>?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "WakeTFU!",
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clickable { currentScreen = AppScreen.ALARMS }
                            )
                            if (currentScreen != AppScreen.ALARMS) {
                                Text(
                                    text = " / ${currentScreen.title}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Normal
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Default.Menu, contentDescription = "Open menu")
                        }
                    }
                )
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    (fadeIn(tween(190)) + slideInVertically(tween(190)) { it / 28 }) togetherWith
                        fadeOut(tween(120))
                },
                label = "screen_transition",
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) { screen ->
                when (screen) {
                    AppScreen.ALARMS -> AlarmsScreen(
                        alarms = alarms,
                        qrCodes = qrCodes,
                        mathSettings = settings.mathSettings,
                        use24HourFormat = settings.use24HourFormat,
                        onNewAlarm = { editingAlarm = vm.newAlarmTemplate() to true },
                        onEditAlarm = { editingAlarm = it to false },
                        onToggleAlarm = vm::toggleAlarm,
                        onSkipNext = vm::skipNext,
                        onDuplicateAlarm = vm::duplicateAlarm,
                        onDeleteAlarm = vm::deleteAlarm,
                        onTestRing = vm::testRing
                    )

                    AppScreen.QR_CODES -> QrCodesScreen(
                        qrCodes = qrCodes,
                        onAddQrCode = vm::addQrCode,
                        onDeleteQrCode = vm::deleteQrCode
                    )

                    AppScreen.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onThemeModeChange = vm::setThemeMode,
                        onUse24HourChange = vm::setUse24HourFormat,
                        onMathSettingsChange = vm::updateMathSettings
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { menuOpen = false }
            )
        }

        AnimatedVisibility(
            visible = menuOpen,
            enter = slideInHorizontally(tween(220)) { it },
            exit = slideOutHorizontally(tween(180)) { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(280.dp),
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Menu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { menuOpen = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close menu")
                        }
                    }

                    val items = listOf(
                        Triple(AppScreen.ALARMS, "Alarms", Icons.Default.Alarm),
                        Triple(AppScreen.QR_CODES, "QR Codes", Icons.Default.QrCode2),
                        Triple(AppScreen.SETTINGS, "Settings", Icons.Default.Settings)
                    )
                    items.forEach { (screen, label, icon) ->
                        NavigationDrawerItem(
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label) },
                            selected = currentScreen == screen,
                            onClick = {
                                currentScreen = screen
                                menuOpen = false
                            }
                        )
                    }

                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "WakeTFU! v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }

        editingAlarm?.let { (alarm, isNew) ->
            AlarmEditorDialog(
                initialAlarm = alarm,
                isNew = isNew,
                qrCodes = qrCodes,
                use24HourFormat = settings.use24HourFormat,
                mathSettings = settings.mathSettings,
                onSave = { updated ->
                    vm.saveAlarm(updated)
                    editingAlarm = null
                },
                onDismiss = { editingAlarm = null }
            )
        }
    }
}
