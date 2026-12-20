package com.waketfu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val ItemHeight = 44.dp
private val PickerHeight = 220.dp
private const val LOOP_MULTIPLIER = 400

@Composable
fun ClockWheelPicker(
    hour24: Int,
    minute: Int,
    use24HourFormat: Boolean,
    onTimeChange: (hour24: Int, minute: Int) -> Unit,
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
        else (1..12).map { it.toString() }
    }
    val minuteItems = remember { (0..59).map { it.toString().padStart(2, '0') } }
    val periodItems = remember { listOf("AM", "PM") }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PickerHeight),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(ItemHeight)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp)
                )
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            WheelColumn(
                items = hourItems,
                selectedIndex = displayHourIndex,
                loop = true,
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
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(20.dp),
                textAlign = TextAlign.Center
            )

            WheelColumn(
                items = minuteItems,
                selectedIndex = minute.coerceIn(0, 59),
                loop = true,
                onSelectedIndexChange = { idx -> onTimeChange(hour24, idx) }
            )

            if (!use24HourFormat) {
                WheelColumn(
                    items = periodItems,
                    selectedIndex = if (isPm) 1 else 0,
                    loop = false,
                    onSelectedIndexChange = { idx ->
                        val wantPm = idx == 1
                        val nextHour = when {
                            wantPm && hour24 < 12 -> hour24 + 12
                            !wantPm && hour24 >= 12 -> hour24 - 12
                            else -> hour24
                        }
                        onTimeChange(nextHour, minute)
                    },
                    widthDp = 64
                )
            }
        }
    }
}

@Composable
private fun WheelColumn(
    items: List<String>,
    selectedIndex: Int,
    loop: Boolean,
    onSelectedIndexChange: (Int) -> Unit,
    widthDp: Int = 72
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

    LaunchedEffect(listState.isScrollInProgress) {
        if (!listState.isScrollInProgress && centeredReal != safeIndex) {
            onSelectedIndexChange(centeredReal)
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = (PickerHeight - ItemHeight) / 2),
        modifier = Modifier
            .height(PickerHeight)
            .width(widthDp.dp)
    ) {
        items(count = totalCount) { virtualIndex ->
            val realIndex = virtualIndex % size
            val label = items[realIndex]
            val distance = abs(virtualIndex - centeredVirtual)
            val targetAlpha = when (distance) {
                0 -> 1f
                1 -> 0.5f
                else -> 0.22f
            }
            val targetScale = when (distance) {
                0 -> 1f
                1 -> 0.86f
                else -> 0.72f
            }
            Text(
                text = label,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 28.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ItemHeight)
                    .graphicsLayer {
                        alpha = targetAlpha
                        scaleX = targetScale
                        scaleY = targetScale
                    }
                    .wrapContentHeight(Alignment.CenterVertically)
            )
        }
    }
}
