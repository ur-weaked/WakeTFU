package com.waketfu.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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

private val IntervalItemHeight = 36.dp
private val IntervalPickerHeight = 84.dp
private const val WHEEL_MIN = 2
private const val WHEEL_MAX = 99
private const val ABS_MAX = 365

/**
 * Compact rotating wheel for intervals 2..99 with partially visible fading neighbors
 * matching the expressive ClockWheelPicker style.
 * Tapping the selected center value lets the user type any interval from 2 to 365.
 */
@Composable
fun IntervalWheelPicker(
    value: Int,
    onValueChange: (Int) -> Unit,
    onTapToType: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(WHEEL_MIN, ABS_MAX)
    val wheelItems = remember { (WHEEL_MIN..WHEEL_MAX).toList() }

    Box(
        modifier = modifier
            .width(76.dp)
            .height(IntervalPickerHeight)
            .clip(RoundedCornerShape(14.dp))
            .semantics { contentDescription = "Every $clamped days. Tap to type a value." },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntervalItemHeight)
                .background(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp)
                )
        )

        if (clamped <= WHEEL_MAX) {
            val targetIndex = clamped - WHEEL_MIN
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = targetIndex)
            val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
            val centeredIndex by remember {
                derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, wheelItems.lastIndex) }
            }

            LaunchedEffect(targetIndex) {
                if (!listState.isScrollInProgress && listState.firstVisibleItemIndex != targetIndex) {
                    listState.scrollToItem(targetIndex)
                }
            }

            LaunchedEffect(listState.isScrollInProgress) {
                if (!listState.isScrollInProgress) {
                    val settledValue = wheelItems[centeredIndex]
                    if (settledValue != clamped) {
                        onValueChange(settledValue)
                    }
                }
            }

            LazyColumn(
                state = listState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(vertical = (IntervalPickerHeight - IntervalItemHeight) / 2),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntervalPickerHeight)
                    .verticalFadeEdge(topFadeEnd = 0.28f, bottomFadeStart = 0.72f)
            ) {
                items(count = wheelItems.size) { index ->
                    val number = wheelItems[index]
                    val distance = abs(index - centeredIndex)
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
                        text = number.toString(),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = if (distance == 0) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 23.sp
                        ),
                        color = if (distance == 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntervalItemHeight)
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
                                        onClick = onTapToType
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .wrapContentHeight(Alignment.CenterVertically)
                    )
                }
            }
        } else {
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntervalPickerHeight)
                    .verticalFadeEdge(topFadeEnd = 0.28f, bottomFadeStart = 0.72f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClick = onTapToType
                    )
            ) {
                Text(
                    text = (clamped - 1).toString(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Medium,
                        fontSize = 23.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntervalItemHeight)
                        .graphicsLayer {
                            alpha = 0.42f
                            scaleX = 0.8f
                            scaleY = 0.8f
                        }
                        .wrapContentHeight(Alignment.CenterVertically)
                )
                Text(
                    text = clamped.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Bold,
                        fontSize = 23.sp
                    ),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntervalItemHeight)
                        .wrapContentHeight(Alignment.CenterVertically)
                )
                Text(
                    text = if (clamped < ABS_MAX) (clamped + 1).toString() else "",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Medium,
                        fontSize = 23.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntervalItemHeight)
                        .graphicsLayer {
                            alpha = 0.42f
                            scaleX = 0.8f
                            scaleY = 0.8f
                        }
                        .wrapContentHeight(Alignment.CenterVertically)
                )
            }
        }
    }
}
