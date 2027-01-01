package com.waketfu.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waketfu.data.AlarmEntity
import com.waketfu.data.EmergencyExitMode
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.domain.MathEquationGenerator
import com.waketfu.ui.components.ClockWheelPicker
import com.waketfu.ui.components.ExpressiveSwitch
import com.waketfu.ui.components.IntervalWheelPicker
import com.waketfu.ui.components.SlidingSegmentedControl
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Sunday-first single-letter labels mapped to ISO DayOfWeek numbers (1=Mon..7=Sun)
private val DAY_LABELS = listOf(7 to "S", 1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S")
private val DAY_PRESETS = listOf(
    "Daily" to setOf(1, 2, 3, 4, 5, 6, 7),
    "Weekdays" to setOf(1, 2, 3, 4, 5),
    "Weekends" to setOf(6, 7)
)
private val START_DATE_FORMAT = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorDialog(
    initialAlarm: AlarmEntity,
    isNew: Boolean,
    qrCodes: List<QrCodeEntity>,
    use24HourFormat: Boolean,
    mathSettings: GlobalMathSettings,
    onSave: (AlarmEntity) -> Unit,
    onDismiss: () -> Unit,
    cardModifier: Modifier = Modifier
) {
    var label by remember { mutableStateOf(initialAlarm.label) }
    var hour by remember { mutableIntStateOf(initialAlarm.hour) }
    var minute by remember { mutableIntStateOf(initialAlarm.minute) }
    var repeatMode by remember { mutableStateOf(initialAlarm.repeatModeEnum()) }
    var selectedDays by remember { mutableStateOf(initialAlarm.daysList().toSet()) }
    var daysTouched by remember { mutableStateOf(!isNew) }
    var intervalDays by remember { mutableIntStateOf(initialAlarm.intervalDays.coerceIn(2, 365)) }
    var showIntervalInputDialog by remember { mutableStateOf(false) }
    var intervalInputDraft by remember { mutableStateOf("") }
    val initialAnchorEpochDay = remember(initialAlarm.anchorEpochDay) {
        initialAlarm.anchorEpochDay ?: LocalDate.now().toEpochDay()
    }
    var anchorEpochDay by remember { mutableStateOf(initialAnchorEpochDay) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var deleteAfterRinging by remember { mutableStateOf(initialAlarm.deleteAfterRinging) }
    var assignedCodeId by remember { mutableStateOf(initialAlarm.assignedCodeId) }
    var emergencyExitMode by remember { mutableStateOf(initialAlarm.emergencyExitEnum()) }
    var snoozeEnabled by remember { mutableStateOf(initialAlarm.snoozeEnabled) }
    var vibrate by remember { mutableStateOf(initialAlarm.vibrate) }
    var qrExpanded by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showTimeInputDialog by remember { mutableStateOf(false) }
    var hourInputDraft by remember { mutableStateOf("") }
    var minuteInputDraft by remember { mutableStateOf("") }
    var periodInputIsPm by remember { mutableStateOf(initialAlarm.hour >= 12) }

    val effectiveSelectedDays = if (isNew && !daysTouched) {
        setOf(AlarmScheduleCalculator.smartDefaultDay(hour, minute, ZonedDateTime.now()))
    } else {
        selectedDays
    }

    val draft = initialAlarm.copy(
        label = label,
        hour = hour,
        minute = minute,
        repeatMode = repeatMode.name,
        daysOfWeekCsv = effectiveSelectedDays.sorted().joinToString(","),
        intervalDays = intervalDays.coerceIn(2, 365),
        anchorEpochDay = anchorEpochDay,
        deleteAfterRinging = deleteAfterRinging,
        assignedCodeId = assignedCodeId,
        emergencyExitMode = emergencyExitMode.name,
        snoozeEnabled = snoozeEnabled,
        vibrate = vibrate
    )

    val canSave = repeatMode != RepeatMode.DAYS || effectiveSelectedDays.isNotEmpty()
    val daysChanged = if (isNew && !daysTouched) {
        false
    } else {
        draft.daysOfWeekCsv != initialAlarm.daysList().joinToString(",")
    }
    val isDirty = remember(draft, initialAlarm, initialAnchorEpochDay, daysChanged) {
        draft.label.trim() != initialAlarm.label.trim() ||
            draft.hour != initialAlarm.hour ||
            draft.minute != initialAlarm.minute ||
            draft.repeatMode != initialAlarm.repeatMode ||
            daysChanged ||
            draft.intervalDays != initialAlarm.intervalDays.coerceIn(2, 365) ||
            draft.anchorEpochDay != initialAnchorEpochDay ||
            draft.deleteAfterRinging != initialAlarm.deleteAfterRinging ||
            draft.assignedCodeId != initialAlarm.assignedCodeId ||
            draft.emergencyExitMode != initialAlarm.emergencyExitMode ||
            draft.snoozeEnabled != initialAlarm.snoozeEnabled ||
            draft.vibrate != initialAlarm.vibrate
    }

    val preview = remember(draft) {
        if (repeatMode == RepeatMode.DAYS && effectiveSelectedDays.isEmpty()) emptyList()
        else AlarmScheduleCalculator.getUpcomingOccurrences(draft, ZonedDateTime.now(), 3)
    }

    fun requestClose() {
        if (isDirty) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    BackHandler(enabled = true) { requestClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { requestClose() },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .then(cardModifier)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { /* consume taps so card clicks do not dismiss */ }
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 600.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    ClockWheelPicker(
                        hour24 = hour,
                        minute = minute,
                        use24HourFormat = use24HourFormat,
                        onTimeChange = { h, m ->
                            hour = h
                            minute = m
                        },
                        onTapToType = {
                            if (use24HourFormat) {
                                hourInputDraft = hour.toString().padStart(2, '0')
                            } else {
                                val h12 = when (val mod = hour % 12) {
                                    0 -> 12
                                    else -> mod
                                }
                                hourInputDraft = h12.toString()
                                periodInputIsPm = hour >= 12
                            }
                            minuteInputDraft = minute.toString().padStart(2, '0')
                            showTimeInputDialog = true
                        }
                    )

                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Label") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Repeat schedule", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        SlidingSegmentedControl(
                            items = listOf(RepeatMode.ONCE, RepeatMode.DAYS, RepeatMode.INTERVAL),
                            selectedItem = repeatMode,
                            label = {
                                when (it) {
                                    RepeatMode.ONCE -> "Once"
                                    RepeatMode.DAYS -> "Days"
                                    RepeatMode.INTERVAL -> "Every X days"
                                }
                            },
                            onSelect = { repeatMode = it }
                        )

                        // Generous min-height keeps Once / Days / Every X days steady without jumping or clipping
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 148.dp)
                                .animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing)),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            AnimatedContent(
                                targetState = repeatMode,
                                transitionSpec = {
                                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                        slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 18 }) togetherWith
                                        fadeOut(tween(150, easing = FastOutSlowInEasing))
                                },
                                label = "repeat_mode_body"
                            ) { mode ->
                                when (mode) {
                                    RepeatMode.ONCE -> {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = preview.firstOrNull()?.let {
                                                    "Rings once on ${AlarmScheduleCalculator.formatShortDate(it)}"
                                                } ?: "Rings once at the next matching time.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Delete after ringing",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                ExpressiveSwitch(
                                                    checked = deleteAfterRinging,
                                                    onCheckedChange = { deleteAfterRinging = it }
                                                )
                                            }
                                        }
                                    }

                                    RepeatMode.DAYS -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                DAY_PRESETS.forEach { (presetLabel, presetDays) ->
                                                    val matches = effectiveSelectedDays == presetDays
                                                    val presetBg by animateColorAsState(
                                                        targetValue = if (matches) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceContainerLow
                                                        },
                                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                                        label = "preset_bg"
                                                    )
                                                    val presetFg by animateColorAsState(
                                                        targetValue = if (matches) {
                                                            MaterialTheme.colorScheme.onPrimary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                                        label = "preset_fg"
                                                    )
                                                    Surface(
                                                        onClick = {
                                                            daysTouched = true
                                                            selectedDays = presetDays
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = presetBg,
                                                        contentColor = presetFg,
                                                        border = if (matches) null else BorderStroke(
                                                            1.dp,
                                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(34.dp)
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.fillMaxSize()
                                                        ) {
                                                            Text(
                                                                text = presetLabel,
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = if (matches) FontWeight.Bold else FontWeight.Medium,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                DAY_LABELS.forEach { (dayNum, labelText) ->
                                                    val active = dayNum in effectiveSelectedDays
                                                    val dayBg by animateColorAsState(
                                                        targetValue = if (active) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            Color.Transparent
                                                        },
                                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                                        label = "day_bg"
                                                    )
                                                    val dayFg by animateColorAsState(
                                                        targetValue = if (active) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                                        label = "day_fg"
                                                    )
                                                    val dayBorder by animateColorAsState(
                                                        targetValue = if (active) {
                                                            Color.Transparent
                                                        } else {
                                                            MaterialTheme.colorScheme.outlineVariant
                                                        },
                                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                                        label = "day_border"
                                                    )
                                                    Surface(
                                                        onClick = {
                                                            val base = effectiveSelectedDays
                                                            daysTouched = true
                                                            selectedDays = if (active) base - dayNum else base + dayNum
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = dayBg,
                                                        contentColor = dayFg,
                                                        border = BorderStroke(1.dp, dayBorder),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(40.dp)
                                                    ) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier.fillMaxSize()
                                                        ) {
                                                            Text(
                                                                text = labelText,
                                                                style = MaterialTheme.typography.labelLarge,
                                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (effectiveSelectedDays.isEmpty()) {
                                                Text(
                                                    "Pick at least one weekday.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            } else if (preview.isNotEmpty()) {
                                                Text(
                                                    text = "Next: " + preview.joinToString(" · ") {
                                                        AlarmScheduleCalculator.formatShortDate(it)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }

                                    RepeatMode.INTERVAL -> {
                                        val anchorDate = LocalDate.ofEpochDay(anchorEpochDay)
                                        val anchorLabel = anchorDate.format(START_DATE_FORMAT)
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Text(
                                                    text = "Every",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                IntervalWheelPicker(
                                                    value = intervalDays,
                                                    onValueChange = { intervalDays = it },
                                                    onTapToType = {
                                                        intervalInputDraft = intervalDays.toString()
                                                        showIntervalInputDialog = true
                                                    }
                                                )
                                                Spacer(Modifier.width(12.dp))
                                                Text(
                                                    text = "days",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Start date",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = anchorLabel,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .clickable { showStartDatePicker = true }
                                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                                    )
                                                    IconButton(onClick = { showStartDatePicker = true }) {
                                                        Icon(
                                                            Icons.Default.CalendarMonth,
                                                            contentDescription = "Choose start date",
                                                            tint = MaterialTheme.colorScheme.primary
                                                        )
                                                    }
                                                }
                                            }
                                            if (preview.isNotEmpty()) {
                                                Text(
                                                    text = "Next: " + preview.joinToString(" · ") {
                                                        AlarmScheduleCalculator.formatShortDate(it)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("QR code to stop alarm", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        val selectedLabel = assignedCodeId?.let { id -> qrCodes.find { it.id == id }?.name } ?: "Any scannable QR code"
                        ExposedDropdownMenuBox(
                            expanded = qrExpanded,
                            onExpandedChange = { qrExpanded = !qrExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedLabel,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = qrExpanded) },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = qrExpanded,
                                onDismissRequest = { qrExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Any scannable QR code") },
                                    onClick = {
                                        assignedCodeId = null
                                        qrExpanded = false
                                    }
                                )
                                qrCodes.forEach { code ->
                                    DropdownMenuItem(
                                        text = { Text(code.name) },
                                        onClick = {
                                            assignedCodeId = code.id
                                            qrExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Emergency exit", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        SlidingSegmentedControl(
                            items = EmergencyExitMode.entries,
                            selectedItem = emergencyExitMode,
                            label = { it.label },
                            onSelect = { emergencyExitMode = it },
                            indicatorColor = {
                                if (it == EmergencyExitMode.NONE) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.primary
                            },
                            activeContentColor = {
                                if (it == EmergencyExitMode.NONE) MaterialTheme.colorScheme.onTertiary
                                else MaterialTheme.colorScheme.onPrimary
                            }
                        )
                        if (emergencyExitMode == EmergencyExitMode.NONE) {
                            Text(
                                text = "QR scan only — no emergency exit icon appears while ringing.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            val iconInlineId = "calc_icon"
                            val hintText = buildAnnotatedString {
                                append("Small ")
                                appendInlineContent(iconInlineId, "[calculator]")
                                append(" icon appears at a random spot (${mathSettings.problemCount} equations: ${MathEquationGenerator.formatOperatorSymbols(mathSettings)}).")
                            }
                            val inlineContent = mapOf(
                                iconInlineId to InlineTextContent(
                                    placeholder = Placeholder(
                                        width = 15.sp,
                                        height = 15.sp,
                                        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Calculate,
                                        contentDescription = "Emergency exit icon",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            )
                            Text(
                                text = hintText,
                                inlineContent = inlineContent,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Allow snooze (${initialAlarm.snoozeMinutes} min)", fontWeight = FontWeight.Medium)
                        ExpressiveSwitch(checked = snoozeEnabled, onCheckedChange = { snoozeEnabled = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vibrate while ringing", fontWeight = FontWeight.Medium)
                        ExpressiveSwitch(checked = vibrate, onCheckedChange = { vibrate = it })
                    }

                    Spacer(Modifier.height(4.dp))
                }
            }

            // Bottom-right circular checkmark Save FAB
            FloatingActionButton(
                onClick = { if (canSave) onSave(draft) },
                shape = CircleShape,
                containerColor = if (canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (canSave) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = if (isNew) "Save new alarm" else "Save alarm")
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Save changes?")
                    IconButton(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Keep editing",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            },
            text = { Text("You have unsaved changes to this alarm.") },
            confirmButton = {
                Button(
                    enabled = canSave,
                    onClick = {
                        showDiscardDialog = false
                        onSave(draft)
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    }
                ) { Text("Discard") }
            }
        )
    }

    if (showStartDatePicker) {
        val initialUtcMillis = LocalDate.ofEpochDay(anchorEpochDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { millis ->
                        anchorEpochDay = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                            .toEpochDay()
                    }
                    showStartDatePicker = false
                }) {
                    Text("Set date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showIntervalInputDialog) {
        val parsed = intervalInputDraft.toIntOrNull()
        val isValid = parsed != null && parsed in 2..365
        AlertDialog(
            onDismissRequest = { showIntervalInputDialog = false },
            title = { Text("Repeat interval") },
            text = {
                OutlinedTextField(
                    value = intervalInputDraft,
                    onValueChange = { raw ->
                        if (raw.isEmpty() || (raw.length <= 3 && raw.all(Char::isDigit))) {
                            intervalInputDraft = raw
                        }
                    },
                    label = { Text("Days (2–365)") },
                    singleLine = true,
                    isError = intervalInputDraft.isNotEmpty() && !isValid,
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    ),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (isValid && parsed != null) {
                                intervalDays = parsed
                                showIntervalInputDialog = false
                            }
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = isValid,
                    onClick = {
                        if (parsed != null) {
                            intervalDays = parsed.coerceIn(2, 365)
                        }
                        showIntervalInputDialog = false
                    }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showIntervalInputDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showTimeInputDialog) {
        val parsedHour = hourInputDraft.toIntOrNull()
        val parsedMinute = minuteInputDraft.toIntOrNull()
        val validHour = if (use24HourFormat) {
            parsedHour != null && parsedHour in 0..23
        } else {
            parsedHour != null && parsedHour in 1..12
        }
        val validMinute = parsedMinute != null && parsedMinute in 0..59
        val isTimeValid = validHour && validMinute

        fun applyTypedTime() {
            if (!isTimeValid || parsedHour == null || parsedMinute == null) return
            val nextHour24 = if (use24HourFormat) {
                parsedHour
            } else {
                when {
                    !periodInputIsPm && parsedHour == 12 -> 0
                    !periodInputIsPm -> parsedHour
                    parsedHour == 12 -> 12
                    else -> parsedHour + 12
                }
            }
            hour = nextHour24
            minute = parsedMinute
            showTimeInputDialog = false
        }

        AlertDialog(
            onDismissRequest = { showTimeInputDialog = false },
            title = { Text("Enter time") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = hourInputDraft,
                            onValueChange = { raw ->
                                if (raw.isEmpty() || (raw.length <= 2 && raw.all(Char::isDigit))) {
                                    hourInputDraft = raw
                                }
                            },
                            label = { Text(if (use24HourFormat) "Hour (0–23)" else "Hour (1–12)") },
                            singleLine = true,
                            isError = hourInputDraft.isNotEmpty() && !validHour,
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                fontFeatureSettings = "tnum"
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = minuteInputDraft,
                            onValueChange = { raw ->
                                if (raw.isEmpty() || (raw.length <= 2 && raw.all(Char::isDigit))) {
                                    minuteInputDraft = raw
                                }
                            },
                            label = { Text("Min (0–59)") },
                            singleLine = true,
                            isError = minuteInputDraft.isNotEmpty() && !validMinute,
                            textStyle = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                fontFeatureSettings = "tnum"
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { applyTypedTime() }),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (!use24HourFormat) {
                        SlidingSegmentedControl(
                            items = listOf(false, true),
                            selectedItem = periodInputIsPm,
                            label = { if (it) "PM" else "AM" },
                            onSelect = { periodInputIsPm = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = isTimeValid,
                    onClick = { applyTypedTime() }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showTimeInputDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
