package com.waketfu.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waketfu.data.AlarmEntity
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.qr.QrGenerator
import com.waketfu.qr.QrScannerView
import com.waketfu.ui.components.CornerBracketScannerOverlay
import com.waketfu.ui.components.LockGateDialog
import com.waketfu.ui.components.SlidingSegmentedControl
import java.time.ZonedDateTime
import java.util.UUID

private enum class QrAddMode(val label: String) {
    SCAN("Scan QR"),
    CREATE("Create QR")
}

@Composable
fun QrCodesScreen(
    qrCodes: List<QrCodeEntity>,
    alarms: List<AlarmEntity> = emptyList(),
    mathSettings: GlobalMathSettings = GlobalMathSettings(),
    activeSnoozes: Map<Long, Long> = emptyMap(),
    activeRingingAlarmId: Long = -1L,
    showAddDialog: Boolean,
    onShowAddDialogChange: (Boolean) -> Unit,
    onAddQrCode: (name: String, payload: String) -> Unit,
    onDeleteQrCode: (QrCodeEntity) -> Unit
) {
    var lockedDelete by remember { mutableStateOf<Pair<QrCodeEntity, AlarmEntity>?>(null) }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("QR codes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "Scan an existing QR code or create a printable one to place away from bed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { onShowAddDialogChange(true) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add")
                }
            }
        }

        if (qrCodes.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("No saved QR codes yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Alarms using \"Any scannable QR code\" already work without adding a code here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(qrCodes, key = { it.id }) { code ->
            val bitmap = remember(code.payload) { QrGenerator.renderBitmap(code.payload, 360) }
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "QR code for ${code.name}",
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(4.dp)
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(code.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = code.payload,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        val now = ZonedDateTime.now()
                        val nowMillis = now.toInstant().toEpochMilli()
                        val blockingAlarm = alarms.firstOrNull { alarm ->
                            alarm.assignedCodeId == code.id && (
                                (activeRingingAlarmId > 0L && activeRingingAlarmId == alarm.id) ||
                                    AlarmScheduleCalculator.isWithinLockWindow(
                                        alarm = alarm,
                                        now = now,
                                        windowMinutes = 60L,
                                        snoozeUntilMillis = activeSnoozes[alarm.id]?.takeIf { it > nowMillis }
                                    )
                                )
                        }
                        if (blockingAlarm != null) {
                            lockedDelete = code to blockingAlarm
                        } else {
                            onDeleteQrCode(code)
                        }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete ${code.name}")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(88.dp)) }
    }

    if (showAddDialog) {
        val context = LocalContext.current
        val lifecycleOwner = LocalLifecycleOwner.current
        var mode by remember { mutableStateOf(QrAddMode.SCAN) }
        var name by remember { mutableStateOf("") }
        var generatedPayload by remember {
            mutableStateOf("WAKETFU-${UUID.randomUUID().toString().take(8).uppercase()}")
        }
        var scannedPayload by remember { mutableStateOf("") }
        var torchEnabled by remember { mutableStateOf(false) }
        var hasFlashUnit by remember { mutableStateOf(false) }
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

        val scanCaptured = scannedPayload.isNotBlank()
        val activePayload = if (mode == QrAddMode.SCAN) scannedPayload else generatedPayload

        AlertDialog(
            onDismissRequest = {
                torchEnabled = false
                onShowAddDialogChange(false)
            },
            title = { Text("Add QR code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SlidingSegmentedControl(
                        items = QrAddMode.entries,
                        selectedItem = mode,
                        label = { it.label },
                        onSelect = { next ->
                            mode = next
                            if (next != QrAddMode.SCAN) torchEnabled = false
                        }
                    )

                    if (mode == QrAddMode.SCAN) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (hasCameraPermission) {
                                QrScannerView(
                                    modifier = Modifier.fillMaxSize(),
                                    torchEnabled = torchEnabled,
                                    onHasFlashUnit = { hasFlashUnit = it },
                                    onQrDetected = { raw ->
                                        if (scannedPayload.isBlank()) {
                                            scannedPayload = raw.trim()
                                            torchEnabled = false
                                        }
                                    }
                                )

                                CornerBracketScannerOverlay(
                                    matched = scanCaptured,
                                    cornerRadiusDp = 18.dp,
                                    bracketLengthDp = 26.dp,
                                    strokeWidthDp = 3.5.dp
                                )

                                if (hasFlashUnit && !scanCaptured) {
                                    IconButton(
                                        onClick = { torchEnabled = !torchEnabled },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (torchEnabled) Color.White else Color.Black.copy(alpha = 0.5f)
                                            )
                                    ) {
                                        Icon(
                                            imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                            contentDescription = if (torchEnabled) "Turn flash off" else "Turn flash on",
                                            tint = if (torchEnabled) Color.Black else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (scanCaptured) Color(0xCC16A34A) else Color.Black.copy(alpha = 0.58f),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 10.dp)
                                ) {
                                    Text(
                                        text = if (scanCaptured) "QR captured!" else "Point at any existing QR code",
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
                                        "Camera permission is needed to scan an existing QR code.",
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                            Text("Allow")
                                        }
                                        OutlinedButton(onClick = {
                                            context.startActivity(
                                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.fromParts("package", context.packageName, null)
                                                }
                                            )
                                        }) {
                                            Text("App info", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }

                        if (scanCaptured) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = scannedPayload,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { scannedPayload = "" }) {
                                    Text("Rescan")
                                }
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = generatedPayload,
                            onValueChange = { generatedPayload = it },
                            label = { Text("QR payload text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Location name (e.g. Bathroom Mirror)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && activePayload.isNotBlank(),
                    onClick = {
                        torchEnabled = false
                        onAddQrCode(name.trim(), activePayload.trim())
                        onShowAddDialogChange(false)
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    torchEnabled = false
                    onShowAddDialogChange(false)
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    lockedDelete?.let { (code, alarm) ->
        val nowMillis = System.currentTimeMillis()
        val isRinging = activeRingingAlarmId > 0L && activeRingingAlarmId == alarm.id
        val isSnoozed = activeSnoozes[alarm.id]?.let { it > nowMillis } == true
        val (title, subtitle) = when {
            isRinging -> "QR code in use" to "Verify to delete \"${code.name}\" while an alarm is ringing."
            isSnoozed -> "QR code in use" to "Verify to delete \"${code.name}\" while an alarm is snoozed."
            else -> "QR code in use" to "Verify to delete \"${code.name}\" (used by an alarm due within 1 hour)."
        }
        LockGateDialog(
            alarm = alarm,
            actionLabel = "delete QR code",
            assignedCode = code,
            mathSettings = mathSettings,
            title = title,
            subtitle = subtitle,
            onVerified = {
                lockedDelete = null
                onDeleteQrCode(code)
            },
            onDismiss = { lockedDelete = null }
        )
    }
}
