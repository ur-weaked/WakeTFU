package com.wscwm

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

internal val AppGreen = Color(0xFF348658)

internal val AppDarkColorScheme = darkColorScheme(
    primary = AppGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF205437),
    onPrimaryContainer = Color(0xFFD5F5E3),
    secondary = Color(0xFF4BA372),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF255F3E),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF53B07B),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF1D4D32),
    onTertiaryContainer = Color(0xFFD5F5E3),
    background = Color(0xFF0B110E),
    onBackground = Color(0xFFE9F2EC),
    surface = Color(0xFF101914),
    onSurface = Color(0xFFE9F2EC),
    surfaceVariant = Color(0xFF17261E),
    onSurfaceVariant = Color(0xFFB3C7BA),
    outline = Color(0xFF3B6E52),
    outlineVariant = Color(0xFF2D5940)
)

internal val AppLightColorScheme = lightColorScheme(
    primary = AppGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD5EFE0),
    onPrimaryContainer = Color(0xFF0E3822),
    secondary = Color(0xFF276B45),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCDE9D8),
    onSecondaryContainer = Color(0xFF0E3822),
    tertiary = Color(0xFF348658),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD5EFE0),
    onTertiaryContainer = Color(0xFF0E3822),
    background = Color(0xFFF3F8F5),
    onBackground = Color(0xFF102017),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF102017),
    surfaceVariant = Color(0xFFE4EFE8),
    onSurfaceVariant = Color(0xFF3E5949),
    outline = Color(0xFF5D8E72),
    outlineVariant = Color(0xFF92BCA3)
)

@Composable
internal fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    borderColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.2.dp, borderColor),
        content = {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    )
}

@Composable
internal fun CollapsibleGlassCard(
    title: String,
    summary: String,
    expanded: Boolean,
    unsaved: Boolean = false,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val unsavedColor = if (isSystemInDarkTheme()) Color(0xFFFBBF24) else Color(0xFFB45309)
    val showCollapsedUnsaved = !expanded && unsaved
    val cardBorderColor = if (showCollapsedUnsaved) {
        unsavedColor.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    }
    GlassCard(borderColor = cardBorderColor) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (!expanded) {
                    Text(
                        text = if (showCollapsedUnsaved) "Unsaved · ${summary}" else summary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (showCollapsedUnsaved) FontWeight.Medium else FontWeight.Normal,
                        color = if (showCollapsedUnsaved) unsavedColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            ExpandChevron(expanded = expanded)
        }

        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
internal fun ExpandChevron(expanded: Boolean) {
    val chevronColor = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = Modifier.size(20.dp)) {
        val leftX = size.width * 0.22f
        val midX = size.width * 0.5f
        val rightX = size.width * 0.78f
        val topY = size.height * 0.34f
        val bottomY = size.height * 0.66f
        val path = Path().apply {
            if (expanded) {
                moveTo(leftX, bottomY)
                lineTo(midX, topY)
                lineTo(rightX, bottomY)
            } else {
                moveTo(leftX, topY)
                lineTo(midX, bottomY)
                lineTo(rightX, topY)
            }
        }
        drawPath(
            path = path,
            color = chevronColor,
            style = Stroke(
                width = 2.2.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
internal fun CircularToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val borderColor = if (checked) AppGreen else MaterialTheme.colorScheme.outline
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked) AppGreen else Color.Transparent)
                .border(1.8.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Canvas(modifier = Modifier.size(12.dp)) {
                    val path = Path().apply {
                        moveTo(size.width * 0.14f, size.height * 0.52f)
                        lineTo(size.width * 0.40f, size.height * 0.78f)
                        lineTo(size.width * 0.86f, size.height * 0.24f)
                    }
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }
    }
}

@Composable
internal fun GlassDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
            border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
        }
    }
}
