package dev.decryptic.ui

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.decryptic.R
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val DURATION = 4.5f // seconds
private const val PIECES = 150
private const val GRAVITY = 0.05f // screen heights per second²

/** One piece of confetti; positions and speeds are in fractions of the screen. */
private class Piece(random: Random) {
    val x0 = random.nextFloat()
    val y0 = -0.02f - random.nextFloat() * 0.35f
    val vy = 0.10f + random.nextFloat() * 0.15f
    val drift = (random.nextFloat() - 0.5f) * 0.06f
    val swayAmp = 0.01f + random.nextFloat() * 0.025f
    val swaySpeed = 2f + random.nextFloat() * 3f
    val phase = random.nextFloat() * 6.28f
    val angle = random.nextFloat() * 360f
    val spin = (random.nextFloat() - 0.5f) * 540f
    val flip = 3f + random.nextFloat() * 6f
    val width = 6f + random.nextFloat() * 5f // dp
    val height = 9f + random.nextFloat() * 8f // dp
    val round = random.nextFloat() < 0.25f
    val color = random.nextInt(COLORS.size)
}

private val COLORS = listOf(
    Color(0xFFFFC94A), Color(0xFFE53935), Color(0xFF43A047), Color(0xFF1E88E5),
    Color(0xFF8E24AA), Color(0xFFFF7043), Color(0xFF26C6DA), Color(0xFFFFFFFF),
)

/**
 * Confetti over the screen and a word of congratulations, for a few seconds each time [trigger] goes up
 * (nothing while it's 0). Draws only: it never takes taps or focus. With animations turned off in the
 * system settings, only the congratulations show.
 */
@Composable
fun Celebration(trigger: Int, modifier: Modifier = Modifier) {
    if (trigger == 0) return
    key(trigger) {
        var running by remember { mutableStateOf(true) }
        if (running) Burst(modifier) { running = false }
    }
}

@Composable
private fun Burst(modifier: Modifier, onFinished: () -> Unit) {
    val context = LocalContext.current
    val still = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val pieces = remember { Random(System.nanoTime()).let { r -> List(PIECES) { Piece(r) } } }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        if (still) {
            t = 1f
            delay((DURATION * 1000).toLong())
        } else {
            val start = withFrameNanos { it }
            while (t < DURATION) t = (withFrameNanos { it } - start) / 1e9f
        }
        onFinished()
    }
    // Fades in quickly and out over the last moment. Read only while drawing, so each frame redraws
    // without composing anything again.
    fun fade() = (minOf(t / 0.25f, 1f) * ((DURATION - t) / 0.8f)).coerceIn(0f, 1f)

    Box(modifier.fillMaxSize()) {
        if (!still) {
            Canvas(Modifier.fillMaxSize().testTag("confetti")) {
                val fade = fade()
                val w = size.width
                val h = size.height
                for (p in pieces) {
                    val y = (p.y0 + p.vy * t + 0.5f * GRAVITY * t * t) * h
                    if (y < -40f || y > h + 40f) continue
                    val x = (p.x0 + p.drift * t + sin(p.swaySpeed * t + p.phase) * p.swayAmp) * w
                    // Tumbling: the piece's width shrinks and grows as it turns over.
                    val pw = p.width.dp.toPx() * (0.25f + 0.75f * abs(cos(p.flip * t + p.phase)))
                    val ph = p.height.dp.toPx()
                    val color = COLORS[p.color].copy(alpha = fade)
                    if (p.round) {
                        drawCircle(color, radius = pw / 1.6f, center = Offset(x, y))
                    } else {
                        rotate(p.angle + p.spin * t, pivot = Offset(x, y)) {
                            drawRect(color, topLeft = Offset(x - pw / 2, y - ph / 2), size = Size(pw, ph))
                        }
                    }
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { alpha = fade() }
                .shadow(12.dp, RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp))
                .padding(horizontal = 32.dp, vertical = 20.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag("celebration"),
        ) {
            Text(
                stringResource(R.string.solved_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                stringResource(R.string.solved_text),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
