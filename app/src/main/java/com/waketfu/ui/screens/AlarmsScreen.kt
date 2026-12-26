package com.waketfu.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waketfu.R
import com.waketfu.data.AlarmEntity
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.ui.components.ExpressiveSwitch
import com.waketfu.ui.components.LeadingCircleBadge
import com.waketfu.ui.components.LockGateDialog
import com.waketfu.ui.components.groupedItemShape
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.util.Locale

private data class PendingLockedAction(
    val alarm: AlarmEntity,
    val label: String,
    val action: () -> Unit
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AlarmsScreen(
    alarms: List<AlarmEntity>,
    qrCodes: List<QrCodeEntity>,
    mathSettings: GlobalMathSettings,
    use24HourFormat: Boolean,
    showHoldHintOnce: Boolean = false,
    onHoldHintShown: () -> Unit = {},
    onNewAlarm: () -> Unit,
    onEditAlarm: (AlarmEntity) -> Unit,
    onToggleAlarm: (AlarmEntity, Boolean) -> Unit,
    onSkipNext: (AlarmEntity) -> Unit,
    onDuplicateAlarm: (AlarmEntity) -> Unit,
    onDeleteAlarm: (AlarmEntity) -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(15_000L)
        }
    }

    var menuAlarm by remember { mutableStateOf<AlarmEntity?>(null) }
    var confirmingDelete by remember { mutableStateOf(false) }
    var lockedAction by remember { mutableStateOf<PendingLockedAction?>(null) }

    var showingHoldHint by remember { mutableStateOf(false) }
    LaunchedEffect(showHoldHintOnce) {
        if (showHoldHintOnce) {
            delay(150L)
            showingHoldHint = true
            delay(4_000L)
            showingHoldHint = false
            onHoldHintShown()
        }
    }

    val activeCardColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val inactiveCardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val sheetBgColor = MaterialTheme.colorScheme.surfaceContainerLow
    val sheetRowColor = MaterialTheme.colorScheme.surfaceContainerLowest
    val sheetPillBg = MaterialTheme.colorScheme.primaryContainer
    val sheetPillText = MaterialTheme.colorScheme.onPrimaryContainer
    val sheetBadgeBg = MaterialTheme.colorScheme.primaryContainer
    val sheetBadgeIcon = MaterialTheme.colorScheme.onPrimaryContainer

    val nextEntry = remember(alarms, now) {
        AlarmScheduleCalculator.getNextAlarmAcrossAll(alarms, now)
    }

    fun codeLabel(id: Long?): String =
        if (id == null) "Any" else qrCodes.find { it.id == id }?.name ?: "Any"

    fun runGuarded(alarm: AlarmEntity, actionLabel: String, execute: () -> Unit) {
        if (AlarmScheduleCalculator.isWithinLockWindow(alarm, now, 60L)) {
            lockedAction = PendingLockedAction(alarm, actionLabel, execute)
        } else {
            execute()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (nextEntry != null) {
                        val (nextAlarm, nextDate) = nextEntry
                        val rel = AlarmScheduleCalculator.formatRelativeDate(nextDate, now)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "Next alarm · $rel",
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    if (rel == "Today" || rel == "Tomorrow") {
                                        Text(
                                            text = AlarmScheduleCalculator.formatShortDate(nextDate),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Icon(
                                    painter = painterResource(R.drawable.ic_alarm_emblem),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                    modifier = Modifier.size(48.dp)
                                )
                            }
                            val (t, p) = formatClock(nextAlarm.hour, nextAlarm.minute, use24HourFormat)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = t,
                                    fontSize = 56.sp,
                                    lineHeight = 56.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum")
                                )
                                if (p.isNotEmpty()) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = p,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${nextAlarm.label.ifBlank { "Alarm" }} · in ${AlarmScheduleCalculator.formatCountdown(nextDate, now)}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${AlarmScheduleCalculator.formatScheduleSummary(nextAlarm)} · QR Code: ${codeLabel(nextAlarm.assignedCodeId)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No active alarms",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                painter = painterResource(R.drawable.ic_alarm_emblem),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        Text(
                            text = "Create an alarm paired with a QR code to wake up.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                        )
                    }

                    Button(
                        onClick = onNewAlarm,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("New alarm")
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, start = 4.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "Your alarms",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Box(
                    modifier = Modifier.clipToBounds(),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    val headerHintText = when {
                        alarms.isEmpty() -> "0 alarms"
                        showingHoldHint -> "• hold cards for options"
                        else -> "• ${alarms.count { it.enabled }}/${alarms.size} active"
                    }
                    AnimatedContent(
                        targetState = headerHintText,
                        transitionSpec = {
                            (slideInHorizontally(tween(380)) { it } + fadeIn(tween(240))) togetherWith
                                (slideOutHorizontally(tween(380)) { -it } + fadeOut(tween(200)))
                        },
                        label = "alarms_header_hint"
                    ) { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (alarms.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("No alarms scheduled yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Tap New alarm to add your first QR wake-up alarm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        items(alarms, key = { it.id }) { alarm ->
            val (timeText, periodText) = formatClock(alarm.hour, alarm.minute, use24HourFormat)
            val nextDate = AlarmScheduleCalculator.getNextOccurrence(alarm, now)
            val locked = AlarmScheduleCalculator.isWithinLockWindow(alarm, now, 60L)

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (alarm.enabled) activeCardColor else inactiveCardColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .combinedClickable(
                        onClick = { runGuarded(alarm, "edit") { onEditAlarm(alarm) } },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuAlarm = alarm
                        }
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = timeText,
                                fontSize = 36.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (alarm.enabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                },
                                style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum")
                            )
                            if (periodText.isNotEmpty()) {
                                Text(
                                    text = periodText,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            if (alarm.label.isNotBlank()) {
                                Text(
                                    text = alarm.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(bottom = 5.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = AlarmScheduleCalculator.formatScheduleSummary(alarm),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (alarm.enabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (nextDate != null) {
                                Text(
                                    text = "·",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${AlarmScheduleCalculator.formatRelativeDate(nextDate, now)} (${AlarmScheduleCalculator.formatCountdown(nextDate, now)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (locked) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Locked (rings within 1 hour)",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }

                    ExpressiveSwitch(
                        checked = alarm.enabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                runGuarded(alarm, "turn off") { onToggleAlarm(alarm, false) }
                            } else {
                                onToggleAlarm(alarm, true)
                            }
                        }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(88.dp)) }
    }

    // Long-press action menu dialog
    menuAlarm?.let { target ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val canSkip = target.enabled && target.repeatModeEnum() != RepeatMode.ONCE
        val itemCount = (if (canSkip) 1 else 0) + 2
        val (t, p) = formatClock(target.hour, target.minute, use24HourFormat)
        val titleText = "$t${if (p.isNotEmpty()) " $p" else ""}${if (target.label.isNotBlank()) " · ${target.label}" else ""}"

        ModalBottomSheet(
            onDismissRequest = {
                menuAlarm = null
                confirmingDelete = false
            },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = sheetBgColor,
            dragHandle = { BottomSheetDefaults.DragHandle() }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (confirmingDelete) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        sheetPillBg
                    }
                ) {
                    Text(
                        text = if (confirmingDelete) "Delete alarm?" else titleText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (confirmingDelete) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            sheetPillText
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }

                AnimatedContent(
                    targetState = confirmingDelete,
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                    label = "sheet_content"
                ) { isDeleting ->
                    if (!isDeleting) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            var idx = 0
                            if (canSkip) {
                                val rowShape = groupedItemShape(idx++, itemCount, outerRadius = 22.dp, innerRadius = 6.dp)
                                Surface(
                                    shape = rowShape,
                                    color = sheetRowColor,
                                    onClick = {
                                        menuAlarm = null
                                        confirmingDelete = false
                                        runGuarded(target, if (target.skipEpochDay != null) "undo skip on" else "skip") {
                                            onSkipNext(target)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 22.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        LeadingCircleBadge(
                                            icon = Icons.Default.SkipNext,
                                            containerColor = sheetBadgeBg,
                                            contentColor = sheetBadgeIcon,
                                            size = 38.dp,
                                            iconSize = 18.dp
                                        )
                                        Text(
                                            text = if (target.skipEpochDay != null) "Undo skip next alarm" else "Skip next alarm",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            val copyShape = groupedItemShape(idx++, itemCount, outerRadius = 22.dp, innerRadius = 6.dp)
                            Surface(
                                shape = copyShape,
                                color = sheetRowColor,
                                onClick = {
                                    menuAlarm = null
                                    confirmingDelete = false
                                    onDuplicateAlarm(target)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 22.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LeadingCircleBadge(
                                        icon = Icons.Default.ContentCopy,
                                        containerColor = sheetBadgeBg,
                                        contentColor = sheetBadgeIcon,
                                        size = 38.dp,
                                        iconSize = 18.dp
                                    )
                                    Text(
                                        text = "Copy alarm",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            val deleteShape = groupedItemShape(idx, itemCount, outerRadius = 22.dp, innerRadius = 6.dp)
                            Surface(
                                shape = deleteShape,
                                color = sheetRowColor,
                                onClick = { confirmingDelete = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 22.dp, end = 18.dp, top = 14.dp, bottom = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.Start),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    LeadingCircleBadge(
                                        icon = Icons.Default.Delete,
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                        size = 38.dp,
                                        iconSize = 18.dp
                                    )
                                    Text(
                                        text = "Delete alarm",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    } else {
                        // Inline delete confirmation inside the bottom sheet (no Undo snackbar)
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = sheetRowColor,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    text = "Remove $titleText permanently? This can't be undone.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    TextButton(
                                        onClick = { confirmingDelete = false },
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) {
                                        Text("Cancel")
                                    }
                                    Button(
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        ),
                                        onClick = {
                                            menuAlarm = null
                                            confirmingDelete = false
                                            runGuarded(target, "delete") { onDeleteAlarm(target) }
                                        },
                                        modifier = Modifier.weight(1f).height(46.dp)
                                    ) {
                                        Text("Delete")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 1-hour lock gate requiring QR scan or emergency exit
    lockedAction?.let { pending ->
        val assigned = pending.alarm.assignedCodeId?.let { id -> qrCodes.find { it.id == id } }
        LockGateDialog(
            alarm = pending.alarm,
            actionLabel = pending.label,
            assignedCode = assigned,
            mathSettings = mathSettings,
            onVerified = {
                val run = pending.action
                lockedAction = null
                run()
            },
            onDismiss = { lockedAction = null }
        )
    }
}

fun formatClock(hour24: Int, minute: Int, use24Hour: Boolean): Pair<String, String> {
    val mm = minute.toString().padStart(2, '0')
    if (use24Hour) {
        return "${hour24.toString().padStart(2, '0')}:$mm" to ""
    }
    val period = if (hour24 >= 12) "PM" else "AM"
    val h12 = when (val mod = hour24 % 12) {
        0 -> 12
        else -> mod
    }
    return String.format(Locale.getDefault(), "%d:%s", h12, mm) to period
}
