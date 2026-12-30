package com.waketfu.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive segmented card corner shape:
 * large outer corners (24dp) with tight inner corners (5dp) between grouped rows.
 */
fun groupedItemShape(
    index: Int,
    count: Int,
    outerRadius: Dp = 24.dp,
    innerRadius: Dp = 5.dp
): RoundedCornerShape {
    if (count <= 1) return RoundedCornerShape(outerRadius)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerRadius,
            topEnd = outerRadius,
            bottomStart = innerRadius,
            bottomEnd = innerRadius
        )
        count - 1 -> RoundedCornerShape(
            topStart = innerRadius,
            topEnd = innerRadius,
            bottomStart = outerRadius,
            bottomEnd = outerRadius
        )
        else -> RoundedCornerShape(innerRadius)
    }
}

@Composable
fun LeadingCircleBadge(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(containerColor)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
            }
        } else {
            null
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedIconColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = MaterialTheme.colorScheme.outline
        )
    )
}

/**
 * Soft vertical fade mask so neighboring wheel picker rows melt smoothly into the container edge.
 */
fun Modifier.verticalFadeEdge(
    topFadeEnd: Float = 0.28f,
    bottomFadeStart: Float = 0.72f
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Transparent,
                topFadeEnd to Color.Black,
                bottomFadeStart to Color.Black,
                1f to Color.Transparent
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Soft left-edge fade mask so exiting ticker text softens into the edge without dimming resting text.
 */
fun Modifier.horizontalLeftFadeEdge(fadeWidth: Dp = 14.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fadePx = fadeWidth.toPx().coerceAtMost(size.width)
        if (fadePx > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, Color.Black),
                    startX = 0f,
                    endX = fadePx
                ),
                blendMode = BlendMode.DstIn
            )
        }
    }

/**
 * Full-bleed translucent QR scanner cutout with light red -> green tint and 4 solid corner brackets.
 */
@Composable
fun CornerBracketScannerOverlay(
    matched: Boolean,
    modifier: Modifier = Modifier,
    cutoutFraction: Float = 0.68f,
    cornerRadiusDp: Dp = 24.dp,
    bracketLengthDp: Dp = 32.dp,
    strokeWidthDp: Dp = 4.dp
) {
    val overlayTint by animateColorAsState(
        targetValue = if (matched) Color(0x3816A34A) else Color(0x38DC2626),
        animationSpec = tween(durationMillis = 240),
        label = "scanner_tint"
    )
    val bracketColor by animateColorAsState(
        targetValue = if (matched) Color(0xFF22C55E) else Color(0xFFEF4444),
        animationSpec = tween(durationMillis = 240),
        label = "scanner_brackets"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        drawRect(color = overlayTint)
        val cutout = minOf(size.width, size.height) * cutoutFraction
        val left = (size.width - cutout) / 2f
        val top = (size.height - cutout) / 2f
        val right = left + cutout
        val bottom = top + cutout
        val radius = cornerRadiusDp.toPx()

        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(cutout, cutout),
            cornerRadius = CornerRadius(radius, radius),
            blendMode = BlendMode.Clear
        )

        val leg = bracketLengthDp.toPx().coerceAtMost(cutout * 0.35f)
        val stroke = Stroke(
            width = strokeWidthDp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        // Top-left bracket
        drawPath(
            path = Path().apply {
                moveTo(left, top + leg)
                lineTo(left, top + radius)
                quadraticTo(left, top, left + radius, top)
                lineTo(left + leg, top)
            },
            color = bracketColor,
            style = stroke
        )
        // Top-right bracket
        drawPath(
            path = Path().apply {
                moveTo(right - leg, top)
                lineTo(right - radius, top)
                quadraticTo(right, top, right, top + radius)
                lineTo(right, top + leg)
            },
            color = bracketColor,
            style = stroke
        )
        // Bottom-left bracket
        drawPath(
            path = Path().apply {
                moveTo(left, bottom - leg)
                lineTo(left, bottom - radius)
                quadraticTo(left, bottom, left + radius, bottom)
                lineTo(left + leg, bottom)
            },
            color = bracketColor,
            style = stroke
        )
        // Bottom-right bracket
        drawPath(
            path = Path().apply {
                moveTo(right - leg, bottom)
                lineTo(right - radius, bottom)
                quadraticTo(right, bottom, right, bottom - radius)
                lineTo(right, bottom - leg)
            },
            color = bracketColor,
            style = stroke
        )
    }
}
