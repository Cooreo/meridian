package app.meridian.calendar.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
 * Signature filling bar: the whole surface is the progress indicator. A liquid
 * gradient with a soft glowing leading edge fills the bar; milestone ticks mark
 * 25 / 50 / 75%, countdown digits roll with tabular numerals, and completion
 * settles into a calm muted state.
 */
@Composable
fun FillingBar(
    event: MeridianEvent,
    now: Long,
    occurrence: Long = event.nextOccurrence(now),
    modifier: Modifier = Modifier,
    rounded: Boolean = false,
    pinned: Boolean = false,
    onOpen: (() -> Unit)? = null
) {
    val motionMs = rememberMotionMs()
    val haptics = LocalHapticFeedback.current
    val delta = occurrence - now
    val completed = delta <= 0L
    val expanded = delta in 1..EXPANSION_WINDOW_MS
    val ramp = if (completed) 1f else ((EXPANSION_WINDOW_MS + EXPANSION_RAMP_MS - delta).toFloat() /
        EXPANSION_RAMP_MS.toFloat()).coerceIn(0f, 1f)
    val targetHeight = if (motionMs == 0) (if (expanded) 126.dp else 62.dp)
                       else 62.dp + (64.dp * ramp)
    val animatedHeight by animateDpAsState(targetValue = targetHeight,
        animationSpec = tween(if (motionMs == 0) 0 else 420), label = "bar-height")
    val fraction = if (completed) 1f else event.progress(now, occurrence)
    val accent = MeridianColors.category(event.category)
    val fillColor by animateColorAsState(
        targetValue = if (completed) accent.copy(alpha = 0.34f) else accent,
        animationSpec = tween(motionMs), label = "fill"
    )
    var totalWidthPx by remember { mutableIntStateOf(0) }
    val totalWidthDp = with(LocalDensity.current) { totalWidthPx.toDp() }
    val shape = if (rounded) MeridianShapes.card else RoundedCornerShape(0.dp)
    val onFill = if (completed) MaterialTheme.colorScheme.onSurface else MeridianColors.Void
    val baseColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { totalWidthPx = it.width }
            .height(animatedHeight)
            .clip(shape)
            .background(baseColor)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOpen?.invoke()
            }
    ) {
        // Liquid gradient + glowing leading edge + milestone ticks.
        Canvas(Modifier.fillMaxWidth().fillMaxHeight()) {
            val w = size.width
            val h = size.height
            val fillW = (w * fraction.coerceIn(0f, 1f))
            if (fillW > 0.5f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            fillColor.copy(alpha = 0.55f),
                            fillColor,
                            if (completed) fillColor else MeridianColors.AmberBright
                        ),
                        startX = 0f, endX = fillW
                    ),
                    size = androidx.compose.ui.geometry.Size(fillW, h)
                )
                if (!completed && fraction < 0.999f) {
                    // Soft luminous edge where the liquid meets the unlit bar.
                    val glowW = 26.dp.toPx().coerceAtMost(fillW)
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color.Transparent, MeridianColors.AmberBright.copy(alpha = 0.55f), Color.Transparent),
                            startX = fillW - glowW, endX = fillW + glowW * 0.35f
                        ),
                        topLeft = Offset(fillW - glowW, 0f),
                        size = androidx.compose.ui.geometry.Size(glowW * 1.35f, h)
                    )
                    drawLine(
                        color = MeridianColors.AmberBright.copy(alpha = 0.85f),
                        start = Offset(fillW, 2.dp.toPx()), end = Offset(fillW, h - 2.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
            val tickColor = baseColor.copy(alpha = 0.55f)
            listOf(0.25f, 0.5f, 0.75f).forEach { t ->
                val x = w * t
                drawLine(tickColor, Offset(x, h - 9.dp.toPx()), Offset(x, h), 1.dp.toPx())
            }
        }
        // Base text (readable over unfilled region).
        BarText(event, occurrence, delta, completed, expanded, now, pinned,
            MaterialTheme.colorScheme.onSurface, motionMs)
        // Clipped duplicate in high contrast over the filled region.
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0.0001f, 1f))
                .fillMaxHeight()
                .clip(shape)
        ) {
            Box(Modifier.width(totalWidthDp).fillMaxHeight()) {
                BarText(event, occurrence, delta, completed, expanded, now, pinned, onFill, motionMs)
            }
        }
    }
}

@Composable
private fun BarText(
    event: MeridianEvent, occurrence: Long, delta: Long, completed: Boolean,
    expanded: Boolean, now: Long, pinned: Boolean, color: Color, motionMs: Int
) {
    if (!expanded) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = (if (pinned) "◆  " else "") + if (completed) "Arrived — ${event.title}" else event.title,
                style = MeridianType.BodyMedium.copy(color = color),
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            RollingDigits(if (completed) "00:00:00" else formatRemainingCompact(delta),
                style = MeridianType.CountdownCompact.copy(color = color), motionMs = motionMs)
        }
    } else {
        Column(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 13.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((if (pinned) "PINNED  ·  " else "") + event.category.label.uppercase(),
                    style = MeridianType.Eyebrow.copy(color = color, letterSpacing = 1.3.sp))
                Spacer(Modifier.width(10.dp))
                Text(event.formattedDate(occurrence), style = MeridianType.Caption.copy(color = color))
            }
            Text(event.title, style = MeridianType.Title.copy(color = color),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            val totalSeconds = (delta / 1000L).coerceAtLeast(0L)
            val h = totalSeconds / 3600
            val m = (totalSeconds % 3600) / 60
            val s = totalSeconds % 60
            RollingDigits("%02d:%02d:%02d".format(h, m, s),
                style = MeridianType.Countdown.copy(color = color), motionMs = motionMs)
        }
    }
}

/** Digit-by-digit vertical roll using tabular JetBrains Mono glyphs. */
@Composable
fun RollingDigits(text: String, style: androidx.compose.ui.text.TextStyle, motionMs: Int) {
    Row {
        text.forEach { ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    if (motionMs == 0) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    else fadeIn(tween(140)) togetherWith fadeOut(tween(140))
                },
                label = "digit"
            ) { c ->
                Text(c.toString(), style = style)
            }
        }
    }
}

/** Live clock state that ticks once per second for countdowns. */
@Composable
fun rememberNowTick(): Long {
    val now = remember { androidx.compose.runtime.mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            now.value = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000L)
        }
    }
    return now.value
}
