package app.meridian.calendar.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.formatRemainingCompact
import app.meridian.calendar.model.nextOccurrence
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

private enum class Group { TODAY, THIS_WEEK, LATER, PAST }

/**
 * List view grouped into Today / This Week / Later. Swipe left to complete,
 * swipe right to delete; both offer Undo through the host snackbar.
 */
@Composable
fun ListView(
    events: List<MeridianEvent>,
    now: Long,
    onOpen: (MeridianEvent) -> Unit,
    onComplete: (MeridianEvent) -> Unit,
    onDelete: (MeridianEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val grouped = remember(events, now) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(now), zone)
        val weekEnd = today.plusDays(7 - today.dayOfWeek.value)
        val buckets = enumValues<Group>().associateWith { mutableListOf<Pair<MeridianEvent, Long>>() }
        events.forEach { e ->
            val occ = e.nextOccurrence(now)
            val day = LocalDate.ofInstant(java.time.Instant.ofEpochMilli(occ), zone)
            val key = when {
                occ < now - 1_000L -> Group.PAST
                day == today || day.isBefore(today.plusDays(1)) -> Group.TODAY
                !day.isAfter(weekEnd) -> Group.THIS_WEEK
                else -> Group.LATER
            }
            buckets[key]!!.add(e to occ)
        }
        buckets.forEach { it.value.sortBy { pair -> pair.second } }
        buckets
    }
    var showPast by remember { mutableStateOf(false) }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 0.dp, end = 0.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        listOf(Group.TODAY, Group.THIS_WEEK, Group.LATER).forEach { group ->
            val items = grouped[group].orEmpty()
            item(key = "head_${group.name}") {
                SectionHeading(groupLabel(group), items.size)
            }
            if (items.isEmpty()) {
                item(key = "empty_${group.name}") {
                    EmptyNotice(when (group) {
                        Group.TODAY -> "Nothing due today. Enjoy the quiet."
                        Group.THIS_WEEK -> "Your week is clear."
                        else -> "No later events yet."
                    })
                }
            }
            items(items, key = { it.first.id + "_" + it.second }) { (event, occ) ->
                SwipeEventRow(
                    event = event, now = now, occurrence = occ,
                    onOpen = { onOpen(event) },
                    onComplete = { onComplete(event) },
                    onDelete = { onDelete(event) }
                )
            }
        }
        val past = grouped[Group.PAST].orEmpty()
        item(key = "past_header") {
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                SectionHeading("PAST", past.size, modifier = Modifier.weight(1f))
                TextButton(onClick = { showPast = !showPast }) {
                    Text(if (showPast) "Hide" else "Show", style = MeridianType.Caption)
                }
            }
        }
        if (showPast) {
            items(past, key = { it.first.id + "_past_" + it.second }) { (event, occ) ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(event.title, style = MeridianType.BodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    Text(event.formattedDate(occ), style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                }
            }
        }
    }
}

private fun groupLabel(group: Group): String = when (group) {
    Group.TODAY -> "TODAY"; Group.THIS_WEEK -> "THIS WEEK"; Group.LATER -> "LATER"; Group.PAST -> "PAST"
}

@Composable
private fun SwipeEventRow(
    event: MeridianEvent,
    now: Long,
    occurrence: Long,
    onOpen: () -> Unit,
    onComplete: () -> Unit,
    onDelete: () -> Unit
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val threshold = 96.dp
    val density = androidx.compose.ui.platform.LocalDensity.current
    val thresholdPx = with(density) { threshold.toPx() }
    val actionWidthPx = with(density) { 110.dp.toPx() }
    var activated by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        // Revealed action rails.
        Row(
            Modifier.fillMaxWidth().height(62.dp).clip(MeridianShapes.card),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.width(110.dp).fillMaxWidth().height(62.dp)
                    .clip(RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp))
                    .background(MeridianColors.AmberInk.copy(alpha = 0.85f))
                    .clickable {
                        activated = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onComplete()
                    },
                contentAlignment = Alignment.Center
            ) { Text("COMPLETE", style = MeridianType.Eyebrow.copy(color = Color.White)) }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.width(110.dp).height(62.dp)
                    .clip(RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp))
                    .background(MeridianColors.Amber.copy(alpha = 0.72f))
                    .clickable {
                        activated = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDelete()
                    },
                contentAlignment = Alignment.Center
            ) { Text("DELETE", style = MeridianType.Eyebrow.copy(color = MeridianColors.Void)) }
        }
        // Foreground filling bar moves horizontally with the drag.
        Column(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .fillMaxWidth()
                .pointerInput(event.id, activated) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (activated) return@detectHorizontalDragGestures
                            scope.launch {
                                when {
                                    offset.value <= -thresholdPx -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offset.animateTo(-actionWidthPx * 3, tween(180))
                                        activated = true
                                        onComplete()
                                    }
                                    offset.value >= thresholdPx -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        offset.animateTo(actionWidthPx * 3, tween(180))
                                        activated = true
                                        onDelete()
                                    }
                                    else -> offset.animateTo(0f, tween(220))
                                }
                            }
                        }
                    ) { change, dragAmount ->
                        if (activated) return@detectHorizontalDragGestures
                        change.consume()
                        scope.launch {
                            offset.snapTo((offset.value + dragAmount).coerceIn(-160f, 160f))
                        }
                    }
                }
        ) {
            FillingBar(event, now, occurrence, rounded = true, onOpen = onOpen)
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)) {
                Text(event.formattedDate(occurrence), style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                Spacer(Modifier.weight(1f))
                Text("${event.category.label} · ${formatRemainingCompact(occurrence - now)}",
                    style = MeridianType.Caption.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
    }
}

@Composable
fun SectionHeading(label: String, count: Int, modifier: Modifier = Modifier) {
    Text("$label  ·  $count", modifier = modifier.padding(horizontal = 16.dp, vertical = 7.dp),
        style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.5.sp))
}

@Composable
fun EmptyNotice(message: String) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, style = MeridianType.Body.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
    }
}
