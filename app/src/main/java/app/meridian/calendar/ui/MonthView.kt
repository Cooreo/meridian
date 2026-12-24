package app.meridian.calendar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.IconButton
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.localDateKey
import app.meridian.calendar.model.nextOccurrence
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_INITIALS = listOf("M", "T", "W", "T", "F", "S", "S")

/** Month grid marking busy and important days; selecting a day lists its events. */
@Composable
fun MonthView(
    events: List<MeridianEvent>,
    now: Long,
    onOpen: (MeridianEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val occurrences = remember(events, now) {
        events.map { it to it.nextOccurrence(now) }
    }
    val byDay = remember(occurrences) {
        occurrences.groupBy { (event, occ) -> event.localDateKey(occ) }
    }
    val todayKey = app.meridian.calendar.model.localDateKeyOf(now)
    val firstDayOffset = month.atDay(1).dayOfWeek.value - 1 // Monday-first
    val daysInMonth = month.lengthOfMonth()
    val cells = (0 until firstDayOffset).map { null } + (1..daysInMonth).map { month.atDay(it) }
    val selectedKey = selectedDate?.toString()
    val selectedEvents = if (selectedKey == null) emptyList() else byDay[selectedKey].orEmpty()

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 80.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(
                    DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()).format(month),
                    color = MaterialTheme.colorScheme.onBackground, fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { month = month.minusMonths(1) }) {
                    Text("‹", fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { month = YearMonth.now() }) {
                    Text("Today", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { month = month.plusMonths(1) }) {
                    Text("›", fontSize = 26.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                DAY_INITIALS.forEach {
                    Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            val rows = (cells.size + 6) / 7
            Column(Modifier.fillMaxWidth()) {
                repeat(rows) { row ->
                    Row(Modifier.fillMaxWidth()) {
                        (0..6).forEach { col ->
                            val idx = row * 7 + col
                            val date = cells.getOrNull(idx)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when (date?.toString()) {
                                            selectedKey -> MaterialTheme.colorScheme.primaryContainer
                                            todayKey -> MaterialTheme.colorScheme.surfaceVariant
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .border(
                                        width = if (date?.toString() == todayKey) 1.dp else 0.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable(enabled = date != null) { selectedDate = date }
                            ) {
                                if (date != null) {
                                    val dayEvents = byDay[date.toString()].orEmpty()
                                    val maxImportance = dayEvents.maxOfOrNull { it.first.importance } ?: 0
                                    Column(
                                        Modifier.fillMaxSize().padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(date.dayOfMonth.toString(),
                                            color = if (date.toString() == selectedKey)
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface,
                                            fontSize = 12.sp,
                                            fontWeight = if (maxImportance >= 4) FontWeight.Bold else FontWeight.Normal)
                                        Spacer(Modifier.height(4.dp))
                                        if (dayEvents.isNotEmpty()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                dayEvents.take(3).forEach { (event, _) ->
                                                    Box(
                                                        Modifier.size(5.dp).clip(CircleShape)
                                                            .background(MeridianColors.category(event.category))
                                                    )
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
            Spacer(Modifier.height(12.dp))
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
