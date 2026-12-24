package app.meridian.calendar.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.formattedDate
import app.meridian.calendar.model.formatRemainingCompact
import app.meridian.calendar.model.nextOccurrence
import app.meridian.calendar.model.progress

private const val EXPANSION_WINDOW_MS = 24L * 60 * 60 * 1000
private const val EXPANSION_RAMP_MS = 3L * 60 * 60 * 1000

/**
 * Signature element: the whole bar is the progress indicator, with title, date and
 * remaining time drawn twice (clipped to the filled region) so both halves stay legible.
 */
@Composable
fun FillingBar(
    event: MeridianEvent,
    now: Long,
    occurrence: Long = event.nextOccurrence(now),
    modifier: Modifier = Modifier,
    rounded: Boolean = false,
    onOpen: (() -> Unit)? = null
) {
    val motionMs = rememberMotionMs()
    val haptics = LocalHapticFeedback.current
    val delta = occurrence - now
    val completed = delta <= 0L
    val expanded = delta in 1..EXPANSION_WINDOW_MS
    // Smooth expansion begins three hours before the 24-hour mark and completes at it.
    val ramp = if (completed) 1f else ((EXPANSION_WINDOW_MS + EXPANSION_RAMP_MS - delta).toFloat() /
        EXPANSION_RAMP_MS.toFloat()).coerceIn(0f, 1f)
    val targetHeight = if (motionMs == 0) (if (expanded) 118.dp else 58.dp)
                       else 58.dp + (60.dp * ramp)
    val animatedHeight by animateDpAsState(targetValue = targetHeight,
        animationSpec = tween(if (motionMs == 0) 0 else 420), label = "bar-height")
    val fraction = if (completed) 1f else event.progress(now, occurrence)
    val barFill by animateColorAsState(
        targetValue = if (completed) MeridianColors.category(event.category).copy(alpha = 0.45f)
                      else MeridianColors.category(event.category),
        animationSpec = tween(motionMs), label = "fill"
    )
    var totalWidthPx by remember { mutableIntStateOf(0) }
    val totalWidthDp = with(LocalDensity.current) { totalWidthPx.toDp() }
    val shape = if (rounded) RoundedCornerShape(14.dp) else RoundedCornerShape(0.dp)
    val onFill = if (completed) MaterialTheme.colorScheme.onSurface else MeridianColors.Navy

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { totalWidthPx = it.width }
            .height(animatedHeight)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpen?.invoke()
            }
    ) {
        // Filled progress region — the entire bar is the indicator.
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .background(barFill)
        )
        // Base text (readable over the unfilled region).
        BarText(event, occurrence, delta, completed, expanded, now, MaterialTheme.colorScheme.onSurface)
        // Clipped duplicate in high contrast over the filled region.
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0.0001f, 1f))
                .fillMaxHeight()
                .clip(shape)
        ) {
            Box(Modifier.width(totalWidthDp).fillMaxHeight()) {
                BarText(event, occurrence, delta, completed, expanded, now, onFill)
            }
        }
    }
}

@Composable
private fun BarText(
    event: MeridianEvent, occurrence: Long, delta: Long, completed: Boolean,
    expanded: Boolean, now: Long, color: Color
) {
    if (!expanded) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (completed) "Completed — ${event.title}" else event.title,
                color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (completed) "00:00:00" else formatRemainingCompact(delta),
                color = color, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                maxLines = 1
            )
        }
    } else {
        Column(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 10.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(event.category.label.uppercase(), color = color, fontSize = 10.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Spacer(Modifier.width(10.dp))
                Text(event.formattedDate(occurrence), color = color, fontSize = 11.sp)
            }
            Text(event.title, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val totalSeconds = (delta / 1000L).coerceAtLeast(0L)
            val h = totalSeconds / 3600
            val m = (totalSeconds % 3600) / 60
            val s = totalSeconds % 60
            Text("%02d:%02d:%02d".format(h, m, s), color = color, fontSize = 28.sp,
                fontWeight = FontWeight.Light, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                letterSpacing = 1.sp)
        }
    }
}

/** Live clock state that ticks once per second for countdowns. */
@Composable
fun rememberNowTick(): Long {
    val now = androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis())
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            now.value = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000L)
        }
    }
    return now.value
}
