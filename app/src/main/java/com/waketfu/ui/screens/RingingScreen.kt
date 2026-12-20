package com.waketfu.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waketfu.data.AlarmEntity
import com.waketfu.data.EmergencyExitMode
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.domain.MathEquationGenerator
import com.waketfu.qr.QrScannerView
import kotlinx.coroutines.delay
import kotlin.random.Random

private enum class RingPhase {
    RINGING,
    SCANNING,
    MATH
}

private val SAFE_ICON_ALIGNMENTS = listOf(
    Alignment.TopStart,
    Alignment.TopCenter,
    Alignment.TopEnd,
    Alignment.BottomStart,
    Alignment.BottomCenter,
    Alignment.BottomEnd
)

@Composable
fun RingingScreen(
    alarm: AlarmEntity?,
    assignedCode: QrCodeEntity?,
    mathSettings: GlobalMathSettings,
    use24HourFormat: Boolean,
    onPauseRinging: () -> Unit,
    onResumeRinging: () -> Unit,
    onDismiss: () -> Unit,
    onSnooze: () -> Unit,
    onOpeningSystemSettings: () -> Unit = {}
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
    ) { granted -> hasCameraPermission = granted }

    var phase by remember { mutableStateOf(RingPhase.RINGING) }
    var pausedSecondsLeft by remember { mutableIntStateOf(60) }
    var scanMessage by remember { mutableStateOf<String?>(null) }

    // Fresh random safe perimeter alignment chosen once per ringing session
    val iconAlignment = remember(alarm?.id) {
        SAFE_ICON_ALIGNMENTS[Random.nextInt(SAFE_ICON_ALIGNMENTS.size)]
    }

    val exitMode = alarm?.emergencyExitEnum() ?: EmergencyExitMode.NONE
    val equations = remember(alarm?.id, exitMode, mathSettings) {
        MathEquationGenerator.generateSet(exitMode, mathSettings)
    }
    var equationIndex by remember { mutableIntStateOf(0) }
    var answerInput by remember { mutableStateOf("") }
    var mathError by remember { mutableStateOf<String?>(null) }

    // 1-minute pause countdown when user taps Stop or Emergency Exit
    LaunchedEffect(phase) {
        if (phase == RingPhase.RINGING) return@LaunchedEffect
        pausedSecondsLeft = 60
        if (phase == RingPhase.SCANNING && !hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
        while (pausedSecondsLeft > 0) {
            delay(1_000L)
            pausedSecondsLeft -= 1
        }
        // Grace period expired — resume ringing at max volume
        phase = RingPhase.RINGING
        onResumeRinging()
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(24.dp)
                    ) {
                        // Subtle 40dp emergency exit icon shown instantly at a random safe position
                        if (exitMode != EmergencyExitMode.NONE) {
                            IconButton(
                                onClick = {
                                    equationIndex = 0
                                    answerInput = ""
                                    mathError = null
                                    onPauseRinging()
                                    phase = RingPhase.MATH
                                },
                                modifier = Modifier
                                    .align(iconAlignment)
                                    .size(40.dp)
                                    .clip(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = "Emergency math exit",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Ultra-minimal centered ringing UI: ONLY Time, Label, Stop, and optional Snooze
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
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
                                        onPauseRinging()
                                        phase = RingPhase.SCANNING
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

                                if (alarm?.snoozeEnabled == true) {
                                    TextButton(onClick = onSnooze) {
                                        Text("Snooze (${alarm.snoozeMinutes} min)")
                                    }
                                }
                            }
                        }
                    }
                }

                RingPhase.SCANNING -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        LinearProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().height(5.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                phase = RingPhase.RINGING
                                onResumeRinging()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Resume ringing")
                            }
                            Text(
                                text = "Paused · resumes in ${formatTimer(pausedSecondsLeft)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (assignedCode == null) {
                                    "Scan any valid QR code to stop"
                                } else {
                                    "Scan \"${assignedCode.name}\" to stop"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(16.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(320.dp)
                                    .clip(RoundedCornerShape(28.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasCameraPermission) {
                                    QrScannerView(
                                        modifier = Modifier.fillMaxSize(),
                                        onQrDetected = { raw ->
                                            if (MathEquationGenerator.matchesAlarmQr(assignedCode?.payload, raw)) {
                                                onDismiss()
                                            } else {
                                                scanMessage = "Wrong QR code. Scan \"${assignedCode?.name}\"."
                                            }
                                        }
                                    )
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(16.dp)
                                    ) {
                                        Text(
                                            "Camera permission is required to scan QR codes (if set to \"Only this time\", allow it again to scan).",
                                            textAlign = TextAlign.Center,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                                Text("Allow camera")
                                            }
                                            OutlinedButton(onClick = {
                                                onOpeningSystemSettings()
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                    }
                                                )
                                            }) {
                                                Text("App info")
                                            }
                                        }
                                    }
                                }
                            }
                            scanMessage?.let { message ->
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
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
                        LinearProgressIndicator(
                            progress = { progress },
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().height(5.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                phase = RingPhase.RINGING
                                onResumeRinging()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Resume ringing")
                            }
                            Text(
                                text = "Paused · resumes in ${formatTimer(pausedSecondsLeft)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.tertiary
                            )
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

                                val allowNeg = MathEquationGenerator.canProduceNegative(exitMode, mathSettings)
                                OutlinedTextField(
                                    value = answerInput,
                                    onValueChange = {
                                        answerInput = it
                                        mathError = null
                                    },
                                    label = { Text(if (allowNeg) "Answer (negative allowed)" else "Answer") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = if (allowNeg) KeyboardType.Text else KeyboardType.Number
                                    ),
                                    modifier = Modifier.fillMaxWidth()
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
                                    onClick = {
                                        val parsed = answerInput.trim().replace('−', '-').toIntOrNull()
                                        if (parsed == current.answer) {
                                            answerInput = ""
                                            if (equationIndex + 1 >= equations.size) {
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
