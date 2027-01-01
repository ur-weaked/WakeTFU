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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.hypot
import kotlin.random.Random

private enum class RingPhase {
    RINGING,
    SCANNING,
    MATH
}

private data class MathExitSpot(
    val xFraction: Float,
    val yFraction: Float
)

private val RingFallbackScrimColor = Color(0x8804070D) // ~53% single dim on non-blur devices
private val RingClockColor = Color(0xFFDCE7FF)
private val RingLabelColor = Color(0xFFC7D8FA).copy(alpha = 0.88f)
private val RingFallbackBrandColor = Color(0xFF94B5FF).copy(alpha = 0.55f)
private val RingDateColor = Color(0xFFA0B4D6)
private val RingRippleCoreColor = Color(0xFF1A47B8)
private val RingRippleWaveColor = Color(0xFF2D62E8)
private val RingSnoozeBorderColor = Color(0xFF3A6BE8)
private val RingSnoozeFillColor = Color(0xFF1E4FD1).copy(alpha = 0.58f)
private val RingCalcTintColor = Color(0xFFA0B4D6).copy(alpha = 0.24f)
private const val SNOOZE_HOLD_DURATION_MS = 2000L

@Composable
fun RingingScreen(
    alarm: AlarmEntity?,
    activeAlarmId: Long = -1L,
    assignedCode: QrCodeEntity?,
    mathSettings: GlobalMathSettings,
    use24HourFormat: Boolean,
    isSnooze: Boolean = false,
    blurActive: Boolean = false,
    initialPhaseHint: String = AlarmService.PHASE_RINGING,
    servicePauseState: AlarmService.PauseSnapshot = AlarmService.PauseSnapshot(),
    onRingingBackdropChange: (wantBlur: Boolean) -> Unit = {},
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

    // Stable random seed per ringing session; actual coordinates exclude only Stop and Snooze.
    val iconSeed = remember(alarm?.id) { Random.nextInt() }
    // Scoped to the ringing session so navigating to SCANNING/MATH and back doesn't reset it;
    // a new day/time firing launches a fresh AlarmActivity so the hint can appear again.
    var showHoldHint by remember(alarm?.id) { mutableStateOf(false) }
    var holdHintShown by remember(alarm?.id) { mutableStateOf(false) }
    var holdHintDismissed by remember(alarm?.id) { mutableStateOf(false) }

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

    // Only enable cross-window wallpaper blur while on the RINGING screen;
    // keep SCANNING and MATH completely crisp and unblurred.
    LaunchedEffect(phase) {
        onRingingBackdropChange(phase == RingPhase.RINGING)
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
        color = Color.Transparent
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = {
                (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                    scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.96f)) togetherWith
                    fadeOut(tween(180, easing = FastOutSlowInEasing))
            },
            label = "ringing_phase"
        ) { currentPhase ->
            when (currentPhase) {
                RingPhase.RINGING -> {
                    val density = LocalDensity.current
                    val haptics = LocalHapticFeedback.current
                    val scope = rememberCoroutineScope()
                    val showSnooze = alarm?.snoozeEnabled == true && !isSnooze
                    val formattedDate = remember {
                        LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault()))
                    }
                    val (clockTime, clockPeriod) = formatClock(
                        alarm?.hour ?: 4,
                        alarm?.minute ?: 0,
                        use24HourFormat
                    )
                    val rawLabel = alarm?.label?.trim().orEmpty()
                    val displayLabel = rawLabel.ifBlank { "WakeTFU!" }
                    val labelColor = if (rawLabel.isBlank()) RingFallbackBrandColor else RingLabelColor

                    val infiniteTransition = rememberInfiniteTransition(label = "stop_ripple")
                    val rippleProgress by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 2600, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "ripple_phase"
                    )

                    val holdProgress = remember { Animatable(0f) }
                    var snoozeFired by remember { mutableStateOf(false) }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (blurActive) Color.Transparent else RingFallbackScrimColor)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        val rootW = maxWidth
                        val rootH = maxHeight
                        val clockTopPadding = (rootH * 0.11f).coerceIn(28.dp, 88.dp)
                        val snoozeBottomPadding = (rootH * 0.12f).coerceIn(32.dp, 96.dp)
                        val stopCoreSize = 134.dp
                        val rippleMaxDiameter = 288.dp
                        val calcTargetSize = 60.dp
                        val calcIconSize = 22.dp

                        val iconSpot = remember(iconSeed, rootW, rootH, showSnooze) {
                            val rng = Random(iconSeed)
                            val wPx = with(density) { rootW.toPx() }
                            val hPx = with(density) { rootH.toPx() }
                            val iconPx = with(density) { calcTargetSize.toPx() }
                            val marginPx = with(density) { 12.dp.toPx() }
                            val maxX = (wPx - iconPx - marginPx * 2f).coerceAtLeast(1f)
                            val maxY = (hPx - iconPx - marginPx * 2f).coerceAtLeast(1f)
                            val centerX = wPx / 2f
                            val centerY = hPx / 2f
                            // Exclude the Stop circle core (+ small buffer) and Snooze pill area only;
                            // non-interactive clock/date/label remain fair hiding spots.
                            val stopExcludeRadius = with(density) { 98.dp.toPx() } + iconPx / 2f
                            val snoozeCenterY = hPx - with(density) { (snoozeBottomPadding + 28.dp).toPx() }
                            val snoozeHalfW = with(density) { 142.dp.toPx() } + iconPx / 2f
                            val snoozeHalfH = with(density) { 38.dp.toPx() } + iconPx / 2f

                            var chosenX = marginPx + maxX * 0.88f
                            var chosenY = marginPx + maxY * 0.16f
                            for (attempt in 0 until 48) {
                                val candX = marginPx + rng.nextFloat() * maxX
                                val candY = marginPx + rng.nextFloat() * maxY
                                val cx = candX + iconPx / 2f
                                val cy = candY + iconPx / 2f
                                val hitsStop = hypot(cx - centerX, cy - centerY) < stopExcludeRadius
                                val hitsSnooze = showSnooze &&
                                    kotlin.math.abs(cx - centerX) < snoozeHalfW &&
                                    kotlin.math.abs(cy - snoozeCenterY) < snoozeHalfH
                                if (!hitsStop && !hitsSnooze) {
                                    chosenX = candX
                                    chosenY = candY
                                    break
                                }
                            }
                            MathExitSpot(
                                xFraction = (chosenX / wPx.coerceAtLeast(1f)).coerceIn(0f, 1f),
                                yFraction = (chosenY / hPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            )
                        }

                        // Subtle emergency math exit icon (allowed anywhere outside Stop & Snooze)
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
                                    .offset(x = rootW * iconSpot.xFraction, y = rootH * iconSpot.yFraction)
                                    .size(calcTargetSize)
                                    .clip(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = "Emergency math exit",
                                    tint = RingCalcTintColor,
                                    modifier = Modifier.size(calcIconSize)
                                )
                            }
                        }

                        // Upper-quarter widget-matched label / clock / date block
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = clockTopPadding, start = 24.dp, end = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = displayLabel,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Normal,
                                color = labelColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = clockTime,
                                    style = TextStyle(
                                        fontFamily = FontFamily.SansSerif,
                                        fontWeight = FontWeight.Light,
                                        fontSize = 66.sp,
                                        lineHeight = 68.sp,
                                        letterSpacing = (-2).sp,
                                        fontFeatureSettings = "tnum",
                                        color = RingClockColor
                                    )
                                )
                                if (clockPeriod.isNotEmpty()) {
                                    Text(
                                        text = " $clockPeriod",
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Light,
                                        color = RingDateColor,
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                            }
                            Text(
                                text = formattedDate,
                                fontFamily = FontFamily.SansSerif,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Normal,
                                color = RingDateColor,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }

                        // Dead-center transparent Stop circle with 3 crisp flat-filled concentric fading ripples
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(rippleMaxDiameter)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val coreRadius = with(density) { (stopCoreSize / 2f).toPx() }
                                val maxRadius = size.minDimension / 2f
                                val span = (maxRadius - coreRadius).coerceAtLeast(1f)

                                // Two staggered expanding flat-filled ripple discs fading as they grow
                                val p1 = rippleProgress
                                val p2 = (rippleProgress + 0.5f) % 1f
                                val waves = if (p1 > p2) listOf(p1, p2) else listOf(p2, p1)
                                waves.forEach { t ->
                                    val r = coreRadius + span * t
                                    val alpha = (1f - t) * (1f - t) * 0.24f
                                    if (alpha > 0.005f) {
                                        drawCircle(
                                            color = RingRippleWaveColor.copy(alpha = alpha),
                                            radius = r
                                        )
                                    }
                                }
                                // Darker translucent core disc behind transparent Stop label
                                drawCircle(
                                    color = RingRippleCoreColor.copy(alpha = 0.36f),
                                    radius = coreRadius
                                )
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(stopCoreSize)
                                    .clip(CircleShape)
                                    .clickable {
                                        scanMessage = null
                                        scanMatched = false
                                        torchEnabled = false
                                        phase = RingPhase.SCANNING
                                        startOneMinutePause(RingPhase.SCANNING)
                                    }
                            ) {
                                Text(
                                    text = "Stop",
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = RingClockColor
                                )
                            }
                        }

                        // Outlined cobalt Snooze pill (2s press-and-hold fill progress; max 1 snooze)
                        if (showSnooze) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = snoozeBottomPadding, start = 24.dp, end = 24.dp)
                            ) {
                                // Fixed-height slot above the pill so showing/hiding the hint never moves the pill.
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.height(20.dp)
                                ) {
                                    AnimatedVisibility(
                                        visible = showHoldHint,
                                        enter = fadeIn(tween(160, easing = FastOutSlowInEasing)),
                                        exit = fadeOut(tween(240, easing = FastOutSlowInEasing))
                                    ) {
                                        Text(
                                            text = "Hold to snooze",
                                            fontFamily = FontFamily.SansSerif,
                                            fontSize = 13.sp,
                                            color = RingDateColor.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .widthIn(min = 216.dp)
                                        .height(52.dp)
                                        .clip(CircleShape)
                                        .drawBehind {
                                            // Draw fill behind text without participating in layout so pill width never expands.
                                            val p = holdProgress.value.coerceIn(0f, 1f)
                                            if (p > 0f) {
                                                drawRect(
                                                    color = RingSnoozeFillColor,
                                                    size = Size(width = size.width * p, height = size.height)
                                                )
                                            }
                                        }
                                        .border(1.5.dp, RingSnoozeBorderColor, CircleShape)
                                        .pointerInput(alarm?.id) {
                                            detectTapGestures(
                                                onPress = {
                                                    if (snoozeFired) return@detectTapGestures
                                                    val pressStartedAt = SystemClock.elapsedRealtime()
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    val fillJob = scope.launch {
                                                        holdProgress.animateTo(
                                                            targetValue = 1f,
                                                            animationSpec = tween(
                                                                durationMillis = SNOOZE_HOLD_DURATION_MS.toInt(),
                                                                easing = LinearEasing
                                                            )
                                                        )
                                                        if (!snoozeFired) {
                                                            snoozeFired = true
                                                            showHoldHint = false
                                                            holdHintDismissed = true
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            onSnooze()
                                                        }
                                                    }
                                                    val released = tryAwaitRelease()
                                                    if (!snoozeFired) {
                                                        fillJob.cancel()
                                                        val heldMs = SystemClock.elapsedRealtime() - pressStartedAt
                                                        if (released) {
                                                            if (heldMs >= 800L) {
                                                                showHoldHint = false
                                                                holdHintDismissed = true
                                                            } else if (!holdHintShown && !holdHintDismissed) {
                                                                holdHintShown = true
                                                                showHoldHint = true
                                                            }
                                                        }
                                                        scope.launch {
                                                            holdProgress.animateTo(0f, tween(durationMillis = 220))
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                ) {
                                    Text(
                                        text = "Snooze for ${alarm?.snoozeMinutes ?: 5} min",
                                        fontFamily = FontFamily.SansSerif,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = RingClockColor,
                                        modifier = Modifier.padding(horizontal = 28.dp)
                                    )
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
                                useTextureView = true,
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
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                        contentColor = MaterialTheme.colorScheme.onBackground
                    ) {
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
                                    color = MaterialTheme.colorScheme.onBackground,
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
