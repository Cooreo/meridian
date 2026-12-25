package app.meridian.calendar.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.Category
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.QuickAddParser
import app.meridian.calendar.model.RepeatRule
import app.meridian.calendar.model.durationLabel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val REMINDER_OPTIONS = listOf(0, 600, 1800, 3600, 21600, 86400, 604800)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventEditor(
    initial: MeridianEvent?,
    now: Long,
    templates: List<MeridianEvent>,
    onSave: (MeridianEvent) -> Unit,
    onDelete: (MeridianEvent) -> Unit,
    onSaveTemplate: (MeridianEvent) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var title by remember(initial) { mutableStateOf(initial?.title ?: "") }
    var epoch by remember(initial) { mutableLongStateOf(initial?.startEpochMs ?: now + 3_600_000L) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: Category.WORK) }
    var importance by remember(initial) { mutableIntStateOf(initial?.importance ?: 3) }
    var notes by remember(initial) { mutableStateOf(initial?.notes ?: "") }
    var repeat by remember(initial) { mutableStateOf(initial?.repeat ?: RepeatRule.NONE) }
    var reminders by remember(initial) {
        mutableStateOf(initial?.reminderSeconds?.toSet() ?: setOf(3600))
    }
    var quickText by remember { mutableStateOf("") }
    val draft = remember(quickText, now) {
        if (quickText.isBlank()) null else QuickAddParser.parse(quickText, now)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()
    val zdt = ZonedDateTime.ofInstant(Instant.ofEpochMilli(epoch), zone)
    val dateLabel = zdt.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))
    val timeLabel = zdt.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault()))
    val preview = remember(title, epoch, category, importance, notes, repeat, reminders, initial) {
        MeridianEvent(
            id = initial?.id ?: "preview",
            title = title.ifBlank { "Untitled event" },
            startEpochMs = epoch,
            timeZoneId = zone.id,
            category = category,
            importance = importance,
            notes = notes,
            repeat = repeat,
            reminderSeconds = reminders.sorted()
        )
    }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp)) {
            Text(if (initial == null) "NEW EVENT" else "EDIT EVENT", style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.primary))
            Spacer(Modifier.height(4.dp))
            Text(if (initial == null) "Shape the moment" else "Refine the moment", style = MeridianType.Headline)
            Spacer(Modifier.height(14.dp))
            HorizonFieldLabel("QUICK ADD FROM TEXT")
            OutlinedTextField(
                value = quickText, onValueChange = { quickText = it },
                placeholder = { Text("Dentist tomorrow 15:00", style = MeridianType.Body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (draft != null) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Preview: ${draft.summary}", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = {
                        val d = draft.event
                        title = d.title
                        epoch = d.startEpochMs
                        category = d.category
                        importance = d.importance
                        notes = d.notes
                        reminders = d.reminderSeconds.toSet()
                        quickText = ""
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }) { Text("Apply", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.primary)) }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it },
                label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            HorizonFieldLabel("QUICK DATE")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                quickEntry("In 10s", now + 10_000L) { epoch = it; reminders = setOf(0) }
                quickEntry("In 1 hour", now + 3_600_000L) { epoch = it }
                quickEntry("Tomorrow 09:00", ZonedDateTime.now(zone).plusDays(1).withHour(9).withMinute(0).withSecond(0).toInstant().toEpochMilli()) { epoch = it }
                quickEntry("Next week", ZonedDateTime.now(zone).plusWeeks(1).withHour(9).withMinute(0).withSecond(0).toInstant().toEpochMilli()) { epoch = it }
                quickEntry("In 1 month", ZonedDateTime.now(zone).plusMonths(1).withHour(9).withMinute(0).withSecond(0).toInstant().toEpochMilli()) { epoch = it }
                quickEntry("In 1 year", ZonedDateTime.now(zone).plusYears(1).withHour(9).withMinute(0).withSecond(0).toInstant().toEpochMilli()) { epoch = it }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.weight(1f)) { Text(dateLabel, style = MeridianType.Caption) }
                OutlinedButton(onClick = { showTimePicker = true }) { Text(timeLabel, style = MeridianType.Caption) }
            }
            Spacer(Modifier.height(12.dp))
            HorizonFieldLabel("CATEGORY")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Category.values().forEach { c ->
                    FilterChip(selected = category == c, onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); category = c
                    }, label = { Text(c.label, style = MeridianType.Caption) })
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizonFieldLabel("IMPORTANCE")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..5).forEach { level ->
                    FilterChip(selected = importance == level, onClick = { importance = level },
                        label = { Text(level.toString(), style = MeridianType.Caption) })
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizonFieldLabel("REPEAT")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RepeatRule.values().forEach { r ->
                    FilterChip(selected = repeat == r, onClick = { repeat = r },
                        label = { Text(r.label, style = MeridianType.Caption) })
                }
            }
            Spacer(Modifier.height(12.dp))
            HorizonFieldLabel("REMINDERS  ·  CHOOSE ANY NUMBER")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                REMINDER_OPTIONS.forEach { offset ->
                    val label = if (offset == 0) "At time" else durationLabel(offset)
                        .replace(" seconds", "s").replace(" minutes", "m").replace(" hours", "h").replace(" days", "d")
                    FilterChip(selected = offset in reminders,
                        onClick = { reminders = if (offset in reminders) reminders - offset else reminders + offset },
                        label = { Text(label, style = MeridianType.Caption) })
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = notes, onValueChange = { notes = it },
                label = { Text("Notes") }, minLines = 2, maxLines = 4, modifier = Modifier.fillMaxWidth())
            if (templates.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                HorizonFieldLabel("TEMPLATES")
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    templates.forEach { tpl ->
                        FilterChip(selected = false, onClick = {
                            title = tpl.title
                            category = tpl.category
                            importance = tpl.importance
                            notes = tpl.notes
                            reminders = tpl.reminderSeconds.toSet()
                            repeat = tpl.repeat
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }, label = { Text(tpl.title.take(20), style = MeridianType.Caption) })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            HorizonFieldLabel("LIVE PREVIEW")
            FillingBar(preview, now, pinned = false, rounded = true)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    if (title.isBlank()) return@Button
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    val saved = (initial ?: MeridianEvent(title = title, startEpochMs = epoch)).copy(
                        title = title.trim(), startEpochMs = epoch, timeZoneId = zone.id,
                        category = category, importance = importance, notes = notes.trim(),
                        repeat = repeat, reminderSeconds = reminders.sorted()
                    )
                    onSave(saved)
                }, modifier = Modifier.weight(1f)) { Text("Save event") }
                OutlinedButton(onClick = onDismiss) { Text("Cancel") }
            }
            if (title.isNotBlank()) {
                TextButton(onClick = { onSaveTemplate(preview.copy(title = title.trim())) }) {
                    Text("Save as template", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.primary))
                }
            }
            if (initial != null) {
                TextButton(onClick = { onDelete(initial) }) {
                    Text("Delete event", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.error))
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
    if (showDatePicker) {
        val state = rememberDatePickerState(initialSelectedDateMillis = LocalDate.of(zdt.year, zdt.month, zdt.dayOfMonth)
            .atStartOfDay(zone).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val d = LocalDate.ofEpochDay(millis / 86_400_000L)
                        val combined = ZonedDateTime.of(d, zdt.toLocalTime(), zone)
                        epoch = combined.toInstant().toEpochMilli()
                    }
                    showDatePicker = false
                }) { Text("OK") }
            }
        ) { DatePicker(state = state) }
    }
    if (showTimePicker) {
        val state = rememberTimePickerState(initialHour = zdt.hour, initialMinute = zdt.minute)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select time") },
            confirmButton = {
                TextButton(onClick = {
                    val combined = ZonedDateTime.of(zdt.toLocalDate(), LocalTime.of(state.hour, state.minute, 0), zone)
                    epoch = combined.toInstant().toEpochMilli()
                    showTimePicker = false
                }) { Text("OK") }
            },
            text = { TimePicker(state = state) }
        )
    }
}

@Composable
fun HorizonFieldLabel(label: String) {
    Text(label, style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.4.sp))
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun quickEntry(label: String, target: Long, onSelect: (Long) -> Unit) {
    FilterChip(selected = false, onClick = { onSelect(target) }, label = { Text(label, style = MeridianType.Caption) })
}
