package com.wscwm

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun PreviewCanvasBox(
    previewBitmap: ImageBitmap?,
    previewW: Int,
    previewH: Int,
    cropPlan: CropPlan,
    trimRightPx: Int,
    trimBottomPx: Int,
    watermarkMode: String = "image",
    hasWatermark: Boolean,
    watermarkPreview: ImageBitmap?,
    watermarkPosition: String,
    watermarkX: Int,
    watermarkY: Int,
    textWatermark: TextWatermarkConfig = TextWatermarkConfig(),
    removeWatermarkMargin: Boolean = false,
    addTimestamp: Boolean = false,
    timestampPosition: String = "bottom-center",
    cornerRadius: Dp = 12.dp,
    modifier: Modifier = Modifier
) {
    val accentColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current.density
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (previewBitmap != null) {
            Image(
                bitmap = previewBitmap,
                contentDescription = "Live screenshot preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "09:41",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start)
                )
                Text(
                    text = "${previewW}×${previewH} Homescreen",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant)
                        .align(Alignment.CenterHorizontally)
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val topPx = (cropPlan.top.toFloat() / previewH) * size.height
            val leftPx = (cropPlan.left.toFloat() / previewW) * size.width
            val keptW = (cropPlan.width.toFloat() / previewW) * size.width
            val keptH = (cropPlan.height.toFloat() / previewH) * size.height
            val shade = Color(0x88000000)

            if (!cropPlan.bypassCrop) {
                if (topPx > 0f) {
                    drawRect(shade, Offset.Zero, Size(size.width, min(topPx, size.height)))
                }
                if (topPx + keptH < size.height) {
                    drawRect(shade, Offset(0f, topPx + keptH), Size(size.width, size.height - (topPx + keptH)))
                }
                if (leftPx > 0f) {
                    drawRect(shade, Offset(0f, topPx), Size(min(leftPx, size.width), keptH))
                }
                if (leftPx + keptW < size.width) {
                    drawRect(shade, Offset(leftPx + keptW, topPx), Size(size.width - (leftPx + keptW), keptH))
                }
            }

            val borderStrokePx = 2.dp.toPx()
            val halfStroke = borderStrokePx / 2f
            val rOuter = (cornerRadius.toPx() - halfStroke).coerceAtLeast(0f)
            val borderLeft = (leftPx + halfStroke).coerceIn(0f, size.width)
            val borderTop = (topPx + halfStroke).coerceIn(0f, size.height)
            val borderRight = (leftPx + keptW - halfStroke).coerceAtLeast(borderLeft + 1f)
            val borderBottom = (topPx + keptH - halfStroke).coerceAtLeast(borderTop + 1f)
            val noTop = cropPlan.bypassCrop || cropPlan.top == 0
            val noLeft = cropPlan.bypassCrop || cropPlan.left == 0
            val noRight = cropPlan.bypassCrop || trimRightPx == 0
            val noBottom = cropPlan.bypassCrop || trimBottomPx == 0

            val borderPath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = borderLeft,
                        top = borderTop,
                        right = borderRight,
                        bottom = borderBottom,
                        topLeftCornerRadius = if (noTop && noLeft) CornerRadius(rOuter) else CornerRadius.Zero,
                        topRightCornerRadius = if (noTop && noRight) CornerRadius(rOuter) else CornerRadius.Zero,
                        bottomRightCornerRadius = if (noBottom && noRight) CornerRadius(rOuter) else CornerRadius.Zero,
                        bottomLeftCornerRadius = if (noBottom && noLeft) CornerRadius(rOuter) else CornerRadius.Zero
                    )
                )
            }
            drawPath(
                path = borderPath,
                color = accentColor,
                style = Stroke(width = borderStrokePx)
            )

            val canvasScaleX = keptW / cropPlan.width.toFloat()
            val canvasScaleY = keptH / cropPlan.height.toFloat()
            val tsScale = min(canvasScaleX, canvasScaleY)
            val wm = watermarkPreview
            if (watermarkMode == "image" && hasWatermark && wm != null) {
                val placement = ImageProcessor.planWatermark(
                    cropW = cropPlan.width,
                    cropH = cropPlan.height,
                    wmW = wm.width,
                    wmH = wm.height,
                    position = watermarkPosition,
                    customX = watermarkX,
                    customY = watermarkY,
                    removeMargin = removeWatermarkMargin
                )
                drawImage(
                    image = wm,
                    dstOffset = IntOffset(
                        (leftPx + placement.x * canvasScaleX).toInt(),
                        (topPx + placement.y * canvasScaleY).toInt()
                    ),
                    dstSize = IntSize(
                        (placement.width * canvasScaleX).toInt().coerceAtLeast(1),
                        (placement.height * canvasScaleY).toInt().coerceAtLeast(1)
                    )
                )
            } else if (watermarkMode == "text" && textWatermark.hasText) {
                drawIntoCanvas { canvas ->
                    ImageProcessor.drawTextWatermark(
                        canvas = canvas.nativeCanvas,
                        originX = leftPx,
                        originY = topPx,
                        cropW = keptW,
                        cropH = keptH,
                        density = density,
                        config = textWatermark,
                        position = watermarkPosition,
                        customX = watermarkX,
                        customY = watermarkY,
                        removeMargin = removeWatermarkMargin,
                        addTimestamp = addTimestamp,
                        scaleFactor = tsScale
                    )
                }
            }
            if (addTimestamp && watermarkMode != "text") {
                drawIntoCanvas { canvas ->
                    ImageProcessor.drawTimestamp(
                        canvas = canvas.nativeCanvas,
                        originX = leftPx,
                        originY = topPx,
                        cropW = keptW,
                        cropH = keptH,
                        density = density,
                        position = timestampPosition,
                        removeMargin = removeWatermarkMargin,
                        scaleFactor = tsScale
                    )
                }
            }
        }
    }
}

