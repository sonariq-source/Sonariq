package com.music.sonariq.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.music.sonariq.playback.PlaybackPosition
import com.music.sonariq.playback.VinylMath
import com.music.sonariq.sharedui.resources.*
import com.music.sonariq.ui.components.SoundlineGlyph
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val VinylEmerald = Color(0xFF1DB954)
private val VinylSeekGlideEasing = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private fun vinylFormatTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

/** The record's rotation, coasting to a stop when the spin target falls. */
@Composable
private fun rememberVinylRotation(isPlaying: Boolean): Float {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val spinTarget = if (isPlaying && !reduceAnimation) 1f else 0f
    val spin by androidx.compose.animation.core.animateFloatAsState(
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
    return rotation
}

/**
 * The designed label that stands in whenever a track has no usable
 * artwork: a deep emerald label with an emerald ring, the brand soundline
 * glyph and the app's name. The record is never blank.
 */
@Composable
private fun VinylFallbackLabel(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF0E3B24)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = VinylEmerald,
                radius = size.minDimension * 0.47f,
                style = Stroke(width = size.minDimension * 0.045f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = size.minDimension * 0.40f,
                style = Stroke(width = size.minDimension * 0.012f),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            SoundlineGlyph(color = VinylEmerald)
            Spacer(Modifier.height(3.dp))
            Text(
                text = "Sonariq",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * One real record: a near-black disc with concentric grooves and a light
 * sheen band, its artwork (or the designed fallback) as a centre label at
 * a real label proportion, and a spindle hole. The whole disc — grooves,
 * sheen and label together — turns as one rotating layer, so the spin is
 * visible at a glance. Shared by the portrait and landscape players,
 * parameterised only by the size its caller gives it.
 */
@Composable
internal fun VinylDisc(
    request: ImageRequest,
    rotation: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                shadowElevation = 24.dp.toPx()
                shape = CircleShape
                clip = false
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .graphicsLayer { rotationZ = rotation },
            contentAlignment = Alignment.Center,
        ) {
            // Grooves and sheen, drawn under the label.
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(color = Color(0xFF0B0B0E))
                val stroke = size.minDimension * 0.005f
                for (i in 0 until 14) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.06f + 0.02f * (i % 3)),
                        radius = size.minDimension * (0.205f + i * 0.020f),
                        style = Stroke(width = stroke),
                    )
                }
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = size.minDimension * 0.492f,
                    style = Stroke(width = stroke * 1.8f),
                )
                // The sheen: a soft light band across the disc. Because it
                // turns with the record, the spin reads even from across
                // the room.
                withTransform({ rotate(28f, center) }) {
                    drawRect(
                        color = Color.White.copy(alpha = 0.075f),
                        topLeft = Offset(size.width * 0.30f, -size.height * 0.1f),
                        size = Size(size.width * 0.16f, size.height * 1.2f),
                    )
                    drawRect(
                        color = Color.White.copy(alpha = 0.04f),
                        topLeft = Offset(size.width * 0.52f, -size.height * 0.1f),
                        size = Size(size.width * 0.07f, size.height * 1.2f),
                    )
                }
            }
            // The centre label, crossfading on a track change.
            Box(
                modifier = Modifier
                    .fillMaxSize(VinylMath.LABEL_FRACTION)
                    .clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Crossfade(targetState = request, animationSpec = tween(320), label = "vinylLabel") { shown ->
                    var loaded by remember(shown) { mutableStateOf(false) }
                    var failed by remember(shown) { mutableStateOf(false) }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (VinylMath.useFallbackLabel(hasArtwork = !failed, artworkLoaded = loaded)) {
                            VinylFallbackLabel(Modifier.fillMaxSize())
                        }
                        if (!failed) {
                            AsyncImage(
                                model = shown,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                onSuccess = { loaded = true },
                                onError = { failed = true; loaded = false },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
            // The spindle hole, over the label's centre.
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(color = Color(0xFF0B0B0E), radius = size.minDimension * 0.030f)
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = size.minDimension * 0.011f)
            }
        }
    }
}

