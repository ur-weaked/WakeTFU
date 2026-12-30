package com.waketfu.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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

private enum class LockVerifyMode(val label: String) {
    QR("Scan QR"),
    MATH("Emergency exit")
}

/**
 * Anti-bypass gate required before disabling, skipping, deleting, or editing an alarm
 * that is scheduled to ring within the next 60 minutes.
 */
@Composable
fun LockGateDialog(
    alarm: AlarmEntity,
    actionLabel: String,
    assignedCode: QrCodeEntity?,
    mathSettings: GlobalMathSettings,
    title: String = "Alarm rings soon",
    subtitle: String = "Verify to $actionLabel this alarm (due within 1 hour).",
    onVerified: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val exitMode = alarm.emergencyExitEnum()
    val hasMath = exitMode != EmergencyExitMode.NONE

    var mode by remember { mutableStateOf(LockVerifyMode.QR) }
    var matched by remember { mutableStateOf(false) }
    var verified by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }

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

    val equations = remember(alarm.id, exitMode, mathSettings) {
        MathEquationGenerator.generateSet(exitMode, mathSettings)
    }
    var eqIndex by remember { mutableIntStateOf(0) }
    var answerInput by remember { mutableStateOf("") }
    var mathError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(matched) {
        if (matched && !verified) {
            delay(280L)
            if (!verified) {
                verified = true
                onVerified()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (hasMath) {
                    SlidingSegmentedControl(
                        items = LockVerifyMode.entries,
                        selectedItem = mode,
                        label = { it.label },
                        onSelect = {
                            mode = it
                            scanError = null
                            mathError = null
                        }
                    )
                }

                if (mode == LockVerifyMode.QR) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        if (hasCameraPermission) {
                            QrScannerView(
                                modifier = Modifier.fillMaxSize(),
                                onQrDetected = { raw ->
                                    if (!matched) {
                                        if (MathEquationGenerator.matchesAlarmQr(assignedCode?.payload, raw)) {
                                            scanError = null
                                            matched = true
                                        } else {
                                            scanError = "Wrong QR. Scan \"${assignedCode?.name}\"."
                                        }
                                    }
                                }
                            )
                            CornerBracketScannerOverlay(
                                matched = matched,
                                cornerRadiusDp = 18.dp,
                                bracketLengthDp = 26.dp,
                                strokeWidthDp = 3.5.dp
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (matched) Color(0xCC16A34A) else Color.Black.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                            ) {
                                Text(
                                    text = when {
                                        matched -> "Verified!"
                                        assignedCode == null -> "Scan any QR code"
                                        else -> "Scan \"${assignedCode.name}\""
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Text(
                                    "Allow camera to scan your QR code.",
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                        Text("Allow")
                                    }
                                    OutlinedButton(onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.fromParts("package", context.packageName, null)
                                                }
                                            )
                                        }
                                    }) {
                                        Text("App info", color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                    scanError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    val current = equations.getOrNull(eqIndex.coerceIn(0, (equations.size - 1).coerceAtLeast(0)))
                    if (current != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Equation ${eqIndex + 1} of ${equations.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = current.prompt(),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val answerFocusRequester = remember { FocusRequester() }
                            LaunchedEffect(mode, eqIndex) {
                                if (mode == LockVerifyMode.MATH) {
                                    delay(100)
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
                            mathError?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                            Button(
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !verified,
                                onClick = {
                                    if (verified) return@Button
                                    val parsed = answerInput.trim().replace('−', '-').toIntOrNull()
                                    if (parsed == current.answer) {
                                        answerInput = ""
                                        if (eqIndex + 1 >= equations.size) {
                                            verified = true
                                            onVerified()
                                        } else {
                                            eqIndex += 1
                                        }
                                    } else {
                                        answerInput = ""
                                        if (mathSettings.resetOnMistake) {
                                            eqIndex = 0
                                            mathError = "Incorrect — reset to equation 1."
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
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
