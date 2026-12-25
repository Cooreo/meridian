package app.meridian.calendar.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.model.MeridianEvent
import app.meridian.calendar.model.nextOccurrence
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

private val RING_LABELS = listOf("TODAY", "WEEK", "MONTH", "YEAR", "BEYOND")
private val RING_FRACTIONS = listOf(0.22f, 0.40f, 0.58f, 0.76f, 0.94f)

data class OrbitNode(
    val events: List<MeridianEvent>,
    val x: Float, val y: Float, val radiusDp: Float, val color: Color,
    val isCluster: Boolean, val label: String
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

/**
 * Orbit home: "Now" at the centre, events floating on five luminous temporal
 * rings. Pinch to zoom, tap a node to open it with a ripple transition, and
 * crowded sectors collapse into readable count clusters.
 */
@Composable
fun OrbitView(
    events: List<MeridianEvent>,
    now: Long,
    onSelect: (MeridianEvent) -> Unit,
    onCluster: (List<MeridianEvent>) -> Unit,
    modifier: Modifier = Modifier
) {
    val motionMs = rememberMotionMs()
    val scope = rememberCoroutineScope()
    val entry = remember { Animatable(0f) }
    val zoom = remember { Animatable(1f) }
    val ripple = remember { Animatable(0f) }
    var rippleCenter by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(Unit) { entry.animateTo(1f, animationSpec = tween(if (motionMs == 0) 0 else 520)) }
    val infinite = rememberInfiniteTransition(label = "orbit-drift")
    val drift by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(48_000, easing = LinearEasing), RepeatMode.Restart),
        label = "drift"
    )
    val phase = if (motionMs == 0) 0f else drift
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val outline = MaterialTheme.colorScheme.outline
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val nodes = remember(events, now) { buildNodes(events, now) }
    val clock = remember(now / 60_000L) { ZonedDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) }

    fun positions(width: Float, height: Float, scale: Float): Pair<Float, List<Pair<OrbitNode, Offset>>> {
        val cx = width / 2f
        val cy = height / 2f
        val maxR = minOf(width, height) * 0.47f * entry.value * scale
        val placed = nodes.map { node ->
            val a = Math.toRadians((kotlin.math.atan2(node.y.toDouble(), node.x.toDouble()) * 180.0 / Math.PI +
                sin(phase * Math.PI * 2 + node.events.first().id.hashCode() % 7) * 4.5).toDouble())
            val radNorm = kotlin.math.hypot(node.x.toDouble(), node.y.toDouble()).toFloat()
            node to Offset((cx + cos(a) * maxR * radNorm).toFloat(), (cy + sin(a) * maxR * radNorm).toFloat())
        }
        return maxR to placed
    }

    Canvas(
        modifier
            .fillMaxSize()
            .padding(8.dp)
            .pointerInput(Unit) {
                detectTransformGestures { _, _, zoomChange, _ ->
                    val next = (zoom.value * zoomChange).coerceIn(0.7f, 1.85f)
                    scope.launch { zoom.snapTo(next) }
                }
            }
            .pointerInput(nodes, zoom.value) {
                detectTapGestures(
                    onDoubleTap = {
                        scope.launch { zoom.animateTo(1f, tween(if (motionMs == 0) 0 else 260)) }
                    }
                ) { tap ->
                    val (_, placed) = positions(size.width.toFloat(), size.height.toFloat(), zoom.value)
                    val hit = placed.firstOrNull { (node, pos) ->
                        val r = max(node.radiusDp * density.density + 12.dp.toPx(), 30.dp.toPx())
                        (tap.x - pos.x) * (tap.x - pos.x) + (tap.y - pos.y) * (tap.y - pos.y) <= r * r
                    }
                    if (hit != null) {
                        rippleCenter = hit.second
                        val selected = hit.first
                        scope.launch {
                            ripple.snapTo(0f)
                            ripple.animateTo(1f, tween(if (motionMs == 0) 0 else 240))
                            if (selected.isCluster) onCluster(selected.events) else onSelect(selected.events.first())
                        }
                    }
                }
            }
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val (maxR, placed) = positions(size.width, size.height, zoom.value)
        if (maxR < 10f) return@Canvas

        // Ambient horizon halo behind the rings.
        val haloR = (maxR * 1.18f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(
                    accent.copy(alpha = 0.085f),
                    accent.copy(alpha = 0.025f),
                    Color.Transparent
                ),
                center = Offset(cx, cy), radius = haloR
            ),
            radius = haloR, center = Offset(cx, cy)
        )
        RING_FRACTIONS.forEachIndexed { idx, frac ->
            val r = (maxR * frac).coerceAtLeast(1f)
            drawCircle(
                color = outline.copy(alpha = if (idx == 0) 0.62f else 0.30f),
                radius = r, center = Offset(cx, cy), style = Stroke(width = (if (idx == 0) 1.4f else 1f).dp.toPx())
            )
            // Subtle luminous arc travelling along each ring.
            val startAngle = (phase * 360f + idx * 54f) % 360f
            drawArc(
                color = accent.copy(alpha = 0.16f + 0.06f * (4 - idx)),
                startAngle = startAngle, sweepAngle = 34f, useCenter = false,
                topLeft = Offset(cx - r, cy - r), size = Size(r * 2f, r * 2f),
                style = Stroke(width = 2.dp.toPx())
            )
        }
        drawLine(outline.copy(alpha = 0.08f), Offset(cx - maxR, cy), Offset(cx + maxR, cy), 1.dp.toPx())
        drawLine(outline.copy(alpha = 0.08f), Offset(cx, cy - maxR), Offset(cx, cy + maxR), 1.dp.toPx())

        // "Now" core with layered glow.
        val coreGlow = 54.dp.toPx().coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                center = Offset(cx, cy), radius = coreGlow
            ),
            radius = coreGlow, center = Offset(cx, cy)
        )
        drawCircle(background, radius = 30.dp.toPx(), center = Offset(cx, cy))
        drawCircle(accent, radius = 30.dp.toPx(), center = Offset(cx, cy), style = Stroke(width = 1.8.dp.toPx()))
        val nowLabel = "NOW"
        val nowStyle = MeridianType.Eyebrow.copy(color = accent)
        val nowMeasured = measurer.measure(nowLabel, nowStyle)
        drawText(measurer, nowLabel, topLeft = Offset(cx - nowMeasured.size.width / 2f, cy - 15.dp.toPx()), style = nowStyle)
        val clockStyle = MeridianType.CountdownCompact.copy(color = onSurface)
        val clockMeasured = measurer.measure(clock, clockStyle)
        drawText(measurer, clock, topLeft = Offset(cx - clockMeasured.size.width / 2f, cy + 3.dp.toPx()), style = clockStyle)

        // Tap ripple.
        rippleCenter?.let { rc ->
            if (ripple.value < 0.99f) {
                drawCircle(
                    color = accent.copy(alpha = (1f - ripple.value) * 0.65f),
                    radius = (10f + ripple.value * 58f).dp.toPx(), center = rc,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        placed.forEach { (node, pos) ->
            val r = (node.radiusDp * density.density).coerceAtLeast(3f)
            drawCircle(node.color.copy(alpha = 0.13f), radius = r * 2.1f, center = pos)
            drawCircle(node.color.copy(alpha = 0.22f), radius = r * 1.45f, center = pos)
            drawCircle(node.color, radius = r, center = pos)
            drawCircle(onSurface.copy(alpha = 0.45f), radius = r, center = pos, style = Stroke(width = 1.dp.toPx()))
            if (node.isCluster) {
                val text = node.events.size.toString()
                val style = MeridianType.Eyebrow.copy(color = MeridianColors.Void)
                val m = measurer.measure(text, style)
                drawText(measurer, text, topLeft = Offset(pos.x - m.size.width / 2f, pos.y - m.size.height / 2f), style = style)
            } else if (node.events.first().importance >= 5) {
                drawCircle(accent, radius = r + 4.dp.toPx(), center = pos, style = Stroke(width = 1.2.dp.toPx()))
            }
            // Readable label pill for near/important events or clusters.
            if (node.events.first().importance >= 4 || node.isCluster || node.events.first().nextOccurrence(now) - now < 86_400_000L) {
                val caption = if (node.isCluster) "${node.events.size} events" else node.label
                val style = MeridianType.Caption.copy(color = onSurface)
                val m = measurer.measure(caption, style)
                val lx = pos.x + r + 6.dp.toPx()
                val ly = pos.y - m.size.height / 2f
                drawRoundRect(
                    color = surface.copy(alpha = 0.86f),
                    topLeft = Offset(lx - 4.dp.toPx(), ly - 2.dp.toPx()),
                    size = Size(m.size.width + 8.dp.toPx(), m.size.height + 4.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
                )
                drawText(measurer, caption, topLeft = Offset(lx, ly), style = style)
            }
        }
        RING_FRACTIONS.forEachIndexed { idx, frac ->
            val r = maxR * frac
            val label = RING_LABELS[idx]
            val style = MeridianType.Eyebrow.copy(color = onSurfaceVariant)
            val measured = measurer.measure(label, style)
            drawText(measurer, label, topLeft = Offset(cx + 6.dp.toPx(), cy - r - measured.size.height / 2f), style = style)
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
        val angleDeg = (kotlin.math.abs(seed) % 360L + (now / 86_400_000L % 7) * 7L) % 360L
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
            isCluster = group.size > 1,
            label = first.event.title.take(22)
        )
    }
}

private fun ringSpanDays(ring: Int): Long = when (ring) {
    0 -> 1L; 1 -> 7L; 2 -> 31L; 3 -> 365L; else -> 3650L
}