/**
 * The record with its full circular progress ring: an emerald progress
 * stroke and playhead dot over a subtle track ring, starting at twelve
 * o'clock. A tap on the ring glides the drawn playhead to the touch over
 * a short tween before the seek lands; a drag follows the finger and
 * seeks on release.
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
    val rotation = rememberVinylRotation(isPlaying)
    val scope = rememberCoroutineScope()
    var glide by remember { mutableStateOf<Float?>(null) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    var sizePx by remember { mutableStateOf(Size.Zero) }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .onSizeChanged { sizePx = Size(it.width.toFloat(), it.height.toFloat()) }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val dx = offset.x - size.width / 2f
                    val dy = offset.y - size.height / 2f
                    val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                    val ringRadius = size.width / 2f - 7.dp.toPx()
                    if (kotlin.math.abs(radius - ringRadius) > 30.dp.toPx()) return@detectTapGestures
                    val target = VinylMath.fractionForPoint(dx, dy)
                    if (reduceAnimation) {
                        onSeekFraction(target)
                    } else {
                        scope.launch {
                            val start = glide ?: VinylMath.fraction(position.positionMs, durationMs)
                            val anim = androidx.compose.animation.core.Animatable(start)
                            anim.animateTo(
                                target,
                                androidx.compose.animation.core.tween(260, easing = VinylSeekGlideEasing),
                            ) { glide = value }
                            glide = null
                            onSeekFraction(target)
                        }
                    }
                }
            }
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val dx = offset.x - size.width / 2f
                        val dy = offset.y - size.height / 2f
                        val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                        val ringRadius = size.width / 2f - 7.dp.toPx()
                        if (kotlin.math.abs(radius - ringRadius) <= 30.dp.toPx()) {
                            dragFraction = VinylMath.fractionForPoint(dx, dy)
                        }
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeekFraction(it) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                ) { change, _ ->
                    if (dragFraction != null) {
                        dragFraction = VinylMath.fractionForPoint(
                            change.position.x - size.width / 2f,
                            change.position.y - size.height / 2f,
                        )
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        VinylDisc(
            request = request,
            rotation = rotation,
            modifier = Modifier.fillMaxSize().padding(14.dp),
        )
        Canvas(Modifier.fillMaxSize()) {
            val live = VinylMath.fraction(position.positionMs, durationMs)
            val shownFraction = dragFraction ?: glide ?: live
            val stroke = 4.dp.toPx()
            val inset = stroke / 2f + 5.dp.toPx()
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
            if (shownFraction > 0f) {
                drawArc(
                    color = VinylEmerald,
                    startAngle = -90f,
                    sweepAngle = VinylMath.sweepDegrees(shownFraction),
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            val (px, py) = VinylMath.pointForFraction(shownFraction, arcSize.width / 2f)
            drawCircle(
                color = VinylEmerald,
                radius = 6.dp.toPx(),
                center = Offset(size.width / 2f + px, size.height / 2f + py),
            )
        }
    }
}

/** Elapsed and total times, read in this leaf so the ticking playhead recomposes nothing above it. */
@Composable
private fun VinylTimes(position: PlaybackPosition, durationMs: Long, modifier: Modifier = Modifier) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = vinylFormatTime(position.positionMs),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
        )
        Text(
            text = vinylFormatTime(durationMs),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.68f),
        )
    }
}

// ---------------------------------------------------------------------------
// The full-screen vinyl player page (portrait).
//
// A real record, centred horizontally in the upper-middle of the screen
// at about 86% of the screen width, ringed by the full circular progress
// ring. Under it: the elapsed/total times, then the bottom stack —
// artist, title, a glass pill (favourite | menu) and the transport row.
// The side rails of the earlier layout fought the centred record, so the
// lyrics, queue, shuffle and repeat actions now sit in one compact row
// under the transport, beside a horizontal volume bar. Opening lyrics or
// the queue simply shrinks the record toward the top and the panel takes
// the middle; the bottom stack stays where it was.
// ---------------------------------------------------------------------------

