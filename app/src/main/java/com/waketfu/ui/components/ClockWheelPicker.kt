package com.waketfu.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val ItemHeight = 52.dp
private val PickerHeight = 148.dp
private val ColumnWidth = 88.dp
private const val LOOP_MULTIPLIER = 400

/**
 * Material 3 Expressive inline scroll time picker:
 * - Separate rounded highlight pills behind active hour and minute values
 * - Partially visible neighboring numbers with a smooth vertical edge fade
 * - Stacked vertical AM/PM connected toggle in 12-hour mode
 * - Tapping the active hour or minute opens manual time entry
 */
@Composable
fun ClockWheelPicker(
    hour24: Int,
    minute: Int,
    use24HourFormat: Boolean,
    onTimeChange: (hour24: Int, minute: Int) -> Unit,
    onTapToType: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isPm = hour24 >= 12
    val displayHourIndex = if (use24HourFormat) {
        hour24.coerceIn(0, 23)
    } else {
        val h12 = when (val mod = hour24 % 12) {
            0 -> 12
            else -> mod
        }
        h12 - 1
    }

    val hourItems = remember(use24HourFormat) {
        if (use24HourFormat) (0..23).map { it.toString().padStart(2, '0') }
        else (1..12).map { it.toString().padStart(2, '0') }
    }
    val minuteItems = remember { (0..59).map { it.toString().padStart(2, '0') } }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(PickerHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        WheelColumn(
            items = hourItems,
            selectedIndex = displayHourIndex,
            loop = true,
            accessibilityLabel = "Hour. Tap to type time.",
            onTapCenter = onTapToType,
            onSelectedIndexChange = { idx ->
                val nextHour = if (use24HourFormat) {
                    idx
                } else {
                    val h12 = idx + 1
                    when {
                        !isPm && h12 == 12 -> 0
                        !isPm -> h12
                        h12 == 12 -> 12
                        else -> h12 + 12
                    }
                }
                onTimeChange(nextHour, minute)
            }
        )

        Text(
            text = ":",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(24.dp),
            textAlign = TextAlign.Center
        )

        WheelColumn(
            items = minuteItems,
            selectedIndex = minute.coerceIn(0, 59),
            loop = true,
            accessibilityLabel = "Minute. Tap to type time.",
            onTapCenter = onTapToType,
            onSelectedIndexChange = { idx -> onTimeChange(hour24, idx) }
        )

        if (!use24HourFormat) {
            VerticalPeriodToggle(
                isPm = isPm,
                onSelectPm = { wantPm ->
                    val nextHour = when {
                        wantPm && hour24 < 12 -> hour24 + 12
                        !wantPm && hour24 >= 12 -> hour24 - 12
                        else -> hour24
                    }
                    onTimeChange(nextHour, minute)
                },
                modifier = Modifier.padding(start = 16.dp)
            )
        }
    }
}

@Composable
private fun VerticalPeriodToggle(
    isPm: Boolean,
    onSelectPm: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(58.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PeriodOption(
            label = "AM",
            selected = !isPm,
            onClick = { onSelectPm(false) }
        )
        PeriodOption(
            label = "PM",
            selected = isPm,
            onClick = { onSelectPm(true) }
        )
    }
}

@Composable
private fun PeriodOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(durationMillis = 160),
        label = "period_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 160),
        label = "period_fg"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
            color = contentColor
        )
    }
}

@Composable
private fun WheelColumn(
    items: List<String>,
    selectedIndex: Int,
    loop: Boolean,
    accessibilityLabel: String,
    onTapCenter: () -> Unit,
    onSelectedIndexChange: (Int) -> Unit
) {
    val size = items.size.coerceAtLeast(1)
    val safeIndex = selectedIndex.coerceIn(0, size - 1)
    val totalCount = if (loop) size * LOOP_MULTIPLIER else size
    val middleBase = if (loop) (LOOP_MULTIPLIER / 2) * size else 0
    val initialVirtualIndex = middleBase + safeIndex

    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialVirtualIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val centeredVirtual by remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, totalCount - 1) }
    }
    val centeredReal = centeredVirtual % size

    LaunchedEffect(safeIndex) {
        if (!listState.isScrollInProgress && (listState.firstVisibleItemIndex % size) != safeIndex) {
            val targetVirtual = middleBase + safeIndex
            listState.scrollToItem(targetVirtual)
        }
    }

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && centeredReal != safeIndex) {
            onSelectedIndexChange(centeredReal)
        }
    }

    Box(
        modifier = Modifier
            .width(ColumnWidth)
            .height(PickerHeight)
            .semantics { contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center
    ) {
        // Active value rounded pill behind the center row
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ItemHeight)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(18.dp)
                )
        )

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = (PickerHeight - ItemHeight) / 2),
            modifier = Modifier
                .fillMaxWidth()
                .height(PickerHeight)
                .clip(RoundedCornerShape(18.dp))
                .verticalFadeEdge(topFadeEnd = 0.28f, bottomFadeStart = 0.72f)
        ) {
            items(count = totalCount) { virtualIndex ->
                val realIndex = virtualIndex % size
                val label = items[realIndex]
                val distance = abs(virtualIndex - centeredVirtual)
                val targetAlpha = when (distance) {
                    0 -> 1f
                    1 -> 0.42f
                    else -> 0.14f
                }
                val targetScale = when (distance) {
                    0 -> 1f
                    1 -> 0.8f
                    else -> 0.68f
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 32.sp
                    ),
                    color = if (distance == 0) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ItemHeight)
                        .graphicsLayer {
                            alpha = targetAlpha
                            scaleX = targetScale
                            scaleY = targetScale
                        }
                        .then(
                            if (distance == 0) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                    onClick = onTapCenter
                                )
                            } else {
                                Modifier
                            }
                        )
                        .wrapContentHeight(Alignment.CenterVertically)
                )
            }
        }
    }
}
