package com.music.sonariq.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.music.sonariq.playback.PlaybackPosition
import com.music.sonariq.playback.VinylMath

/**
 * The vinyl face of the player: the cover as a record that turns while the
 * music plays and eases to a stop when it pauses, ringed by the track's
 * progress. Dragging or tapping on the ring seeks — the angle around the
 * centre is the fraction through the track (see [VinylMath]).
 *
 * The spin is a frame loop writing a float that is read only in a graphics
 * layer, so a turning record invalidates its own layer and nothing else.
 * The playhead is read here, in this small subtree, for the ring alone.
 */
@Composable
internal fun VinylRecord(
    request: ImageRequest,
    position: PlaybackPosition,
    durationMs: Long,
    isPlaying: Boolean,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val spinTarget = if (isPlaying && !reduceAnimation) 1f else 0f
    val spin by animateFloatAsState(
        targetValue = spinTarget,
        animationSpec = tween(1400),
        label = "vinylSpin",
    )
    var rotation by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dtMs = (now - last) / 1_000_000f
                last = now
                if (spin > 0f) {
                    rotation = (rotation + dtMs / 1000f * VinylMath.DEGREES_PER_SECOND * spin) % 360f
                }
            }
        }
    }
    var sizePx by remember { mutableStateOf(Size.Zero) }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    // Only the ring's neighbourhood seeks; the middle of the
                    // record is left to the gestures the page already has.
                    val dx = offset.x - centre.x
                    val dy = offset.y - centre.y
                    val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                    if (radius > size.width * 0.36f) {
                        onSeekFraction(VinylMath.fractionForPoint(dx, dy))
                    }
                }
            }
            .pointerInput(durationMs) {
                detectDragGestures { change, _ ->
                    val centre = Offset(size.width / 2f, size.height / 2f)
                    val dx = change.position.x - centre.x
                    val dy = change.position.y - centre.y
                    val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                    if (radius > size.width * 0.36f) {
                        onSeekFraction(VinylMath.fractionForPoint(dx, dy))
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        // The record: cover art clipped to a disc, dark grooves at its rim,
        // turning with the music.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .clip(CircleShape)
                .graphicsLayer { rotationZ = rotation },
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(Modifier.fillMaxSize()) {
                val stroke = size.minDimension * 0.012f
                drawCircle(
                    color = Color.Black.copy(alpha = 0.35f),
                    radius = size.minDimension * 0.485f,
                    style = Stroke(width = stroke),
                )
                drawCircle(
                    color = Color.Black.copy(alpha = 0.22f),
                    radius = size.minDimension * 0.40f,
                    style = Stroke(width = stroke),
                )
                // The label hole at the centre.
                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = size.minDimension * 0.045f,
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.85f),
                    radius = size.minDimension * 0.016f,
                )
            }
        }
        // The progress ring, drawn over the rim. Its fraction is read here
        // so the ticking playhead recomposes this leaf and nothing above it.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { sizePx = Size(it.width.toFloat(), it.height.toFloat()) },
        ) {
            val fraction = VinylMath.fraction(position.positionMs, durationMs)
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (fraction > 0f) {
                drawArc(
                    color = Color.White,
                    startAngle = -90f,
                    sweepAngle = VinylMath.sweepDegrees(fraction),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
    }
}
