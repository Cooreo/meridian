package app.meridian.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.meridian.calendar.voice.VoiceLine
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fluid voice blob. Radius is modulated by live audio amplitude from the TTS
 * playback session (with a deterministic speech envelope fallback). Dismiss
 * with a tap or the close chip; never blocks subsequent input.
 */
@Composable
fun BlobOverlay(
    line: VoiceLine,
    amplitude: Float,
    onDismiss: () -> Unit
) {
    val motionMs = rememberMotionMs()
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, animationSpec = tween(if (motionMs == 0) 0 else 320)) }
    BackHandler(onBack = onDismiss)

    var subtitle by remember(line) { mutableStateOf(line.subtitle) }
    LaunchedEffect(line) {
        subtitle = ""
        delay(if (motionMs == 0) 0 else 90)
        subtitle = line.subtitle
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.86f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(104.dp))
            Canvas(Modifier.fillMaxWidth().height(320.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                // Strictly positive radii: Android RadialGradient throws on radius <= 0.
                val base = (minOf(size.width, size.height) * 0.27f * appear.value.coerceIn(0.01f, 1f))
                    .coerceAtLeast(1f)
                val t = System.nanoTime() / 1_000_000_000f
                val motionScale = if (motionMs == 0) 0.12f else 1f
                val energy = (amplitude.coerceIn(0f, 1f) * 0.28f + 0.03f) * motionScale

                val glowRadius = (base * 2.7f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(
                            MeridianColors.Amber.copy(alpha = 0.22f + amplitude * 0.18f),
                            MeridianColors.Amber.copy(alpha = 0.06f),
                            Color.Transparent
                        ), center = Offset(cx, cy), radius = glowRadius
                    ),
                    radius = glowRadius, center = Offset(cx, cy)
                )
                drawCircle(
                    color = MeridianColors.Amber.copy(alpha = 0.16f),
                    radius = base * 1.44f, center = Offset(cx, cy), style = Stroke(width = 1.2.dp.toPx())
                )
                drawCircle(
                    color = MeridianColors.Blue.copy(alpha = 0.11f),
                    radius = base * 1.78f, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx())
                )
                // Orbiting light specks.
                listOf(0f, 2.1f, 4.2f).forEachIndexed { i, offset ->
                    val a = t * (0.35f + i * 0.1f) * motionScale + offset
                    val rr = base * (1.44f + i * 0.17f)
                    drawCircle(
                        color = if (i == 1) MeridianColors.Blue else MeridianColors.AmberBright,
                        radius = (3f + amplitude * 3f).coerceAtLeast(1f),
                        center = Offset(cx + cos(a) * rr, cy + sin(a) * rr)
                    )
                }

                val points = 56
                fun fluidPath(phase: Float, amplitudeFactor: Float): Path {
                    val coords = Array(points) { i ->
                        val angle = 2f * PI.toFloat() * i / points
                        val wave =
                            sin(angle * 3f + t * 1.3f + phase) * 0.055f +
                            cos(angle * 5f - t * 1.8f + phase) * 0.036f +
                            sin(angle * 7f + t * 2.4f) * 0.022f +
                            cos(angle * 2f - t * 0.9f) * 0.025f
                        val r = base * (1f + wave * (0.55f + amplitude * 1.7f) * motionScale * amplitudeFactor +
                            energy * sin(angle * 2f + t * 3f) * amplitudeFactor)
                        Offset(cx + cos(angle) * r, cy + sin(angle) * r)
                    }
                    val path = Path()
                    val firstMid = Offset(
                        (coords[points - 1].x + coords[0].x) / 2f,
                        (coords[points - 1].y + coords[0].y) / 2f
                    )
                    path.moveTo(firstMid.x, firstMid.y)
                    for (i in 0 until points) {
                        val cur = coords[i]
                        val next = coords[(i + 1) % points]
                        path.quadraticTo(cur.x, cur.y, (cur.x + next.x) / 2f, (cur.y + next.y) / 2f)
                    }
                    path.close()
                    return path
                }
                val outer = fluidPath(1.1f, 0.65f)
                drawPath(outer, color = MeridianColors.Amber.copy(alpha = 0.12f))
                drawPath(outer, color = MeridianColors.Amber.copy(alpha = 0.32f), style = Stroke(width = 1.dp.toPx()))
                val main = fluidPath(0f, 1f)
                drawPath(
                    path = main,
                    brush = Brush.linearGradient(
                        listOf(
                            MeridianColors.Amber.copy(alpha = 0.42f),
                            MeridianColors.SurfaceElevated.copy(alpha = 0.95f),
                            MeridianColors.Void.copy(alpha = 0.98f)
                        ),
                        start = Offset(cx - base, cy - base), end = Offset(cx + base, cy + base)
                    )
                )
                drawPath(main, color = MeridianColors.AmberBright.copy(alpha = 0.72f), style = Stroke(width = 1.8.dp.toPx()))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = subtitle,
                style = MeridianType.Title.copy(color = MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier
                    .clickable { onDismiss() }
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(999.dp))
                    .padding(horizontal = 18.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tap anywhere to continue", style = MeridianType.Eyebrow.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
            }
        }
    }
}

/** Smoothly interpolated amplitude for the blob. */
@Composable
fun rememberAmplitude(target: Float): Float {
    val state = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(target) {
        val anim = Animatable(state.floatValue)
        anim.animateTo(target, animationSpec = tween(90))
        state.floatValue = anim.value
    }
    return if (rememberMotionMs() == 0) target else state.floatValue
}
