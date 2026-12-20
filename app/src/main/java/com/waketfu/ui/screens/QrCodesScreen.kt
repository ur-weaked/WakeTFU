package com.waketfu.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.waketfu.data.QrCodeEntity
import com.waketfu.qr.QrGenerator
import com.waketfu.qr.QrScannerView
import com.waketfu.ui.components.SlidingSegmentedControl
import java.util.UUID

private enum class QrAddMode(val label: String) {
    SCAN("Scan QR"),
    CREATE("Create QR")
}

@Composable
fun QrCodesScreen(
    qrCodes: List<QrCodeEntity>,
    showAddDialog: Boolean,
    onShowAddDialogChange: (Boolean) -> Unit,
    onAddQrCode: (name: String, payload: String) -> Unit,
    onDeleteQrCode: (QrCodeEntity) -> Unit
) {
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
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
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
                    IconButton(onClick = { onDeleteQrCode(code) }) {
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
        val overlayTint by animateColorAsState(
            targetValue = if (scanCaptured) Color(0x6616A34A) else Color(0x66DC2626),
            animationSpec = tween(durationMillis = 240),
            label = "add_qr_tint"
        )
        val borderColor by animateColorAsState(
            targetValue = if (scanCaptured) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.85f),
            animationSpec = tween(durationMillis = 240),
            label = "add_qr_border"
        )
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

                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                ) {
                                    drawRect(color = overlayTint)
                                    val cutout = minOf(size.width, size.height) * 0.68f
                                    val left = (size.width - cutout) / 2f
                                    val top = (size.height - cutout) / 2f
                                    val corner = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                                    drawRoundRect(
                                        color = Color.Transparent,
                                        topLeft = Offset(left, top),
                                        size = Size(cutout, cutout),
                                        cornerRadius = corner,
                                        blendMode = BlendMode.Clear
                                    )
                                    drawRoundRect(
                                        color = borderColor,
                                        topLeft = Offset(left, top),
                                        size = Size(cutout, cutout),
                                        cornerRadius = corner,
                                        style = Stroke(width = 2.5.dp.toPx())
                                    )
                                }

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
}
