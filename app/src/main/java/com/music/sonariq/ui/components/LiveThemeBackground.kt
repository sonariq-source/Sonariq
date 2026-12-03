package com.music.sonariq.ui.components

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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import com.music.sonariq.data.settings.LiveTheme
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * The animated background a [LiveTheme] draws: one canvas, one frame loop,
 * and a particle budget fixed by the theme itself (see [LiveTheme.particleCap]).
 *
 * The clock is a float read only inside the draw block, so a tick invalidates
 * this canvas and nothing else — the same arrangement as the December
 * snowfall this generalises. The loop idles while the app is not resumed
 * (backgrounded or screen off), and callers never compose it at all under
 * reduced motion or on a television.
 */
@Composable
fun LiveThemeBackground(theme: LiveTheme, modifier: Modifier = Modifier) {
    // Monochrome structure (beta18): coloured live themes are inactive —
    // only the white Snow theme may still render. Every other stored
    // choice draws nothing until a future structure restores them. The
    // picker is hidden in Settings; the themes themselves are kept.
    if (theme != LiveTheme.SNOW) return
    if (theme == LiveTheme.OFF) return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val particles = remember(theme) {
        val random = Random(7101)
        List(theme.particleCap) {
            LiveParticle(
                x0 = random.nextFloat(),
                y0 = random.nextFloat(),
                depth = 0.3f + random.nextFloat() * 0.7f,
                phase = random.nextFloat() * 6.28318f,
                speed = 0.6f + random.nextFloat() * 0.8f,
            )
        }
    }
    var timeSec by remember(theme) { mutableFloatStateOf(0f) }
    LaunchedEffect(theme) {
        var last = withFrameNanos { it }
        while (true) {
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                delay(250)
                last = withFrameNanos { it }
                continue
            }
            withFrameNanos { now ->
                timeSec += (now - last) / 1_000_000_000f
                last = now
            }
        }
    }
    val tint = remember(theme) { Color(theme.tintArgb.toInt()) }
    Canvas(modifier) {
        val t = timeSec
        when (theme) {
            LiveTheme.SNOW -> drawFalling(t, particles, tint, speedScale = 0.05f, asStreaks = false, sway = 10f)
            LiveTheme.RAIN -> drawFalling(t, particles, tint, speedScale = 0.9f, asStreaks = true, sway = 0f)
            LiveTheme.SAKURA -> drawFalling(t, particles, tint, speedScale = 0.035f, asStreaks = false, sway = 26f)
            LiveTheme.SMOKE -> drawSmoke(t, particles, tint)
            LiveTheme.STARRY -> drawStarry(t, particles, tint)
            LiveTheme.AURORA -> drawGradientMotion(t, tint, secondary = Color(0xFF7A5CFF))
            LiveTheme.NEON -> drawGradientMotion(t, tint, secondary = Color(0xFF00E5FF))
            LiveTheme.OFF -> Unit
        }
    }
}

private data class LiveParticle(
    val x0: Float,
    val y0: Float,
    val depth: Float,
    val phase: Float,
    val speed: Float,
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFalling(
    t: Float,
    particles: List<LiveParticle>,
    tint: Color,
    speedScale: Float,
    asStreaks: Boolean,
    sway: Float,
) {
    val span = size.height + 60f
    for (p in particles) {
        val y = (p.y0 * span + t * speedScale * p.speed * span) % span - 30f
        val x = p.x0 * size.width + sin(t * 0.6f * p.speed + p.phase) * sway * p.depth
        if (asStreaks) {
            val len = 14f + 22f * p.depth
            drawLine(
                color = tint.copy(alpha = 0.16f + 0.30f * p.depth),
                start = Offset(x, y),
                end = Offset(x - len * 0.18f, y + len),
                strokeWidth = 1.2f + 1.2f * p.depth,
            )
        } else {
            drawCircle(
                color = tint.copy(alpha = 0.20f + 0.5f * p.depth),
                radius = (1.2f + 3.2f * p.depth) * (if (sway > 20f) 1.5f else 1f),
                center = Offset(x, y),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSmoke(
    t: Float,
    particles: List<LiveParticle>,
    tint: Color,
) {
    val span = size.height + 240f
    for (p in particles) {
        val y = size.height - ((p.y0 * span + t * 14f * p.speed) % span) + 120f
        val x = p.x0 * size.width + sin(t * 0.12f + p.phase) * 40f * p.depth
        val radius = 60f + 110f * p.depth
        drawCircle(color = tint.copy(alpha = 0.045f), radius = radius, center = Offset(x, y))
        drawCircle(color = tint.copy(alpha = 0.05f), radius = radius * 0.62f, center = Offset(x, y))
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStarry(
    t: Float,
    particles: List<LiveParticle>,
    tint: Color,
) {
    for (p in particles) {
        val twinkle = 0.5f + 0.5f * sin(t * (0.6f + p.speed) + p.phase)
        drawCircle(
            color = tint.copy(alpha = 0.15f + 0.6f * twinkle * p.depth),
            radius = 0.8f + 1.6f * p.depth,
            center = Offset(p.x0 * size.width, p.y0 * size.height),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGradientMotion(
    t: Float,
    primary: Color,
    secondary: Color,
) {
    val shift = (sin(t * 0.10f) * 0.5f + 0.5f)
    val shift2 = (sin(t * 0.07f + 1.7f) * 0.5f + 0.5f)
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                primary.copy(alpha = 0.14f + 0.10f * shift),
                secondary.copy(alpha = 0.05f + 0.12f * shift2),
                Color.Transparent,
            ),
            start = Offset(size.width * shift, 0f),
            end = Offset(size.width * (1f - shift2), size.height),
        ),
        size = Size(size.width, size.height),
    )
    // Two slow light bands crossing the field.
    for (band in 0..1) {
        val cx = ((t * (12f + band * 7f) + band * size.width * 0.6f) % (size.width * 1.6f)) - size.width * 0.3f
        drawCircle(
            color = (if (band == 0) primary else secondary).copy(alpha = 0.07f),
            radius = size.minDimension * 0.42f,
            center = Offset(cx, size.height * (0.3f + 0.35f * band)),
        )
    }
}