@Composable
internal fun VinylPlayerScreen(
    request: ImageRequest,
    trackKey: String,
    title: String,
    artist: String,
    position: PlaybackPosition,
    durationMs: Long,
    isPlaying: Boolean,
    isLoading: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    showLike: Boolean,
    liked: Boolean,
    hideVolumeBar: Boolean,
    volumeLevel: () -> Float,
    paletteColors: List<Color>,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    backdrop: @Composable () -> Unit,
    panelContent: @Composable () -> Unit,
    overlays: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val panelOpen = lyricsOpen || queueOpen

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        backdrop()
        if (!reduceAnimation && !reduceDynamicBlur) {
            VinylSmokeDrift(colors = paletteColors, modifier = Modifier.fillMaxSize())
        }
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(panelOpen) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                if (!panelOpen && total < -48.dp.toPx()) onToggleLyrics()
                                if (panelOpen && total > 48.dp.toPx()) {
                                    if (lyricsOpen) onToggleLyrics() else onToggleQueue()
                                }
                            },
                        ) { _, dragAmount -> total += dragAmount }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val fullDiscDp = with(density) {
                    VinylMath.centredDiscGeometry(
                        widthPx = maxWidth.toPx(),
                        heightPx = maxHeight.toPx(),
                        verticalReservePx = with(density) { 30.dp.toPx() },
                        ringGapPx = with(density) { 7.dp.toPx() },
                    ).ringDiameter.toDp()
                }
                val discDp by animateDpAsState(
                    targetValue = if (panelOpen) minOf(fullDiscDp, 132.dp) else fullDiscDp,
                    animationSpec = if (reduceAnimation) tween(120) else tween(420),
                    label = "vinylDiscSize",
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    VinylRecord(
                        request = request,
                        position = position,
                        durationMs = durationMs,
                        isPlaying = isPlaying && position.advancing,
                        onSeekFraction = onSeekFraction,
                        modifier = Modifier.size(discDp),
                    )
                    if (!panelOpen) {
                        VinylTimes(
                            position = position,
                            durationMs = durationMs,
                            modifier = Modifier.width(discDp).padding(horizontal = 6.dp),
                        )
                    }
                }
            }
            if (panelOpen) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1.4f)
                        .padding(vertical = 8.dp),
                ) { panelContent() }
            }
            // Bottom stack: artist, title, glass pill, transport, actions.
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(percent = 50))
                        .background(Color.White.copy(alpha = 0.10f))
                        .glassEdge(RoundedCornerShape(percent = 50))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showLike) {
                        IconButton(onClick = onToggleLike) {
                            Icon(
                                imageVector = if (liked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = stringResource(
                                    if (liked) Res.string.remove_from_liked else Res.string.like,
                                ),
                                tint = if (liked) VinylEmerald else Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Box(
                            Modifier
                                .width(1.dp)
                                .height(22.dp)
                                .background(Color.White.copy(alpha = 0.25f)),
                        )
                    }
                    IconButton(onClick = onOpenMenu) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(Res.string.more),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onPrevious, enabled = previousEnabled) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_player_previous),
                            contentDescription = stringResource(Res.string.widget_previous),
                            tint = if (previousEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(VinylEmerald),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color(0xFF04140B),
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(30.dp),
                            )
                        } else {
                            IconButton(onClick = onPlayPause, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    painter = painterResource(
                                        if (isPlaying) Res.drawable.ic_player_pause else Res.drawable.ic_player_play,
                                    ),
                                    contentDescription = stringResource(
                                        if (isPlaying) Res.string.pause else Res.string.play,
                                    ),
                                    tint = Color(0xFF04140B),
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }
                    }
                    IconButton(onClick = onNext, enabled = nextEnabled) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_player_next),
                            contentDescription = stringResource(Res.string.widget_next),
                            tint = if (nextEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                // The compact actions row that replaced the side rails.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VinylRailButton(
                        highlighted = lyricsOpen,
                        contentDescription = stringResource(
                            if (lyricsOpen) Res.string.close_lyrics else Res.string.open_lyrics,
                        ),
                        onClick = onToggleLyrics,
                    ) {
                        Icon(
                            imageVector = com.music.sonariq.ui.icons.SonariqIcons.LyricsQuote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    VinylRailButton(
                        highlighted = queueOpen,
                        contentDescription = stringResource(Res.string.up_next),
                        onClick = onToggleQueue,
                    ) {
                        Icon(
                            imageVector = com.music.sonariq.ui.icons.SonariqIcons.Queue,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    VinylRailButton(
                        highlighted = shuffleEnabled,
                        contentDescription = stringResource(
                            if (shuffleEnabled) Res.string.shuffle_on else Res.string.shuffle_off,
                        ),
                        onClick = onToggleShuffle,
                    ) {
                        Icon(
                            imageVector = com.music.sonariq.ui.icons.SonariqIcons.Shuffle,
                            contentDescription = null,
                            tint = if (shuffleEnabled) VinylEmerald else Color.White,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    VinylRailButton(
                        highlighted = repeatMode != RepeatModes.OFF,
                        contentDescription = stringResource(
                            when (repeatMode) {
                                RepeatModes.ONE -> Res.string.repeat_one
                                RepeatModes.ALL -> Res.string.repeat_all
                                else -> Res.string.repeat_off
                            },
                        ),
                        onClick = onCycleRepeat,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (repeatMode != RepeatModes.ONE) {
                                Icon(
                                    imageVector = com.music.sonariq.ui.icons.SonariqIcons.Repeat,
                                    contentDescription = null,
                                    tint = if (repeatMode != RepeatModes.OFF) VinylEmerald else Color.White,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            if (repeatMode == RepeatModes.ONE) {
                                Text(
                                    text = "1",
                                    color = VinylEmerald,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    if (!hideVolumeBar) {
                        VinylVolumeBar(
                            level = volumeLevel,
                            onChange = onVolumeChange,
                            onChangeFinished = onVolumeChangeFinished,
                            modifier = Modifier.width(96.dp),
                        )
                    }
                }
            }
        }
        overlays()
    }
}

/** One round glass button of the vinyl page's actions row. */
@Composable
private fun VinylRailButton(
    highlighted: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(
                if (highlighted) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.10f),
            )
            .glassEdge(CircleShape)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** The slow smoke drift behind the disc: two tinted blobs on one layer. */
@Composable
private fun VinylSmokeDrift(colors: List<Color>, modifier: Modifier = Modifier) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "vinylSmoke")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(24000, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "vinylSmokeDrift",
    )
    val first = colors.getOrNull(1) ?: Color(0xFF1DB954)
    val second = colors.getOrNull(2) ?: Color(0xFF0E3B24)
    Box(
        modifier = modifier.graphicsLayer {
            translationX = (drift - 0.5f) * 60.dp.toPx()
            translationY = (0.5f - drift) * 40.dp.toPx()
        },
    ) {
        Box(
            Modifier
                .size(340.dp)
                .offset(x = (-60).dp, y = 40.dp)
                .blur(70.dp)
                .clip(CircleShape)
                .background(first.copy(alpha = 0.30f)),
        )
        Box(
            Modifier
                .size(300.dp)
                .align(Alignment.BottomEnd)
                .offset(x = 60.dp, y = 40.dp)
                .blur(80.dp)
                .clip(CircleShape)
                .background(second.copy(alpha = 0.26f)),
        )
    }
}

/** The compact horizontal volume bar in the actions row. */
@Composable
private fun VinylVolumeBar(
    level: () -> Float,
    onChange: (Float) -> Unit,
    onChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableStateOf(0f) }
    Box(
        modifier = modifier
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        if (widthPx > 0f) onChange((offset.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = onChangeFinished,
                    onDragCancel = onChangeFinished,
                ) { change, _ ->
                    if (widthPx > 0f) {
                        onChange((change.position.x / widthPx).coerceIn(0f, 1f))
                        change.consume()
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (widthPx > 0f) {
                        onChange((offset.x / widthPx).coerceIn(0f, 1f))
                        onChangeFinished()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val current = level()
        Box(
            Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.White.copy(alpha = 0.22f)),
        )
        Box(
            Modifier
                .fillMaxWidth(current.coerceIn(0f, 1f))
                .height(5.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(VinylEmerald),
        )
    }
}