@Composable
internal fun EnlargedPreviewDialog(
    previewBitmap: ImageBitmap?,
    previewW: Int,
    previewH: Int,
    cropPlan: CropPlan,
    trimRightPx: Int,
    trimBottomPx: Int,
    watermarkMode: String = "image",
    hasWatermark: Boolean,
    watermarkPreview: ImageBitmap?,
    watermarkPosition: String,
    watermarkX: Int,
    watermarkY: Int,
    textWatermark: TextWatermarkConfig = TextWatermarkConfig(),
    removeWatermarkMargin: Boolean = false,
    addTimestamp: Boolean = false,
    timestampPosition: String = "bottom-center",
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val onSurfaceColor = MaterialTheme.colorScheme.onSurface
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            val maxW = maxWidth * 0.80f
            val maxH = (maxHeight * 0.80f).coerceAtMost((maxHeight - 72.dp).coerceAtLeast(160.dp))
            val aspect = (previewW.toFloat() / previewH.toFloat()).coerceIn(0.25f, 3.5f)
            val fitW: Dp
            val fitH: Dp
            if (maxW / aspect <= maxH) {
                fitW = maxW
                fitH = maxW / aspect
            } else {
                fitH = maxH
                fitW = maxH * aspect
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.60f)),
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .size(fitW, fitH)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {}
                ) {
                    PreviewCanvasBox(
                        previewBitmap = previewBitmap,
                        previewW = previewW,
                        previewH = previewH,
                        cropPlan = cropPlan,
                        trimRightPx = trimRightPx,
                        trimBottomPx = trimBottomPx,
                        watermarkMode = watermarkMode,
                        hasWatermark = hasWatermark,
                        watermarkPreview = watermarkPreview,
                        watermarkPosition = watermarkPosition,
                        watermarkX = watermarkX,
                        watermarkY = watermarkY,
                        textWatermark = textWatermark,
                        removeWatermarkMargin = removeWatermarkMargin,
                        addTimestamp = addTimestamp,
                        timestampPosition = timestampPosition,
                        cornerRadius = 16.dp,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { contentDescription = "Close enlarged preview" }
                    ) {
                        Canvas(modifier = Modifier.size(14.dp)) {
                            val stroke = 2.dp.toPx()
                            drawLine(
                                color = onSurfaceColor,
                                start = Offset.Zero,
                                end = Offset(size.width, size.height),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = onSurfaceColor,
                                start = Offset(size.width, 0f),
                                end = Offset(0f, size.height),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InfoDialog(
    appVersionName: String,
    section: String,
    onToggleSection: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(onDismiss = onDismiss) {
        Text(
            text = if (section == "info") "Screenshot CWM" else "Instructions for Use",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        if (section == "info") {
            val context = LocalContext.current
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${appVersionName} • weaked",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Screenshot Crop, Watermark.",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Open-source, 100% offline and no unnecessary permissions. Automatically detects and trims fullscreen & long screenshots, applies an optional Image or Text watermark or timestamp, and copies the image to your clipboard.",
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
                Text(
                    text = "Get updates",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StoreBadgeButton(
                        label = "GitHub",
                        isGitHub = true,
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://github.com/ur-weaked/wSCWM/releases")
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    StoreBadgeButton(
                        label = "Obtainium",
                        isGitHub = false,
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.wscwm%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fur-weaked%252FwSCWM%2522%252C%2522author%2522%253A%2522ur-weaked%2522%252C%2522name%2522%253A%2522Screenshot%2520CWM%2522%257D")
                                )
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("1. Allow permissions", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Grant Notifications and Storage permissions so the app can run and save screenshots.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("2. Select screenshot & folder", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Pick a fullscreen screenshot for the top preview and connect your Screenshots folder.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("3. Set crop settings", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("Set how much you want to trim from each side for Portrait and Landscape, then tap Save.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("4. Add a watermark", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Text("You may choose an Image (.PNG) or Text watermark, optionally enable Add Timestamp, and tap Save.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Tap Start Auto-Edit at the bottom when you're ready.", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("Tip: Set App Battery Usage to Unrestricted in Android Settings so Auto-Edit stays active.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Close")
            }
            Button(
                onClick = onToggleSection,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(if (section == "info") "Instructions" else "Back")
            }
        }
    }
}

@Composable
private fun StoreBadgeButton(
    label: String,
    isGitHub: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val githubPath = remember {
        PathParser().parsePathString(
            "M12,1.27C5.86,1.27,0.89,6.24,0.89,12.38C0.89,17.29,4.08,21.46,8.5,22.93C9.05,23.03,9.25,22.69,9.25,22.4C9.25,22.14,9.24,21.26,9.24,20.32C6.44,20.84,5.72,19.64,5.49,19.01C5.37,18.69,4.82,17.7,4.35,17.44C3.96,17.23,3.4,16.71,4.34,16.7C5.22,16.68,5.85,17.51,6.06,17.85C7.07,19.55,8.68,19.07,9.32,18.78C9.42,18.05,9.71,17.56,10.03,17.28C7.55,17,4.96,16.04,4.96,11.78C4.96,10.57,5.39,9.57,6.1,8.79C5.99,8.51,5.6,7.37,6.21,5.83C6.21,5.83,7.14,5.53,9.26,6.97C10.15,6.72,11.09,6.6,12.03,6.6C12.97,6.6,13.91,6.72,14.8,6.97C16.92,5.52,17.85,5.83,17.85,5.83C18.46,7.37,18.07,8.51,17.96,8.79C18.67,9.57,19.1,10.56,19.1,11.78C19.1,16.05,16.5,17,14.02,17.28C14.43,17.63,14.78,18.3,14.78,19.35C14.78,20.85,14.77,22.05,14.77,22.4C14.77,22.69,14.97,23.04,15.53,22.93C19.93,21.46,23.11,17.28,23.11,12.38C23.11,6.24,18.14,1.27,12,1.27Z"
        ).toPath()
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF141B17),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(modifier = Modifier.size(20.dp)) {
                if (isGitHub) {
                    scale(
                        scaleX = size.width / 24f,
                        scaleY = size.height / 24f,
                        pivot = Offset.Zero
                    ) {
                        drawPath(path = githubPath, color = Color.White)
                    }
                } else {
                    drawCircle(color = Color(0xFF6741D9))
                    val stroke = 2.dp.toPx()
                    val cx = size.width / 2f
                    drawLine(
                        color = Color.White,
                        start = Offset(cx, size.height * 0.27f),
                        end = Offset(cx, size.height * 0.58f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(cx - size.width * 0.14f, size.height * 0.45f),
                        end = Offset(cx, size.height * 0.59f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(cx + size.width * 0.14f, size.height * 0.45f),
                        end = Offset(cx, size.height * 0.59f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color.White,
                        start = Offset(size.width * 0.33f, size.height * 0.72f),
                        end = Offset(size.width * 0.67f, size.height * 0.72f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }
            Column {
                Text(
                    text = "GET IT ON",
                    fontSize = 8.5.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFCBD5E1),
                    maxLines = 1
                )
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ClearWatermarkDialog(
    watermarkName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(onDismiss = onDismiss) {
        Text(
            text = "Clear Watermark?",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Remove ${watermarkName}? Screenshots will still crop and save without a watermark.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Clear")
            }
        }
    }
}

@Composable
internal fun TextWatermarkDialog(
    initialConfig: TextWatermarkConfig,
    hasSavedText: Boolean,
    addTimestamp: Boolean,
    onSave: (TextWatermarkConfig) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialConfig) { mutableStateOf(initialConfig.text) }
    var colorHex by remember(initialConfig) { mutableStateOf(initialConfig.colorHex) }
    var shadow by remember(initialConfig) { mutableStateOf(initialConfig.shadow) }
    var outline by remember(initialConfig) { mutableStateOf(initialConfig.outline) }
    var sizeDp by remember(initialConfig) { mutableStateOf(initialConfig.sizeDp) }
    var opacity by remember(initialConfig) { mutableStateOf(initialConfig.opacity) }
    var layout by remember(initialConfig) { mutableStateOf(initialConfig.layout) }
    var rotationDeg by remember(initialConfig) { mutableStateOf(initialConfig.rotationDeg) }
    var spacingDp by remember(initialConfig) { mutableStateOf(initialConfig.spacingDp) }

    val density = LocalDensity.current.density
    val stripConfig = TextWatermarkConfig(
        text = text.trim().ifEmpty { "@weaked" },
        colorHex = colorHex,
        shadow = shadow,
        outline = outline,
        sizeDp = sizeDp,
        opacity = opacity,
        layout = layout,
        rotationDeg = rotationDeg,
        spacingDp = spacingDp
    )

    GlassDialog(onDismiss = onDismiss) {
        Text(
            text = "Text Watermark",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )

        Surface(
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0xFFF3F8F5))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            ImageProcessor.drawTextWatermark(
                                canvas = canvas.nativeCanvas,
                                originX = 0f,
                                originY = 0f,
                                cropW = size.width,
                                cropH = size.height,
                                density = density,
                                config = stripConfig,
                                position = "center",
                                addTimestamp = addTimestamp,
                                scaleFactor = if (layout == "repeating") 0.46f else 0.62f
                            )
                        }
                    }
                    Text(
                        text = "Light",
                        fontSize = 10.sp,
                        color = Color(0xFF64748B),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(Color(0xFF0B110E))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawIntoCanvas { canvas ->
                            ImageProcessor.drawTextWatermark(
                                canvas = canvas.nativeCanvas,
                                originX = 0f,
                                originY = 0f,
                                cropW = size.width,
                                cropH = size.height,
                                density = density,
                                config = stripConfig,
                                position = "center",
                                addTimestamp = addTimestamp,
                                scaleFactor = if (layout == "repeating") 0.46f else 0.62f
                            )
                        }
                    }
                    Text(
                        text = "Dark",
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = ImageProcessor.sanitizeWatermarkText(it) },
                singleLine = true,
                label = { Text("Watermark Text") },
                placeholder = { Text("@weaked") },
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(if (addTimestamp) "Timestamp appended automatically" else "Single line")
                        Text("${text.length}/${ImageProcessor.TEXT_WATERMARK_MAX_LENGTH}")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Color",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ImageProcessor.TEXT_WATERMARK_COLORS.forEach { (_, hex) ->
                    val isSelected = colorHex.equals(hex, ignoreCase = true)
                    val swatchColor = Color(ImageProcessor.parseTextColorInt(hex))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (isSelected) 2.5.dp else 1.2.dp,
                                color = if (isSelected) AppGreen else MaterialTheme.colorScheme.outline,
                                shape = CircleShape
                            )
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            val checkColor = if (hex == "#FFFFFF" || hex == "#94A3B8") Color(0xFF111827) else Color.White
                            Canvas(modifier = Modifier.size(13.dp)) {
                                val path = Path().apply {
                                    moveTo(size.width * 0.14f, size.height * 0.52f)
                                    lineTo(size.width * 0.40f, size.height * 0.78f)
                                    lineTo(size.width * 0.86f, size.height * 0.24f)
                                }
                                drawPath(
                                    path = path,
                                    color = checkColor,
                                    style = Stroke(
                                        width = 2.2.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }
                }
            }

            CircularToggleRow(
                title = "Shadow",
                checked = shadow,
                onCheckedChange = { shadow = it }
            )
            CircularToggleRow(
                title = "Outline",
                checked = outline,
                onCheckedChange = { outline = it }
            )

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Size", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text("${sizeDp} dp", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = sizeDp.toFloat(),
                    onValueChange = { sizeDp = it.roundToInt().coerceIn(10, 36) },
                    valueRange = 10f..36f
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Opacity", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                    Text("${(opacity * 100f).roundToInt()}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = opacity,
                    onValueChange = { opacity = ((it * 20f).roundToInt() / 20f).coerceIn(0.15f, 1.0f) },
                    valueRange = 0.15f..1.0f
                )
            }

            Text(
                text = "Layout Mode",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("single" to "Single", "repeating" to "Repeating").forEach { (id, label) ->
                    val selected = layout == id
                    FilterChip(
                        selected = selected,
                        onClick = { layout = id },
                        label = { Text(label) },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = AppGreen.copy(alpha = 0.72f),
                            selectedLabelColor = Color.White
                        ),
                        border = BorderStroke(
                            1.2.dp,
                            if (selected) Color(0xFF64C78F).copy(alpha = 0.85f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
                        )
                    )
                }
            }

            if (layout == "repeating") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Rotation", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("${rotationDeg}°", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(
                        value = rotationDeg.toFloat(),
                        onValueChange = { rotationDeg = ((it / 5f).roundToInt() * 5).coerceIn(-45, 45) },
                        valueRange = -45f..45f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Spacing", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text("${spacingDp} dp", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Slider(
                        value = spacingDp.toFloat(),
                        onValueChange = { spacingDp = ((it / 8f).roundToInt() * 8).coerceIn(32, 160) },
                        valueRange = 32f..160f
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasSavedText) {
                TextButton(onClick = onClear) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Box {}
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = text.trim().isNotEmpty(),
                    onClick = {
                        onSave(
                            TextWatermarkConfig(
                                text = text.trim(),
                                colorHex = colorHex,
                                shadow = shadow,
                                outline = outline,
                                sizeDp = sizeDp,
                                opacity = opacity,
                                layout = layout,
                                rotationDeg = rotationDeg,
                                spacingDp = spacingDp
                            )
                        )
                    },
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Text("Save")
                }
            }
        }
    }
}

@Composable
internal fun UnsavedChangesDialog(
    unsavedSections: List<String>,
    onSaveAndStart: () -> Unit,
    onDiscardAndStart: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassDialog(onDismiss = onDismiss) {
        Text(
            text = "Unsaved Settings",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "You have unsaved edits in ${unsavedSections.joinToString(", ")}. Save them before starting Auto-Edit?",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onSaveAndStart,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save & Start")
            }
            OutlinedButton(
                onClick = onDiscardAndStart,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Discard & Start")
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Cancel")
            }
        }
    }
}
