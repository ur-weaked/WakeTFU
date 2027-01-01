package com.waketfu.ui.screens

import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waketfu.R
import com.waketfu.alarm.AlarmService
import com.waketfu.data.AlarmEntity
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.ui.components.ExpressiveSwitch
import com.waketfu.ui.components.LeadingCircleBadge
import com.waketfu.ui.components.LockGateDialog
import com.waketfu.ui.components.groupedItemShape
import com.waketfu.ui.components.horizontalLeftFadeEdge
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
    activeSnoozes: Map<Long, Long> = emptyMap(),
    activeSession: AlarmService.PauseSnapshot = AlarmService.PauseSnapshot(),
    alarmsLoaded: Boolean = true,
    showHoldHintOnce: Boolean = false,
    onHoldHintShown: () -> Unit = {},
    onNewAlarm: () -> Unit,
    onEditAlarm: (AlarmEntity) -> Unit,
    onToggleAlarm: (AlarmEntity, Boolean) -> Unit,
    onSkipNext: (AlarmEntity) -> Unit,
    onDuplicateAlarm: (AlarmEntity) -> Unit,
    onDeleteAlarm: (AlarmEntity) -> Unit,
    onOpenActiveAlarm: (alarmId: Long, isSnooze: Boolean, isTest: Boolean) -> Unit = { _, _, _ -> },
    onCancelSnoozeAndOpen: (AlarmEntity) -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    var wallNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var elapsedNowMillis by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            wallNowMillis = System.currentTimeMillis()
            elapsedNowMillis = SystemClock.elapsedRealtime()
            delay(15_000L)
        }
    }

    val hasLiveCountdown = activeSnoozes.values.any { it > wallNowMillis } ||
        (activeSession.hasActiveSession && activeSession.isPaused)
    LaunchedEffect(hasLiveCountdown) {
        if (!hasLiveCountdown) return@LaunchedEffect
        while (true) {
            wallNowMillis = System.currentTimeMillis()
            elapsedNowMillis = SystemClock.elapsedRealtime()
            delay(500L)
        }
    }

    var menuAlarm by remember { mutableStateOf<AlarmEntity?>(null) }
    var confirmingDelete by remember { mutableStateOf(false) }
    var lockedAction by remember { mutableStateOf<PendingLockedAction?>(null) }
    var playingHoldHint by remember { mutableStateOf(false) }
    LaunchedEffect(showHoldHintOnce) {
        if (showHoldHintOnce && !playingHoldHint) {
            playingHoldHint = true
        }
    }
    val activeHoldHint = playingHoldHint || showHoldHintOnce

    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val activeCardColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val inactiveCardColor = MaterialTheme.colorScheme.surfaceContainerLow
    val sheetBgColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow
    val sheetRowColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLowest
    val sheetPillBg = MaterialTheme.colorScheme.primaryContainer
    val sheetPillText = MaterialTheme.colorScheme.onPrimaryContainer
    val sheetBadgeBg = MaterialTheme.colorScheme.primaryContainer
    val sheetBadgeIcon = MaterialTheme.colorScheme.onPrimaryContainer

    val nextEntry = remember(alarms, now) {
        AlarmScheduleCalculator.getNextAlarmAcrossAll(alarms, now)
    }

    fun codeLabel(id: Long?): String =
        if (id == null) "Any" else qrCodes.find { it.id == id }?.name ?: "Any"

    fun activeSnoozeUntil(alarmId: Long): Long? {
        val until = activeSnoozes[alarmId] ?: return null
        return until.takeIf { it > wallNowMillis }
    }

    fun isSessionActiveFor(alarmId: Long): Boolean =
        activeSession.hasActiveSession && activeSession.alarmId > 0L && activeSession.alarmId == alarmId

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
                    containerColor = if (isDark) MaterialTheme.colorScheme.primaryContainer else Color(0xFFBDD2FF),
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
                Spacer(Modifier.width(12.dp))
                val activeCountText = "• ${alarms.count { it.enabled }}/${alarms.size} active"
                when {
                    !alarmsLoaded -> Spacer(Modifier.weight(1f))
                    alarms.isEmpty() -> Text(
                        text = "0 alarms",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    activeHoldHint -> AlarmsHeaderHintMarquee(
                        hintText = "• hold an alarm for options",
                        activeCountText = activeCountText,
                        onFinished = {
                            playingHoldHint = false
                            onHoldHintShown()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    else -> Text(
                        text = activeCountText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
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
            val snoozeUntil = activeSnoozeUntil(alarm.id)
            val sessionActive = isSessionActiveFor(alarm.id)
            val sessionPaused = sessionActive && activeSession.isPaused &&
                activeSession.pauseEndsAtElapsedMillis > elapsedNowMillis
            val isLockedActive = sessionActive || snoozeUntil != null
            val upcomingLocked = !isLockedActive && AlarmScheduleCalculator.isWithinLockWindow(alarm, now, 60L)

            val cardModifier = if (isLockedActive) {
                Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .clickable {
                        if (sessionActive) {
                            onOpenActiveAlarm(alarm.id, activeSession.isSnooze, activeSession.isTest)
                        } else {
                            onCancelSnoozeAndOpen(alarm)
                        }
                    }
            } else {
                Modifier
                    .fillMaxWidth()
                    .animateItem()
                    .combinedClickable(
                        onClick = { runGuarded(alarm, "edit") { onEditAlarm(alarm) } },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuAlarm = alarm
                        }
                    )
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = if (alarm.enabled && !isLockedActive) activeCardColor else inactiveCardColor,
                modifier = cardModifier
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (isLockedActive) 0.28f else 1f)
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
                                if (nextDate != null && !isLockedActive) {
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
                                if (upcomingLocked) {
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
                            enabled = !isLockedActive,
                            onCheckedChange = { enabled ->
                                if (isLockedActive) return@ExpressiveSwitch
                                if (!enabled) {
                                    runGuarded(alarm, "turn off") { onToggleAlarm(alarm, false) }
                                } else {
                                    onToggleAlarm(alarm, true)
                                }
                            }
                        )
                    }

                    if (isLockedActive) {
                        val statusText = when {
                            sessionPaused -> {
                                val remainingSec = ((activeSession.pauseEndsAtElapsedMillis - elapsedNowMillis + 999L) / 1000L)
                                    .toInt()
                                    .coerceAtLeast(0)
                                "Paused · ${formatCardTimer(remainingSec)}"
                            }
                            sessionActive -> "Ringing now"
                            else -> {
                                val remainingSec = (((snoozeUntil ?: wallNowMillis) - wallNowMillis + 999L) / 1000L)
                                    .toInt()
                                    .coerceAtLeast(0)
                                "Snoozed · ${formatCardTimer(remainingSec)}"
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
                            modifier = Modifier.matchParentSize()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                LeadingCircleBadge(
                                    icon = Icons.Default.Lock,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    size = 40.dp,
                                    iconSize = 18.dp
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Tap to stop now",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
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

@Composable
private fun AlarmsHeaderHintMarquee(
    hintText: String,
    activeCountText: String,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val gapPx = remember(density) { with(density) { 28.dp.toPx() } }

    var viewportWidthPx by remember { mutableIntStateOf(0) }
    var hintWidthPx by remember { mutableIntStateOf(0) }
    var activeWidthPx by remember { mutableIntStateOf(0) }
    var started by remember { mutableStateOf(false) }

    val hintTx = remember { Animatable(0f) }
    val preDelayActiveAlpha = remember { Animatable(1f) }
    var marqueePhaseStarted by remember { mutableStateOf(false) }
    val ready = viewportWidthPx > 0 && hintWidthPx > 0 && activeWidthPx > 0

    LaunchedEffect(ready) {
        if (!ready || started) return@LaunchedEffect
        started = true
        hintTx.snapTo(hintWidthPx.toFloat())
        delay(1_500L)
        preDelayActiveAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
        )
        marqueePhaseStarted = true
        preDelayActiveAlpha.snapTo(1f)
        hintTx.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing)
        )
        delay(4_000L)
        hintTx.animateTo(
            targetValue = -viewportWidthPx.toFloat(),
            animationSpec = tween(durationMillis = 1_150, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    val currentHintTx = hintTx.value
    val activeTx = if (marqueePhaseStarted) {
        maxOf(0f, currentHintTx + gapPx + activeWidthPx.toFloat())
    } else {
        0f
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .horizontalLeftFadeEdge(14.dp)
            .onSizeChanged { viewportWidthPx = it.width },
        contentAlignment = Alignment.CenterEnd
    ) {
        Text(
            text = hintText,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(unbounded = true, align = Alignment.End)
                .onSizeChanged { hintWidthPx = it.width }
                .alpha(if (marqueePhaseStarted) 1f else 0f)
                .graphicsLayer { translationX = currentHintTx }
        )
        Text(
            text = activeCountText,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .wrapContentWidth(unbounded = true, align = Alignment.End)
                .onSizeChanged { activeWidthPx = it.width }
                .alpha(if (marqueePhaseStarted) 1f else preDelayActiveAlpha.value)
                .graphicsLayer { translationX = activeTx }
        )
    }
}

private fun formatCardTimer(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) {
        "$h:${m.toString().padStart(2, '0')}:${sec.toString().padStart(2, '0')}"
    } else {
        "$m:${sec.toString().padStart(2, '0')}"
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
