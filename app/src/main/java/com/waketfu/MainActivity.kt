package com.waketfu

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.waketfu.alarm.AlarmActivity
import com.waketfu.alarm.AlarmNotifications
import com.waketfu.alarm.AlarmScheduler
import com.waketfu.alarm.AlarmService
import com.waketfu.data.AlarmEntity
import com.waketfu.data.ThemeMode
import com.waketfu.ui.AppScreen
import com.waketfu.ui.MainViewModel
import com.waketfu.ui.components.AboutDialog
import com.waketfu.ui.components.EasterEggOverlay
import com.waketfu.ui.components.GreetingOverlay
import com.waketfu.ui.screens.AlarmEditorDialog
import com.waketfu.ui.screens.AlarmsScreen
import com.waketfu.ui.screens.QrCodesScreen
import com.waketfu.ui.screens.SettingsScreen
import com.waketfu.ui.theme.WakeTFUTheme

class MainActivity : ComponentActivity() {
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private var openNewAlarmRequest by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        consumeNewAlarmIntent(intent)

        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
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

            WakeTFUTheme(darkTheme = darkTheme) {
                WakeTFURoot(
                    vm = vm,
                    darkTheme = darkTheme,
                    openNewAlarmRequest = openNewAlarmRequest,
                    onConsumeNewAlarmRequest = { openNewAlarmRequest = false },
                    onRequestNotificationPermission = ::requestNotificationPermissionIfNeeded,
                    onOpenActiveAlarm = ::openActiveAlarm,
                    onCancelSnoozeAndOpen = ::cancelSnoozeAndOpenAlarm
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeNewAlarmIntent(intent)
    }

    private fun consumeNewAlarmIntent(incoming: Intent?) {
        if (incoming == null) return
        val fromExtra = incoming.getBooleanExtra(EXTRA_OPEN_NEW_ALARM, false)
        val fromShortcut = incoming.action == ACTION_NEW_ALARM
        if (fromExtra || fromShortcut) {
            openNewAlarmRequest = true
            incoming.removeExtra(EXTRA_OPEN_NEW_ALARM)
            if (fromShortcut) incoming.action = Intent.ACTION_MAIN
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openActiveAlarm(alarmId: Long, isSnooze: Boolean, isTest: Boolean) {
        val intent = Intent(this, AlarmActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
            )
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarmId)
            putExtra(AlarmScheduler.EXTRA_IS_TEST, isTest)
            putExtra(AlarmScheduler.EXTRA_IS_SNOOZE, isSnooze)
        }
        runCatching { startActivity(intent) }
    }

    private fun cancelSnoozeAndOpenAlarm(alarm: AlarmEntity) {
        val intent = AlarmNotifications.buildCancelSnoozeIntent(
            context = this,
            alarmId = alarm.id,
            label = alarm.label.ifBlank { "Alarm" },
            vibrate = alarm.vibrate
        )
        runCatching { startActivity(intent) }
    }

    companion object {
        const val EXTRA_OPEN_NEW_ALARM = "extra_open_new_alarm"
        const val ACTION_NEW_ALARM = "com.waketfu.ACTION_NEW_ALARM"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WakeTFURoot(
    vm: MainViewModel,
    darkTheme: Boolean,
    openNewAlarmRequest: Boolean,
    onConsumeNewAlarmRequest: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenActiveAlarm: (alarmId: Long, isSnooze: Boolean, isTest: Boolean) -> Unit,
    onCancelSnoozeAndOpen: (AlarmEntity) -> Unit
) {
    val loadedAlarms by vm.loadedAlarms.collectAsStateWithLifecycle()
    val alarms = loadedAlarms ?: emptyList()
    val alarmsLoaded = loadedAlarms != null
    val qrCodes by vm.qrCodes.collectAsStateWithLifecycle()
    val loadedSettings by vm.loadedSettings.collectAsStateWithLifecycle()
    val activeSnoozes by vm.activeSnoozes.collectAsStateWithLifecycle()
    val servicePauseState by AlarmService.pauseState.collectAsStateWithLifecycle()
    val activeRingingAlarmId = if (servicePauseState.hasActiveSession) servicePauseState.alarmId else -1L
    val settings = loadedSettings ?: com.waketfu.data.AppSettings()

    var currentScreen by remember { mutableStateOf(AppScreen.ALARMS) }
    var menuOpen by remember { mutableStateOf(false) }
    var editingAlarm by remember { mutableStateOf<Pair<AlarmEntity, Boolean>?>(null) }
    var showAddQrDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showEasterEgg by remember { mutableStateOf(false) }
    var hasShownHoldHint by remember { mutableStateOf(false) }

    LaunchedEffect(openNewAlarmRequest) {
        if (openNewAlarmRequest) {
            currentScreen = AppScreen.ALARMS
            menuOpen = false
            editingAlarm = vm.newAlarmTemplate() to true
            onConsumeNewAlarmRequest()
        }
    }

    fun handleBackOrClose() {
        when {
            showEasterEgg -> Unit
            menuOpen && currentScreen != AppScreen.ALARMS -> {
                currentScreen = AppScreen.ALARMS
                menuOpen = false
            }
            menuOpen -> menuOpen = false
            currentScreen != AppScreen.ALARMS -> menuOpen = true
        }
    }

    // Intercept Back only when editor/About are closed, we are on a sub-page, Easter egg is open, or menu is open
    BackHandler(enabled = editingAlarm == null && !showAboutDialog && (showEasterEgg || menuOpen || currentScreen != AppScreen.ALARMS)) {
        handleBackOrClose()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    title = {
                        if (currentScreen == AppScreen.ALARMS) {
                            Text(
                                text = "WakeTFU!",
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.clickable { menuOpen = false }
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { if (menuOpen) handleBackOrClose() else menuOpen = true }) {
                            AnimatedContent(
                                targetState = menuOpen,
                                transitionSpec = {
                                    (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                        scaleIn(tween(200, easing = FastOutSlowInEasing), initialScale = 0.85f)) togetherWith
                                        (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                                            scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = 0.85f))
                                },
                                label = "menu_icon_morph"
                            ) { showClose ->
                                Icon(
                                    imageVector = if (showClose) Icons.Default.Close else Icons.Default.Menu,
                                    contentDescription = if (menuOpen) "Close menu" else "Open menu"
                                )
                            }
                        }
                    }
                )
            },
            floatingActionButton = {
                val showFab = !menuOpen && (
                    (currentScreen == AppScreen.ALARMS && editingAlarm == null) ||
                        (currentScreen == AppScreen.QR_CODES && !showAddQrDialog)
                    )
                AnimatedVisibility(
                    visible = showFab,
                    enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        scaleIn(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)),
                    exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                        scaleOut(tween(160, easing = FastOutSlowInEasing), targetScale = 0.85f)
                ) {
                    FloatingActionButton(
                        onClick = {
                            if (currentScreen == AppScreen.ALARMS) {
                                editingAlarm = vm.newAlarmTemplate() to true
                            } else {
                                showAddQrDialog = true
                            }
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = if (currentScreen == AppScreen.ALARMS) "Add alarm" else "Add QR code"
                        )
                    }
                }
            }
        ) { innerPadding ->
            AnimatedContent(
                targetState = currentScreen,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enterOffset: (Int) -> Int = { if (forward) it / 20 else -it / 20 }
                    val exitOffset: (Int) -> Int = { if (forward) -it / 28 else it / 28 }
                    (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(240, easing = FastOutSlowInEasing), enterOffset)) togetherWith
                        (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                            slideOutVertically(tween(160, easing = FastOutSlowInEasing), exitOffset))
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
                        activeSnoozes = activeSnoozes,
                        activeSession = servicePauseState,
                        alarmsLoaded = alarmsLoaded,
                        showHoldHintOnce = alarmsLoaded && !hasShownHoldHint && alarms.isNotEmpty(),
                        onHoldHintShown = { hasShownHoldHint = true },
                        onNewAlarm = { editingAlarm = vm.newAlarmTemplate() to true },
                        onEditAlarm = { editingAlarm = it to false },
                        onToggleAlarm = vm::toggleAlarm,
                        onSkipNext = vm::skipNext,
                        onDuplicateAlarm = vm::duplicateAlarm,
                        onDeleteAlarm = vm::deleteAlarm,
                        onOpenActiveAlarm = onOpenActiveAlarm,
                        onCancelSnoozeAndOpen = onCancelSnoozeAndOpen
                    )

