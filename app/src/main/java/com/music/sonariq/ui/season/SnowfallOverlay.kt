package com.music.sonariq.ui.season

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Gentle falling snow, drawn as one canvas over whatever sits beneath it.
 *
 * The flakes are fixed pseudo-random citizens — seeded once, remembered for
 * the life of the overlay — each with its own depth: far flakes are small,
 * faint and slow, near ones larger and quicker, and every flake sways on its
 * own slow sine as it falls. The clock is a frame loop writing a float that
 * is read only inside the draw block, so a ticking snowfall invalidates the
 * draw of this canvas and nothing else — no recomposition, ever. Callers
 * decide when snow exists at all (season, toggles, television); this only
 * ever draws it.
 */
@Composable
fun SnowfallOverlay(modifier: Modifier = Modifier, flakeCount: Int = 42) {
    val flakes = remember(flakeCount) {
        val random = Random(20261201)
        List(flakeCount) {
            Flake(
                x0 = random.nextFloat(),
                y0 = random.nextFloat(),
                depth = 0.35f + random.nextFloat() * 0.65f,
                phase = random.nextFloat() * 6.28318f,
                swayHz = 0.05f + random.nextFloat() * 0.10f,
            )
        }
    }
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                timeSec += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    Canvas(modifier) {
        val t = timeSec
        val span = size.height + 48.dp.toPx()
        for (flake in flakes) {
            val speedPx = (12f + 26f * flake.depth).dp.toPx()
            val y = (flake.y0 * span + t * speedPx) % span - 24.dp.toPx()
            val x = flake.x0 * size.width +
                sin(t * flake.swayHz * 6.28318f + flake.phase) * (10f * flake.depth).dp.toPx()
            drawCircle(
                color = Color.White.copy(alpha = 0.25f + 0.55f * flake.depth),
                radius = (0.8f + 1.9f * flake.depth).dp.toPx(),
                center = Offset(x, y),
            )
        }
    }
}

private data class Flake(
    val x0: Float,
    val y0: Float,
    val depth: Float,
    val phase: Float,
    val swayHz: Float,
)
