package app.meridian.calendar.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.nextOccurrence
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val RING_LABELS = listOf("TODAY", "THIS WEEK", "THIS MONTH", "THIS YEAR", "BEYOND")
private val RING_FRACTIONS = listOf(0.22f, 0.40f, 0.58f, 0.76f, 0.94f)

data class OrbitNode(
    val events: List<MeridianEvent>,
    val x: Float, val y: Float, val radiusDp: Float, val color: Color,
    val isCluster: Boolean
)

fun ringFor(event: MeridianEvent, now: Long): Int {
    val days = (event.nextOccurrence(now) - now) / 86_400_000L
    return when {
        days <= 1 -> 0
        days <= 7 -> 1
        days <= 31 -> 2
        days <= 365 -> 3
        else -> 4
    }
}

private data class Placed(val event: MeridianEvent, val ring: Int, val sector: Int, val rNorm: Float, val angle: Double)

/** Orbit (home): "Now" at center, events on five temporal rings, clustering crowded sectors. */
@Composable
fun OrbitView(
    events: List<MeridianEvent>,
    now: Long,
    onSelect: (MeridianEvent) -> Unit,
    onCluster: (List<MeridianEvent>) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionMs = rememberMotionMs()
    val entry = remember { Animatable(0f) }
    LaunchedEffect(Unit) { entry.animateTo(1f, animationSpec = tween(if (motionMs == 0) 0 else 420)) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background
    val nodes = remember(events, now, density.density) { buildNodes(events, now) }
    val clock = remember(now / 60_000L) { ZonedDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) }

    Canvas(
        modifier
            .fillMaxSize()
            .padding(12.dp)
            .pointerInput(nodes) {
                detectTapGestures { tap ->
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = minOf(size.width, size.height) * 0.47f
                    val hit = nodes.firstOrNull { node ->
                        val px = cx + node.x * maxR
                        val py = cy + node.y * maxR
                        val r = max(node.radiusDp * density.density + 12.dp.toPx(), 28.dp.toPx())
                        (tap.x - px) * (tap.x - px) + (tap.y - py) * (tap.y - py) <= r * r
                    }
                    if (hit != null) {
                        if (hit.isCluster) onCluster(hit.events) else onSelect(hit.events.first())
                    }
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val maxR = minOf(size.width, size.height) * 0.47f * entry.value
        if (maxR < 10f) return@Canvas

        RING_FRACTIONS.forEachIndexed { idx, frac ->
            val r = maxR * frac
            drawCircle(
                color = outline.copy(alpha = if (idx == 0) 0.55f else 0.30f),
                radius = r, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx())
            )
        }
        drawLine(outline.copy(alpha = 0.10f), Offset(cx - maxR, cy), Offset(cx + maxR, cy), 1.dp.toPx())
        drawLine(outline.copy(alpha = 0.10f), Offset(cx, cy - maxR), Offset(cx, cy + maxR), 1.dp.toPx())

        drawCircle(accent.copy(alpha = 0.11f), radius = 42.dp.toPx(), center = Offset(cx, cy))
        drawCircle(background, radius = 30.dp.toPx(), center = Offset(cx, cy))
        drawCircle(accent, radius = 30.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.6.dp.toPx()))
        val nowLabel = "NOW"
        val nowMeasured = measurer.measure(nowLabel, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent))
        drawText(measurer, nowLabel, topLeft = Offset(cx - nowMeasured.size.width / 2f, cy - 14.dp.toPx()),
            style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accent))
        val clockMeasured = measurer.measure(clock, TextStyle(fontSize = 11.sp, color = onSurface))
        drawText(measurer, clock, topLeft = Offset(cx - clockMeasured.size.width / 2f, cy + 2.dp.toPx()),
            style = TextStyle(fontSize = 11.sp, color = onSurface))

        nodes.forEach { node ->
            val px = cx + node.x * maxR
            val py = cy + node.y * maxR
            val r = node.radiusDp * density.density
            drawCircle(node.color.copy(alpha = 0.14f), radius = r * 1.9f, center = Offset(px, py))
            drawCircle(node.color, radius = r, center = Offset(px, py))
            drawCircle(onSurface.copy(alpha = 0.35f), radius = r, center = Offset(px, py), style = Stroke(width = 1.dp.toPx()))
            if (node.isCluster) {
                val text = node.events.size.toString()
                val m = measurer.measure(text, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1628)))
                drawText(measurer, text, topLeft = Offset(px - m.size.width / 2f, py - m.size.height / 2f),
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1628)))
            } else if (node.events.first().importance >= 5) {
                drawCircle(accent, radius = r + 4.dp.toPx(), center = Offset(px, py), style = Stroke(width = 1.dp.toPx()))
            }
        }
        RING_FRACTIONS.forEachIndexed { idx, frac ->
            val r = maxR * frac
            val label = RING_LABELS[idx]
            val measured = measurer.measure(label, TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = onSurfaceVariant))
            drawText(measurer, label, topLeft = Offset(cx + 6.dp.toPx(), cy - r - measured.size.height / 2f),
                style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = onSurfaceVariant))
        }
    }
}

private fun buildNodes(events: List<MeridianEvent>, now: Long): List<OrbitNode> {
    val placed = events.map { event ->
        val ring = ringFor(event, now)
        val days = (event.nextOccurrence(now) - now) / 86_400_000L
        val inner = RING_FRACTIONS[ring] * 0.82f
        val outer = RING_FRACTIONS[ring] * 1.0f
        val span = max(1L, ringSpanDays(ring))
        val proximity = days.coerceIn(0, span).toFloat() / span.toFloat()
        val rNorm = inner + (outer - inner) * proximity
        val seed = event.id.hashCode().toLong()
        val angleDeg = (abs(seed) % 360L + (now / 86_400_000L % 7) * 7L) % 360L
        Placed(event, ring, (angleDeg / 30).toInt(), rNorm, Math.toRadians(angleDeg.toDouble()))
    }
    val buckets = LinkedHashMap<Pair<Int, Int>, MutableList<Placed>>()
    placed.forEach { buckets.getOrPut(it.ring to it.sector) { mutableListOf() }.add(it) }
    return buckets.values.map { group ->
        val first = group.first()
        val importance = group.maxOf { it.event.importance }
        OrbitNode(
            events = group.map { it.event },
            x = (cos(first.angle) * first.rNorm).toFloat(),
            y = (sin(first.angle) * first.rNorm).toFloat(),
            radiusDp = 11f + importance * 2.1f,
            color = MeridianColors.category(first.event.category),
            isCluster = group.size > 1
        )
    }
}

private fun ringSpanDays(ring: Int): Long = when (ring) {
    0 -> 1L; 1 -> 7L; 2 -> 31L; 3 -> 365L; else -> 3650L
}