                    AppScreen.QR_CODES -> QrCodesScreen(
                        qrCodes = qrCodes,
                        alarms = alarms,
                        mathSettings = settings.mathSettings,
                        activeSnoozes = activeSnoozes,
                        activeRingingAlarmId = activeRingingAlarmId,
                        showAddDialog = showAddQrDialog,
                        onShowAddDialogChange = { showAddQrDialog = it },
                        onAddQrCode = vm::addQrCode,
                        onDeleteQrCode = vm::deleteQrCode
                    )

                    AppScreen.SETTINGS -> SettingsScreen(
                        settings = settings,
                        alarms = alarms,
                        onThemeModeChange = vm::setThemeMode,
                        onUse24HourChange = vm::setUse24HourFormat,
                        onFocusLockChange = vm::setFocusLockEnabled,
                        onMathSettingsChange = vm::updateMathSettings,
                        onTestRing = vm::testRing
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(260, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(200, easing = FastOutSlowInEasing))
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
            enter = slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it },
            exit = slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it },
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(280.dp),
                shape = RoundedCornerShape(topStart = 28.dp, bottomStart = 28.dp),
                color = if (darkTheme) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 0.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { handleBackOrClose() }) {
                            Icon(Icons.Default.Close, contentDescription = "Close menu")
                        }
                    }

                    val items = listOf(
                        Triple(AppScreen.ALARMS, "Alarms", Icons.Default.Alarm),
                        Triple(AppScreen.QR_CODES, "QR Codes", Icons.Default.QrCode2),
                        Triple(AppScreen.SETTINGS, "Settings", Icons.Default.Settings)
                    )
                    val drawerColors = NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    items.forEach { (screen, label, icon) ->
                        NavigationDrawerItem(
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label) },
                            selected = currentScreen == screen,
                            colors = drawerColors,
                            onClick = {
                                currentScreen = screen
                                menuOpen = false
                            }
                        )
                    }
                    NavigationDrawerItem(
                        icon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                        label = { Text("About") },
                        selected = false,
                        colors = drawerColors,
                        onClick = {
                            menuOpen = false
                            showAboutDialog = true
                        }
                    )

                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "• weaked •",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .clickable(
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() }
                                ) {
                                    menuOpen = false
                                    showEasterEgg = true
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        var lastEditingAlarm by remember { mutableStateOf<Pair<AlarmEntity, Boolean>?>(null) }
        if (editingAlarm != null) {
            lastEditingAlarm = editingAlarm
        }
        AnimatedVisibility(
            visible = editingAlarm != null,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(170, easing = FastOutSlowInEasing))
        ) {
            val current = editingAlarm ?: lastEditingAlarm ?: return@AnimatedVisibility
            key(current.first.id, current.second) {
                AlarmEditorDialog(
                    initialAlarm = current.first,
                    isNew = current.second,
                    qrCodes = qrCodes,
                    use24HourFormat = settings.use24HourFormat,
                    mathSettings = settings.mathSettings,
                    cardModifier = Modifier.animateEnterExit(
                        enter = scaleIn(
                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                            initialScale = 0.95f
                        ) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 20 },
                        exit = scaleOut(
                            animationSpec = tween(170, easing = FastOutSlowInEasing),
                            targetScale = 0.96f
                        ) + slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { it / 28 }
                    ),
                    onSave = { saved ->
                        vm.saveAlarm(saved)
                        editingAlarm = null
                    },
                    onDismiss = { editingAlarm = null }
                )
            }
        }

        AnimatedVisibility(
            visible = showAboutDialog,
            enter = fadeIn(tween(200, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(150, easing = FastOutSlowInEasing))
        ) {
            AboutDialog(
                onDismiss = { showAboutDialog = false },
                cardModifier = Modifier.animateEnterExit(
                    enter = scaleIn(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        initialScale = 0.92f
                    ),
                    exit = scaleOut(
                        animationSpec = tween(150, easing = FastOutSlowInEasing),
                        targetScale = 0.96f
                    )
                )
            )
        }

        if (showEasterEgg) {
            EasterEggOverlay(onDismiss = { showEasterEgg = false })
        }

        val pendingGreeting = loadedSettings != null && loadedSettings?.greetingSeen == false
        AnimatedVisibility(
            visible = pendingGreeting,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(240))
        ) {
            GreetingOverlay(
                onGetStarted = {
                    vm.markGreetingSeen()
                    onRequestNotificationPermission()
                }
            )
        }
    }
}
