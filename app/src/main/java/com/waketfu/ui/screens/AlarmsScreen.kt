package com.waketfu.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.waketfu.data.AlarmEntity
import com.waketfu.data.GlobalMathSettings
import com.waketfu.data.QrCodeEntity
import com.waketfu.data.RepeatMode
import com.waketfu.domain.AlarmScheduleCalculator
import com.waketfu.domain.MathEquationGenerator
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmsScreen(
    alarms: List<AlarmEntity>,
    qrCodes: List<QrCodeEntity>,
    mathSettings: GlobalMathSettings,
    use24HourFormat: Boolean,
    onNewAlarm: () -> Unit,
    onEditAlarm: (AlarmEntity) -> Unit,
    onToggleAlarm: (AlarmEntity, Boolean) -> Unit,
    onSkipNext: (AlarmEntity) -> Unit,
    onDuplicateAlarm: (AlarmEntity) -> Unit,
    onDeleteAlarm: (AlarmEntity) -> Unit,
    onTestRing: (AlarmEntity) -> Unit
) {
    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            delay(15_000L)
        }
    }

    val nextEntry = remember(alarms, now) {
        AlarmScheduleCalculator.getNextAlarmAcrossAll(alarms, now)
    }

    fun codeLabel(id: Long?): String =
        if (id == null) "Any QR code" else qrCodes.find { it.id == id }?.name ?: "Any QR code"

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
                    Column {
                        Text(
                            text = "Current time",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                        val (curTime, curPeriod) = formatClock(now.hour, now.minute, use24HourFormat)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = curTime,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
                            )
                            if (curPeriod.isNotEmpty()) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = curPeriod,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                    modifier = Modifier.padding(bottom = 2.dp)
                                )
                            }
                        }
                    }

                    if (nextEntry != null) {
                        val (nextAlarm, nextDate) = nextEntry
                        val rel = AlarmScheduleCalculator.formatRelativeDate(nextDate, now)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Next alarm · $rel",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                    modifier = Modifier.alignByBaseline()
                                )
                                if (rel == "Today" || rel == "Tomorrow") {
                                    // Sized to match lowercase x-height of "Tomorrow"
                                    Text(
                                        text = AlarmScheduleCalculator.formatShortDate(nextDate),
                                        fontSize = 10.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                                        modifier = Modifier.alignByBaseline()
                                    )
                                }
                            }
                            val (t, p) = formatClock(nextAlarm.hour, nextAlarm.minute, use24HourFormat)
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = t,
                                    fontSize = 52.sp,
                                    lineHeight = 52.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum")
                                )
                                if (p.isNotEmpty()) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = p,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${nextAlarm.label.ifBlank { "Untitled alarm" }} · in ${AlarmScheduleCalculator.formatCountdown(nextDate, now)}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${AlarmScheduleCalculator.formatScheduleSummary(nextAlarm)} · QR: ${codeLabel(nextAlarm.assignedCodeId)}" +
                                    if (nextAlarm.focusLockEnabled) " · Focus lock" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                            )
                        }
                    } else {
                        Text(
                            text = "No active alarms",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Create a daily or every-X-days alarm paired with a QR code.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
                    )

                    Text(
                        text = "${alarms.count { it.enabled }} active · ${alarms.count { it.repeatModeEnum() == RepeatMode.INTERVAL }} interval · ${qrCodes.size} saved QR",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )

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
                Text(
                    text = "${alarms.size} ${if (alarms.size == 1) "alarm" else "alarms"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (alarms.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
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
                            "Tap New alarm to set a rotating digital wake-up time.",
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

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (alarm.enabled) {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItem()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onEditAlarm(alarm) }
                        ) {
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = timeText,
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum")
                                )
                                if (periodText.isNotEmpty()) {
                                    Text(
                                        text = periodText,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 5.dp)
                                    )
                                }
                                if (alarm.label.isNotBlank()) {
                                    Text(
                                        text = alarm.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(4.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = AlarmScheduleCalculator.formatScheduleSummary(alarm),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (nextDate != null) {
                                    Text(
                                        text = "Next: ${AlarmScheduleCalculator.formatRelativeDate(nextDate, now)} (${AlarmScheduleCalculator.formatCountdown(nextDate, now)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Text(codeLabel(alarm.assignedCodeId), style = MaterialTheme.typography.labelSmall)
                                }
                                Text(
                                    text = "Emergency exit: ${MathEquationGenerator.summarizeEmergencyExit(alarm.emergencyExitEnum(), mathSettings)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (alarm.focusLockEnabled) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Text("Focus lock", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        Switch(
                            checked = alarm.enabled,
                            onCheckedChange = { onToggleAlarm(alarm, it) }
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(onClick = { onTestRing(alarm) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test ring", style = MaterialTheme.typography.labelMedium)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (alarm.enabled && alarm.repeatModeEnum() != RepeatMode.ONCE) {
                                TextButton(onClick = { onSkipNext(alarm) }) {
                                    Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text(if (alarm.skipEpochDay != null) "Undo" else "Skip", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            IconButton(onClick = { onEditAlarm(alarm) }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit alarm", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDuplicateAlarm(alarm) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate alarm", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteAlarm(alarm) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete alarm", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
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
