package app.meridian.calendar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.nextOccurrence

/** List view: upcoming events as full-width filling bars; past events separate. */
@Composable
fun ListView(
    events: List<MeridianEvent>,
    now: Long,
    onOpen: (MeridianEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val (upcoming, past) = remember(events, now) {
        val up = mutableListOf<Pair<MeridianEvent, Long>>()
        val old = mutableListOf<Pair<MeridianEvent, Long>>()
        events.forEach { e ->
            val occ = e.nextOccurrence(now)
            if (occ >= now - 1_000L) up.add(e to occ) else old.add(e to occ)
        }
        up.sortBy { it.second }
        old.sortByDescending { it.second }
        up to old
    }
    var showPast by remember { mutableStateOf(false) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 0.dp, end = 0.dp, top = 0.dp, bottom = 80.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            SectionHeading("UPCOMING", upcoming.size)
        }
        if (upcoming.isEmpty()) {
            item {
                EmptyNotice("No events scheduled. Select the plus button to add one.")
            }
        }
        items(upcoming, key = { it.first.id + "_" + it.second }) { (event, occ) ->
            FillingBar(event = event, now = now, occurrence = occ, rounded = true,
                modifier = Modifier.padding(horizontal = 12.dp), onOpen = { onOpen(event) })
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
                Text(event.formattedDate(occ), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text("Importance ${event.importance}/5 · ${event.category.label}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SectionHeading("PAST", past.size, modifier = Modifier.weight(1f))
                TextButton(onClick = { showPast = !showPast }) {
                    Text(if (showPast) "Hide" else "Show", fontSize = 12.sp)
                }
            }
        }
        if (showPast) {
            items(past, key = { it.first.id + "_past_" + it.second }) { (event, occ) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(event.title, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
                        fontWeight = FontWeight.Medium)
                    Text(event.formattedDate(occ), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun SectionHeading(label: String, count: Int, modifier: Modifier = Modifier) {
    Text("$label  ·  $count", modifier = modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp,
        fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
}

@Composable
fun EmptyNotice(message: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}
