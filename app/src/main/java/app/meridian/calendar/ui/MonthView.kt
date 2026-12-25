package app.meridian.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.localDateKey
import app.meridian.calendar.model.localDateKeyOf
import app.meridian.calendar.model.nextOccurrence
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val DAY_INITIALS = listOf("M", "T", "W", "T", "F", "S", "S")

/** Month grid with heat intensity for busy days; swipe to change months, tap a day for its bottom sheet. */
@Composable
fun MonthView(
    events: List<MeridianEvent>,
    now: Long,
    onOpen: (MeridianEvent) -> Unit,
    onDaySelected: (LocalDate, List<Pair<MeridianEvent, Long>>) -> Unit,
    modifier: Modifier = Modifier
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val haptics = LocalHapticFeedback.current
    val occurrences = remember(events, now) { events.map { it to it.nextOccurrence(now) } }
    val byDay = remember(occurrences) { occurrences.groupBy { (event, occ) -> event.localDateKey(occ) } }
    val todayKey = localDateKeyOf(now)
    val firstDayOffset = month.atDay(1).dayOfWeek.value - 1 // Monday-first
    val daysInMonth = month.lengthOfMonth()
    val cells = (0 until firstDayOffset).map { null } + (1..daysInMonth).map { month.atDay(it) }
    val selectedKey = selectedDate?.toString()
    val selectedEvents = if (selectedKey == null) emptyList() else byDay[selectedKey].orEmpty()

    fun shiftMonth(delta: Long) {
        month = month.plusMonths(delta)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 96.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("MONTH", style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.primary))
                    Text(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()).format(month),
                        style = MeridianType.Headline.copy(color = MaterialTheme.colorScheme.onBackground))
                }
                IconButton(onClick = { shiftMonth(-1) }) {
                    Text("‹", fontSize = 28.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = {
                    month = YearMonth.now()
                    selectedDate = LocalDate.now()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }) {
                    Text("Today", style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.primary))
                }
                IconButton(onClick = { shiftMonth(1) }) {
                    Text("›", fontSize = 28.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                DAY_INITIALS.forEach {
                    Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
            Spacer(Modifier.height(6.dp))
            var dragAccum by remember { mutableStateOf(0f) }
            Column(Modifier.fillMaxWidth().pointerInput(month) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (abs(dragAccum) > 60f) shiftMonth(if (dragAccum < 0) 1 else -1)
                        dragAccum = 0f
                    }
                ) { _, amount -> dragAccum += amount }
            }) {
                val rows = (cells.size + 6) / 7
                repeat(rows) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        (0..6).forEach { col ->
                            val date = cells.getOrNull(row * 7 + col)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        when (date?.toString()) {
                                            selectedKey -> MaterialTheme.colorScheme.primaryContainer
                                            todayKey -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .border(
                                        width = if (date?.toString() == todayKey) 1.5.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = date != null) {
                                        selectedDate = date
                                        if (date != null) {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDaySelected(date, byDay[date.toString()].orEmpty())
                                        }
                                    }
                            ) {
                                if (date != null) {
                                    val dayEvents = byDay[date.toString()].orEmpty()
                                    val maxImportance = dayEvents.maxOfOrNull { it.first.importance } ?: 0
                                    // Heat intensity grows with busyness and importance.
                                    if (dayEvents.isNotEmpty()) {
                                        val heat = (0.08f + dayEvents.size.coerceAtMost(4) * 0.11f + maxImportance * 0.035f)
                                            .coerceAtMost(0.52f)
                                        Box(
                                            Modifier.fillMaxSize()
                                                .background(MeridianColors.Amber.copy(alpha = heat))
                                        )
                                    }
                                    Column(
                                        Modifier.fillMaxSize().padding(5.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(date.dayOfMonth.toString(),
                                            style = MeridianType.BodyMedium.copy(
                                                color = if (date.toString() == selectedKey)
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface,
                                                fontWeight = if (maxImportance >= 4) FontWeight.Bold else FontWeight.Normal
                                            ))
                                        Spacer(Modifier.height(3.dp))
                                        if (dayEvents.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                dayEvents.take(3).forEach { (event, _) ->
                                                    Box(Modifier.size(4.dp).clip(CircleShape)
                                                        .background(MeridianColors.category(event.category)))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            SectionHeading("SELECTED DAY", selectedEvents.size)
        }
        if (selectedEvents.isEmpty()) {
            item { EmptyNotice("Nothing scheduled for this day.") }
        }
        items(selectedEvents, key = { it.first.id + "_" + it.second }) { (event, occ) ->
            FillingBar(event, now, occ, rounded = true, modifier = Modifier.padding(horizontal = 4.dp),
                onOpen = { onOpen(event) })
        }
    }
}
