package com.waketfu.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.waketfu.data.AlarmEntity
import com.waketfu.data.EmergencyExitMode
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.domain.MathEquationGenerator
import com.waketfu.ui.components.ClockWheelPicker
import com.waketfu.ui.components.SlidingSegmentedControl
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_LABELS = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "Su")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmEditorDialog(
    initialAlarm: AlarmEntity,
    isNew: Boolean,
    qrCodes: List<QrCodeEntity>,
    use24HourFormat: Boolean,
    mathSettings: GlobalMathSettings,
    onSave: (AlarmEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf(initialAlarm.label) }
    var hour by remember { mutableIntStateOf(initialAlarm.hour) }
    var minute by remember { mutableIntStateOf(initialAlarm.minute) }
    var repeatMode by remember { mutableStateOf(initialAlarm.repeatModeEnum()) }
    var selectedDays by remember { mutableStateOf(initialAlarm.daysList().toSet()) }
    var intervalDays by remember { mutableIntStateOf(initialAlarm.intervalDays.coerceIn(2, 365)) }
    var intervalText by remember { mutableStateOf(intervalDays.toString()) }
    val initialAnchorEpochDay = remember(initialAlarm.anchorEpochDay) {
        initialAlarm.anchorEpochDay ?: LocalDate.now().toEpochDay()
    }
    var anchorEpochDay by remember { mutableStateOf(initialAnchorEpochDay) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var assignedCodeId by remember { mutableStateOf(initialAlarm.assignedCodeId) }
    var emergencyExitMode by remember { mutableStateOf(initialAlarm.emergencyExitEnum()) }
    var snoozeEnabled by remember { mutableStateOf(initialAlarm.snoozeEnabled) }
    var vibrate by remember { mutableStateOf(initialAlarm.vibrate) }
    var qrExpanded by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val resolvedIntervalDays = intervalText.toIntOrNull()?.coerceIn(2, 365) ?: intervalDays

    val draft = initialAlarm.copy(
        label = label,
        hour = hour,
        minute = minute,
        repeatMode = repeatMode.name,
        daysOfWeekCsv = selectedDays.sorted().joinToString(","),
        intervalDays = resolvedIntervalDays,
        anchorEpochDay = anchorEpochDay,
        assignedCodeId = assignedCodeId,
        emergencyExitMode = emergencyExitMode.name,
        snoozeEnabled = snoozeEnabled,
        vibrate = vibrate
    )

    val canSave = repeatMode != RepeatMode.DAYS || selectedDays.isNotEmpty()
    val isDirty = remember(draft, initialAlarm, initialAnchorEpochDay) {
        draft.label.trim() != initialAlarm.label.trim() ||
            draft.hour != initialAlarm.hour ||
            draft.minute != initialAlarm.minute ||
            draft.repeatMode != initialAlarm.repeatMode ||
            draft.daysOfWeekCsv != initialAlarm.daysList().joinToString(",") ||
            draft.intervalDays != initialAlarm.intervalDays.coerceIn(2, 365) ||
            draft.anchorEpochDay != initialAnchorEpochDay ||
            draft.assignedCodeId != initialAlarm.assignedCodeId ||
            draft.emergencyExitMode != initialAlarm.emergencyExitMode ||
            draft.snoozeEnabled != initialAlarm.snoozeEnabled ||
            draft.vibrate != initialAlarm.vibrate
    }

    val preview = remember(draft) {
        if (repeatMode == RepeatMode.DAYS && selectedDays.isEmpty()) emptyList()
        else AlarmScheduleCalculator.getUpcomingOccurrences(draft, ZonedDateTime.now(), 3)
    }

    fun requestClose() {
        if (isDirty) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = true
        )
    ) {
        BackHandler(enabled = true) { requestClose() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .navigationBarsPadding()
                .imePadding()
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

                        // Generous min-height keeps Once / Days / Every X days + Start date steady without clipping
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 104.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            AnimatedContent(
                                targetState = repeatMode,
                                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                                label = "repeat_mode_body"
                            ) { mode ->
                                when (mode) {
                                    RepeatMode.ONCE -> {
                                        Text(
                                            text = preview.firstOrNull()?.let {
                                                "Rings once on ${AlarmScheduleCalculator.formatShortDate(it)}"
                                            } ?: "Rings once at the next matching time.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    RepeatMode.DAYS -> {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                DAY_LABELS.forEach { (dayNum, labelText) ->
                                                    val active = dayNum in selectedDays
                                                    Surface(
                                                        onClick = {
                                                            selectedDays = if (active) selectedDays - dayNum else selectedDays + dayNum
                                                        },
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = if (active) {
                                                            MaterialTheme.colorScheme.primaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                                        },
                                                        contentColor = if (active) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        border = if (active) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(42.dp)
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
                                            if (selectedDays.isEmpty()) {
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
                                        val today = LocalDate.now()
                                        val anchorLabel = when (anchorDate) {
                                            today -> "Today"
                                            today.minusDays(1) -> "Yesterday"
                                            today.plusDays(1) -> "Tomorrow"
                                            else -> anchorDate.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        val base = intervalText.toIntOrNull()?.coerceIn(2, 365) ?: intervalDays
                                                        val next = (base - 1).coerceAtLeast(2)
                                                        intervalDays = next
                                                        intervalText = next.toString()
                                                    }
                                                ) {
                                                    Text("−")
                                                }
                                                Text(
                                                    text = "Every",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                OutlinedTextField(
                                                    value = intervalText,
                                                    onValueChange = { raw ->
                                                        if (raw.isEmpty() || (raw.length <= 3 && raw.all(Char::isDigit))) {
                                                            intervalText = raw
                                                            val parsed = raw.toIntOrNull()
                                                            if (parsed != null && parsed in 2..365) {
                                                                intervalDays = parsed
                                                            }
                                                        }
                                                    },
                                                    singleLine = true,
                                                    textStyle = MaterialTheme.typography.titleMedium.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        textAlign = TextAlign.Center
                                                    ),
                                                    keyboardOptions = KeyboardOptions(
                                                        keyboardType = KeyboardType.Number,
                                                        imeAction = ImeAction.Done
                                                    ),
                                                    keyboardActions = KeyboardActions(
                                                        onDone = {
                                                            val clamped = intervalText.toIntOrNull()?.coerceIn(2, 365) ?: intervalDays
                                                            intervalDays = clamped
                                                            intervalText = clamped.toString()
                                                        }
                                                    ),
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .width(72.dp)
                                                        .onFocusChanged { state ->
                                                            if (!state.isFocused) {
                                                                val clamped = intervalText.toIntOrNull()?.coerceIn(2, 365) ?: intervalDays
                                                                intervalDays = clamped
                                                                intervalText = clamped.toString()
                                                            }
                                                        }
                                                )
                                                Text(
                                                    text = "days",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                OutlinedButton(
                                                    onClick = {
                                                        val base = intervalText.toIntOrNull()?.coerceIn(2, 365) ?: intervalDays
                                                        val next = (base + 1).coerceAtMost(365)
                                                        intervalDays = next
                                                        intervalText = next.toString()
                                                    }
                                                ) {
                                                    Text("+")
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Start date",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                OutlinedButton(
                                                    onClick = { showStartDatePicker = true },
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.CalendarMonth,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(Modifier.size(6.dp))
                                                    Text(anchorLabel, style = MaterialTheme.typography.labelLarge)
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
                        Switch(checked = snoozeEnabled, onCheckedChange = { snoozeEnabled = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vibrate while ringing", fontWeight = FontWeight.Medium)
                        Switch(checked = vibrate, onCheckedChange = { vibrate = it })
                    }

                    Spacer(Modifier.height(4.dp))
                }
            }

            // Bottom-left circular X cancel button
            SmallFloatingActionButton(
                onClick = { requestClose() },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = "Cancel")
            }

            // Bottom-right circular checkmark Save FAB
            FloatingActionButton(
                onClick = { if (canSave) onSave(draft) },
                shape = CircleShape,
                containerColor = if (canSave) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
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
            title = { Text("Save changes?") },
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showDiscardDialog = false }) { Text("Keep editing") }
                    TextButton(
                        onClick = {
                            showDiscardDialog = false
                            onDismiss()
                        }
                    ) { Text("Discard") }
                }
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
}
