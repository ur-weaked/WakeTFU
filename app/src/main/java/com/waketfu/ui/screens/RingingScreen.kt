package com.waketfu.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waketfu.alarm.AlarmService
import com.waketfu.data.AlarmEntity
import com.waketfu.data.EmergencyExitMode
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.domain.MathEquationGenerator
import com.waketfu.qr.QrScannerView
import com.waketfu.ui.components.CornerBracketScannerOverlay
import kotlinx.coroutines.delay
import kotlin.random.Random

private enum class RingPhase {
    RINGING,
    SCANNING,
    MATH
}

private data class MathExitSpot(
    val xFraction: Float,
    val yFraction: Float,
    val useTopBand: Boolean
)

@Composable
fun RingingScreen(
    alarm: AlarmEntity?,
    activeAlarmId: Long = -1L,
    assignedCode: QrCodeEntity?,
    mathSettings: GlobalMathSettings,
    use24HourFormat: Boolean,
    isSnooze: Boolean = false,
    initialPhaseHint: String = AlarmService.PHASE_RINGING,
    servicePauseState: AlarmService.PauseSnapshot = AlarmService.PauseSnapshot(),
    onPauseRinging: (phaseHint: String) -> Unit,
    onResumeRinging: (phaseHint: String?) -> Unit,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
    onOpeningSystemSettings: () -> Unit = {},
    onRequestCameraPermission: (() -> Unit) -> Unit = { launchPrompt -> launchPrompt() },
    onPermissionPromptFinished: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        onPermissionPromptFinished()
    }

    val initialPhase = remember(initialPhaseHint) {
        when (initialPhaseHint) {
            AlarmService.PHASE_SCANNING -> RingPhase.SCANNING
            AlarmService.PHASE_MATH -> RingPhase.MATH
            else -> RingPhase.RINGING
        }
    }
    var phase by remember { mutableStateOf(initialPhase) }
    var pausedSecondsLeft by remember {
        mutableIntStateOf(
            computeRemainingSeconds(servicePauseState, activeAlarmId)
        )
    }
    var isRingingPaused by remember {
        mutableStateOf(
            servicePauseState.hasActiveSession &&
                servicePauseState.alarmId == activeAlarmId &&
                servicePauseState.isPaused &&
                computeRemainingSeconds(servicePauseState, activeAlarmId) > 0
        )
    }
    var awaitingServicePause by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf<String?>(null) }
    var scanMatched by remember { mutableStateOf(false) }
    var isDismissing by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var hasFlashUnit by remember { mutableStateOf(false) }
    var permissionAutoRequested by remember { mutableStateOf(false) }

    // Fresh random safe coordinates chosen once per ringing session (excludes centered controls)
    val iconSpot = remember(alarm?.id) {
        MathExitSpot(
            xFraction = Random.nextFloat(),
            yFraction = Random.nextFloat(),
            useTopBand = Random.nextBoolean()
        )
    }
    var centerBlockHeightPx by remember(alarm?.id) { mutableIntStateOf(0) }

    val exitMode = alarm?.emergencyExitEnum() ?: EmergencyExitMode.NONE
    val equations = remember(alarm?.id, exitMode, mathSettings) {
        MathEquationGenerator.generateSet(exitMode, mathSettings)
    }
    var equationIndex by remember { mutableIntStateOf(0) }
    var answerInput by remember { mutableStateOf("") }
    var mathError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(scanMatched) {
        if (scanMatched && !isDismissing) {
            isDismissing = true
            torchEnabled = false
            delay(320L)
            onDismiss()
        }
    }

    fun startOneMinutePause(targetPhase: RingPhase) {
        if (scanMatched || isDismissing) return
        awaitingServicePause = true
        pausedSecondsLeft = 60
        isRingingPaused = true
        onPauseRinging(targetPhase.name)
    }

    // Request camera permission once when entering SCANNING without permission
    LaunchedEffect(phase) {
        if (phase == RingPhase.RINGING) {
            awaitingServicePause = false
            isRingingPaused = false
            pausedSecondsLeft = 0
            scanMatched = false
            torchEnabled = false
            permissionAutoRequested = false
            return@LaunchedEffect
        }
        if (phase == RingPhase.SCANNING && !hasCameraPermission && !permissionAutoRequested) {
            permissionAutoRequested = true
            onRequestCameraPermission {
                permissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    // Mirror AlarmService's authoritative monotonic pause timer so backgrounding/recreating
    // AlarmActivity always shows the true remaining countdown and clears cleanly on expiry or Focus Lock.
    LaunchedEffect(
        phase,
        servicePauseState.hasActiveSession,
        servicePauseState.alarmId,
        servicePauseState.isPaused,
        servicePauseState.pauseEndsAtElapsedMillis,
        awaitingServicePause
    ) {
        if (phase == RingPhase.RINGING) return@LaunchedEffect
        val matchesSession = servicePauseState.hasActiveSession &&
            (activeAlarmId <= 0L || servicePauseState.alarmId == activeAlarmId)
        if (!matchesSession || !servicePauseState.isPaused) {
            if (awaitingServicePause) {
                delay(1_500L)
                awaitingServicePause = false
                return@LaunchedEffect
            }
            if (!servicePauseState.isPaused && matchesSession) {
                isRingingPaused = false
                pausedSecondsLeft = 0
            }
            return@LaunchedEffect
        }
        awaitingServicePause = false
        isRingingPaused = true
        while (true) {
            if (scanMatched || isDismissing) return@LaunchedEffect
            val remaining = computeRemainingSeconds(servicePauseState, activeAlarmId)
            pausedSecondsLeft = remaining
            if (remaining <= 0) {
                isRingingPaused = false
                return@LaunchedEffect
            }
            delay(250L)
        }
    }

    val progress by animateFloatAsState(
        targetValue = (pausedSecondsLeft / 60f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 900),
        label = "pause_progress"
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "ringing_phase"
        ) { currentPhase ->
            when (currentPhase) {
                RingPhase.RINGING -> {
                    val density = LocalDensity.current
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(24.dp)
                    ) {
                        val iconSize = 60.dp
                        val exclusionMargin = 12.dp
                        val fallbackCenterHeight = if (alarm?.snoozeEnabled == true && !isSnooze) 300.dp else 250.dp
                        val measuredCenterHeight = if (centerBlockHeightPx > 0) {
                            with(density) { centerBlockHeightPx.toDp() }
                        } else {
                            fallbackCenterHeight
                        }
                        val centerHalfHeight = (measuredCenterHeight / 2f) + exclusionMargin
                        val maxX = (maxWidth - iconSize).coerceAtLeast(0.dp)
                        val maxY = (maxHeight - iconSize).coerceAtLeast(0.dp)
                        val topBandMaxY = ((maxHeight / 2f) - centerHalfHeight - iconSize).coerceIn(0.dp, maxY)
                        val bottomBandMinY = ((maxHeight / 2f) + centerHalfHeight).coerceIn(0.dp, maxY)
                        val bottomBandSpan = (maxY - bottomBandMinY).coerceAtLeast(0.dp)

                        val iconOffsetX = maxX * iconSpot.xFraction
                        val iconOffsetY = if (iconSpot.useTopBand) {
                            topBandMaxY * iconSpot.yFraction
                        } else {
                            bottomBandMinY + (bottomBandSpan * iconSpot.yFraction)
                        }

                        // Subtle 60dp emergency exit icon placed anywhere outside the center controls
                        if (exitMode != EmergencyExitMode.NONE) {
                            IconButton(
                                onClick = {
                                    equationIndex = 0
                                    answerInput = ""
                                    mathError = null
                                    phase = RingPhase.MATH
                                    startOneMinutePause(RingPhase.MATH)
                                },
                                modifier = Modifier
                                    .offset(x = iconOffsetX, y = iconOffsetY)
                                    .size(iconSize)
                                    .clip(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = "Emergency math exit",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        // Ultra-minimal centered ringing UI: ONLY Time, Label, Stop, and optional Snooze
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .onSizeChanged { size -> centerBlockHeightPx = size.height }
                                .padding(horizontal = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(28.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val (time, period) = formatClock(
                                    alarm?.hour ?: 4,
                                    alarm?.minute ?: 0,
                                    use24HourFormat
                                )
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = time,
                                        fontSize = 68.sp,
                                        lineHeight = 68.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum")
                                    )
                                    if (period.isNotEmpty()) {
                                        Text(
                                            text = " $period",
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 8.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = alarm?.label?.ifBlank { "WakeTFU!" } ?: "WakeTFU!",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scanMessage = null
                                        scanMatched = false
                                        torchEnabled = false
                                        phase = RingPhase.SCANNING
                                        startOneMinutePause(RingPhase.SCANNING)
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        contentColor = MaterialTheme.colorScheme.onTertiary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(60.dp)
                                ) {
                                    Text("Stop", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }

                                if (alarm?.snoozeEnabled == true && !isSnooze) {
                                    TextButton(onClick = onSnooze) {
                                        Text(
                                            text = "Snooze (${alarm.snoozeMinutes} min)",
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                RingPhase.SCANNING -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    ) {
                        if (hasCameraPermission) {
                            QrScannerView(
                                modifier = Modifier.fillMaxSize(),
                                torchEnabled = torchEnabled,
                                onHasFlashUnit = { hasFlashUnit = it },
                                onQrDetected = { raw ->
                                    if (!scanMatched && !isDismissing) {
                                        if (MathEquationGenerator.matchesAlarmQr(assignedCode?.payload, raw)) {
                                            scanMessage = null
                                            scanMatched = true
                                        } else {
                                            scanMessage = "Wrong QR code. Scan \"${assignedCode?.name}\"."
                                        }
                                    }
                                }
                            )

                            // Lighter translucent red overlay (turns green on match) with 4 solid corner brackets
                            CornerBracketScannerOverlay(
                                matched = scanMatched,
                                cornerRadiusDp = 28.dp,
                                bracketLengthDp = 34.dp,
                                strokeWidthDp = 4.dp
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(28.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp)
                                    .fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Text(
                                        "Camera permission needed",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        "Camera permission is required to scan QR codes. If set to \"Only this time\", unlock and allow it again—or choose \"While using the app\" to skip this prompt.",
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                onRequestCameraPermission {
                                                    permissionLauncher.launch(Manifest.permission.CAMERA)
                                                }
                                            }
                                        ) {
                                            Text("Allow camera")
                                        }
                                        OutlinedButton(onClick = {
                                            onOpeningSystemSettings()
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                    }
                                                )
                                            }
                                        }) {
                                            Text("App info")
                                        }
                                    }
                                }
                            }
                        }

                        // Floating top controls: pause progress bar, Back button, timer pill / invisible re-pause target, flash toggle
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .statusBarsPadding()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                            ) {
                                if (isRingingPaused) {
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = if (scanMatched) Color(0xFF4ADE80) else MaterialTheme.colorScheme.tertiary,
                                        trackColor = Color.White.copy(alpha = 0.25f),
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = {
                                        torchEnabled = false
                                        scanMatched = false
                                        phase = RingPhase.RINGING
                                        onResumeRinging(AlarmService.PHASE_RINGING)
                                    },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.45f))
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Resume ringing",
                                        tint = Color.White
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 140.dp, minHeight = 40.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            enabled = !isRingingPaused && !scanMatched && !isDismissing
                                        ) {
                                            startOneMinutePause(RingPhase.SCANNING)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isRingingPaused) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = Color.Black.copy(alpha = 0.48f)
                                        ) {
                                            Text(
                                                text = "Paused · ${formatTimer(pausedSecondsLeft)}",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                if (hasCameraPermission && hasFlashUnit) {
                                    IconButton(
                                        onClick = { torchEnabled = !torchEnabled },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (torchEnabled) Color.White else Color.Black.copy(alpha = 0.45f)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                            contentDescription = if (torchEnabled) "Turn flash off" else "Turn flash on",
                                            tint = if (torchEnabled) Color.Black else Color.White
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.size(44.dp))
                                }
                            }
                        }

                        // Floating bottom status / prompt pill
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            scanMessage?.let { message ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = message,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (scanMatched) Color(0xCC16A34A) else Color.Black.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = when {
                                        scanMatched -> "QR matched! Stopping alarm..."
                                        assignedCode == null -> "Scan any valid QR code to stop"
                                        else -> "Scan \"${assignedCode.name}\" to stop"
                                    },
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }

                RingPhase.MATH -> {
                    val current = equations.getOrNull(equationIndex.coerceIn(0, (equations.size - 1).coerceAtLeast(0)))
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                        ) {
                            if (isRingingPaused) {
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = MaterialTheme.colorScheme.tertiary,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    strokeCap = StrokeCap.Round,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                phase = RingPhase.RINGING
                                onResumeRinging(AlarmService.PHASE_RINGING)
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Resume ringing")
                            }
                            Box(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 140.dp, minHeight = 40.dp)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        enabled = !isRingingPaused && !isDismissing
                                    ) {
                                        startOneMinutePause(RingPhase.MATH)
                                    },
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                if (isRingingPaused) {
                                    Text(
                                        text = "Paused · resumes in ${formatTimer(pausedSecondsLeft)}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }

                        if (current != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Spacer(Modifier.height(24.dp))
                                Text(
                                    text = "Emergency exit · ${equationIndex + 1} of ${equations.size}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = current.prompt(),
                                    fontSize = 42.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum")
                                )

                                val answerFocusRequester = remember { FocusRequester() }
                                LaunchedEffect(currentPhase, equationIndex) {
                                    if (currentPhase == RingPhase.MATH) {
                                        delay(120)
                                        runCatching { answerFocusRequester.requestFocus() }
                                    }
                                }
                                OutlinedTextField(
                                    value = answerInput,
                                    onValueChange = {
                                        answerInput = it
                                        mathError = null
                                    },
                                    label = { Text("Answer") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(answerFocusRequester)
                                )

                                mathError?.let { errorText ->
                                    Text(
                                        text = errorText,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Button(
                                    modifier = Modifier.fillMaxWidth().height(52.dp),
                                    enabled = !isDismissing,
                                    onClick = {
                                        if (isDismissing) return@Button
                                        val parsed = answerInput.trim().replace('−', '-').toIntOrNull()
                                        if (parsed == current.answer) {
                                            answerInput = ""
                                            if (equationIndex + 1 >= equations.size) {
                                                isDismissing = true
                                                onDismiss()
                                            } else {
                                                equationIndex += 1
                                            }
                                        } else {
                                            answerInput = ""
                                            if (mathSettings.resetOnMistake) {
                                                equationIndex = 0
                                                mathError = "Incorrect — progress reset to equation 1."
                                            } else {
                                                mathError = "Incorrect answer. Try again."
                                            }
                                        }
                                    }
                                ) {
                                    Text("Submit answer")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimer(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

private fun computeRemainingSeconds(
    snapshot: AlarmService.PauseSnapshot,
    activeAlarmId: Long
): Int {
    val matches = snapshot.hasActiveSession &&
        (activeAlarmId <= 0L || snapshot.alarmId == activeAlarmId) &&
        snapshot.isPaused
    if (!matches) return 0
    val remainingMillis = snapshot.pauseEndsAtElapsedMillis - SystemClock.elapsedRealtime()
    if (remainingMillis <= 0L) return 0
    return ((remainingMillis + 999L) / 1000L).toInt().coerceIn(0, 60)
}
