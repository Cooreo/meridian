package app.meridian.calendar.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.meridian.calendar.voice.VoiceLine
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fluid voice blob. The radius is modulated by the live audio amplitude from the
 * TTS playback session (with a deterministic speech envelope fallback).
 * Dismiss with a single tap; no confirmation and no blocking of subsequent input.
 */
@Composable
fun BlobOverlay(
    line: VoiceLine,
    amplitude: Float,
    onDismiss: () -> Unit
) {
    val motionMs = rememberMotionMs()
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, animationSpec = tween(if (motionMs == 0) 0 else 260)) }
    BackHandler(onBack = onDismiss)

    var subtitle by remember(line) { mutableStateOf(line.subtitle) }
    LaunchedEffect(line) {
        // Synchronize subtitle reveal with the opening of the spoken line.
        subtitle = ""
        delay(if (motionMs == 0) 0 else 90)
        subtitle = line.subtitle
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(120.dp))
            Canvas(Modifier.fillMaxWidth().height(300.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val base = (minOf(size.width, size.height) * 0.27f * appear.value).coerceAtLeast(1f)
                val t = System.nanoTime() / 1_000_000_000f
                val motionScale = if (motionMs == 0) 0.15f else 1f
                val energy = (amplitude.coerceIn(0f, 1f) * 0.24f + 0.04f) * motionScale
                val glow = Brush.radialGradient(
                    listOf(
                        MeridianColors.Accent.copy(alpha = 0.20f + amplitude * 0.20f),
                        Color.Transparent
                    ), center = Offset(cx, cy), radius = (base * 2.3f).coerceAtLeast(1f)
                )
                drawCircle(brush = glow, radius = (base * 2.3f).coerceAtLeast(1f), center = Offset(cx, cy))
                drawCircle(
                    color = MeridianColors.Accent.copy(alpha = 0.18f),
                    radius = base * 1.42f, center = Offset(cx, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawCircle(
                    color = MeridianColors.Accent.copy(alpha = 0.10f),
                    radius = base * 1.72f, center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )
                val points = 48
                val path = Path()
                val coordinates = Array(points) { i ->
                    val angle = 2f * PI.toFloat() * i / points
                    val wave =
                        sin(angle * 3f + t * 1.4f) * 0.055f +
                        cos(angle * 5f - t * 1.9f) * 0.038f +
                        sin(angle * 7f + t * 2.6f) * 0.020f
                    val r = base * (1f + wave * (0.5f + amplitude * 1.5f) * motionScale + energy * sin(angle * 2f + t * 3f))
                    Offset(cx + cos(angle) * r, cy + sin(angle) * r)
                }
                // Smooth closed Catmull-Rom approximation via quadratic midpoints.
                val firstMid = Offset(
                    (coordinates[points - 1].x + coordinates[0].x) / 2f,
                    (coordinates[points - 1].y + coordinates[0].y) / 2f
                )
                path.moveTo(firstMid.x, firstMid.y)
                for (i in 0 until points) {
                    val cur = coordinates[i]
                    val next = coordinates[(i + 1) % points]
                    path.quadraticTo(cur.x, cur.y, (cur.x + next.x) / 2f, (cur.y + next.y) / 2f)
                }
                path.close()
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(
                        listOf(
                            MeridianColors.Accent.copy(alpha = 0.30f),
                            MeridianColors.GraphiteLight.copy(alpha = 0.92f),
                            MeridianColors.Navy.copy(alpha = 0.95f)
                        ),
                        start = Offset(cx - base, cy - base), end = Offset(cx + base, cy + base)
                    )
                )
                drawPath(path, color = MeridianColors.Accent.copy(alpha = 0.65f), style = Stroke(width = 1.6.dp.toPx()))
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.Normal,
                textAlign = TextAlign.Center,
                lineHeight = 25.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(36.dp))
            Text(
                text = "Tap to continue",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                letterSpacing = 1.4.sp
            )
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
