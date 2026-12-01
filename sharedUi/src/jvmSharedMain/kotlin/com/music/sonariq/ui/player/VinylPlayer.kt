package com.music.sonariq.ui.player

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.blur
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.music.sonariq.sharedui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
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

// ---------------------------------------------------------------------------
// The full-screen vinyl player page (portrait).
//
// A giant disc anchored at the screen's top-left corner — only a quarter
// of it is on screen — with the cover as its label. Only the label turns
// (the grooves are concentric, so their turning would be invisible), at
// the slow 3 revolutions per minute in [VinylMath], coasting to a stop on
// pause. The time bar rides the disc's rim as an arc pulled close to both
// screen edges; the elapsed numeral travels along it and the total sits
// at its far end. A left rail carries lyrics, queue, shuffle and repeat;
// a vertical volume slider sits at the right; the bottom-centre stack is
// artist, title, a glass pill (favourite | menu) and the transport row.
//
// The lyrics state is one morph value: the disc slides up until only a
// curved rim remains at the top, the arc becomes a symmetric arc centred
// at the top, the lyrics take the middle and the bottom stack stays.
// ---------------------------------------------------------------------------

private val VinylMorphEasing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.8f, 0.25f, 1f)
private val VinylSeekGlideEasing = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
private val VinylEmerald = Color(0xFF1DB954)

private fun vinylFormatTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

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

    // The one morph value the whole page follows: 0 disc, 1 lyrics/queue.
    val morph by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (panelOpen) 1f else 0f,
        animationSpec = if (reduceAnimation) {
            androidx.compose.animation.core.tween(120)
        } else {
            androidx.compose.animation.core.tween(520, easing = VinylMorphEasing)
        },
        label = "vinylMorph",
    )

    // Open: the disc rolls in from the left edge on a spring.
    val rollIn = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduceAnimation) rollIn.snapTo(1f) else {
            rollIn.animateTo(
                1f,
                androidx.compose.animation.core.spring(
                    dampingRatio = 0.78f,
                    stiffness = androidx.compose.animation.core.Spring.StiffnessLow,
                ),
            )
        }
    }

    // Track change: the disc slides out diagonally toward the top-left
    // until hidden, the label swaps while it is gone, then it rolls back.
    val swap = remember { androidx.compose.animation.core.Animatable(0f) }
    var shownRequest by remember { mutableStateOf(request) }
    var shownKey by remember { mutableStateOf(trackKey) }
    LaunchedEffect(trackKey) {
        if (trackKey == shownKey) return@LaunchedEffect
        if (reduceAnimation) {
            shownRequest = request
            shownKey = trackKey
            return@LaunchedEffect
        }
        swap.animateTo(1f, androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        shownRequest = request
        shownKey = trackKey
        swap.animateTo(0f, androidx.compose.animation.core.tween(520, easing = VinylMorphEasing))
    }

    // The label's slow turn, with the same coast-to-stop as the record.
    val spinTarget = if (isPlaying && !reduceAnimation) 1f else 0f
    val spin by androidx.compose.animation.core.animateFloatAsState(
        targetValue = spinTarget,
        animationSpec = androidx.compose.animation.core.tween(1400),
        label = "vinylLabelSpin",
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

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        backdrop()
        // Smoke: two soft artwork-tinted blobs drifting slowly behind the
        // disc on one repeating translation — a single graphics layer, no
        // per-frame full-screen redraw. Frozen for reduced motion, reduced
        // blur, or while a panel is up.
        if (!reduceAnimation && !reduceDynamicBlur) {
            VinylSmokeDrift(colors = paletteColors, modifier = Modifier.fillMaxSize())
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }
            val geometry = remember(widthPx, heightPx) {
                VinylMath.arcGeometry(
                    widthPx = widthPx,
                    heightPx = heightPx,
                    edgeMarginPx = with(density) { 14.dp.toPx() },
                    arcGapPx = with(density) { 18.dp.toPx() },
                    textGapPx = with(density) { 14.dp.toPx() },
                    lyricsRimYPx = with(density) { 110.dp.toPx() },
                )
            }
            val (centreX, centreY) = VinylMath.centreAt(geometry, morph)
            val discSizeDp = with(density) { (geometry.discRadius * 2f).toDp() }
            val labelSizeDp = with(density) { (geometry.discRadius * 2f * VinylMath.LABEL_FRACTION).toDp() }
            val swapShift = (geometry.discRadius + with(density) { 40.dp.toPx() }) / kotlin.math.sqrt(2f) * swap.value
            val openShift = (1f - rollIn.value) * -widthPx * 0.6f

            // Swipe up on empty space opens the lyrics; swipe down returns.
            // Only the disc region carries it, so the panel's own scrolling
            // and the controls keep their gestures.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { geometry.lyricsRimY.toDp() } + 120.dp)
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
            )
            // The disc itself: static grooves under a rotating label.
            Box(
                modifier = Modifier
                    .size(discSizeDp)
                    .offset {
                        androidx.compose.ui.unit.IntOffset(
                            (centreX - geometry.discRadius + openShift - swapShift).toInt(),
                            (centreY - geometry.discRadius - swapShift).toInt(),
                        )
                    }
                    .graphicsLayer {
                        shadowElevation = 24.dp.toPx()
                        shape = CircleShape
                        clip = false
                    },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(color = Color(0xFF0B0B0E))
                    val stroke = size.minDimension * 0.006f
                    for (i in 0 until 7) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.05f + 0.012f * (i % 3)),
                            radius = size.minDimension * (0.435f + i * 0.009f),
                            style = Stroke(width = stroke),
                        )
                    }
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = size.minDimension * 0.492f,
                        style = Stroke(width = stroke * 1.6f),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(labelSizeDp)
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .graphicsLayer { rotationZ = rotation + (1f - rollIn.value) * -160f },
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = shownRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = size.minDimension * 0.045f)
                        drawCircle(color = Color.White.copy(alpha = 0.85f), radius = size.minDimension * 0.016f)
                    }
                }
            }

            // The time arc on the rim, with its travelling elapsed numeral.
            VinylArcBar(
                geometry = geometry,
                morph = morph,
                position = position,
                durationMs = durationMs,
                onSeekFraction = onSeekFraction,
                reduceAnimation = reduceAnimation,
                modifier = Modifier.fillMaxSize(),
            )

            // Lyrics / queue take the middle while the morph is up; the
            // bottom stack below stays exactly where it was.
            if (panelOpen) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            top = with(density) { geometry.lyricsRimY.toDp() } + 34.dp,
                            bottom = 218.dp,
                        ),
                ) { panelContent() }
            }

            // Left rail: lyrics, queue, shuffle, repeat.
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp)
                    .offset(y = 30.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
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
                                style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            // Right side: the vertical volume slider.
            if (!hideVolumeBar) {
                VinylVolumeSlider(
                    level = volumeLevel,
                    onChange = onVolumeChange,
                    onChangeFinished = onVolumeChangeFinished,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = 196.dp),
                )
            }

            // Bottom-centre stack: artist, title, glass pill, transport.
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = artist,
                    style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Text(
                    text = title,
                    style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(percent = 50))
                        .background(Color.White.copy(alpha = 0.10f))
                        .glassEdge(androidx.compose.foundation.shape.RoundedCornerShape(percent = 50))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showLike) {
                        IconButton(onClick = onToggleLike) {
                            Icon(
                                imageVector = if (liked) {
                                    androidx.compose.material.icons.Icons.Rounded.Star
                                } else {
                                    androidx.compose.material.icons.Icons.Rounded.StarBorder
                                },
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
                            imageVector = androidx.compose.material.icons.Icons.Rounded.MoreHoriz,
                            contentDescription = stringResource(Res.string.more),
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onPrevious, enabled = previousEnabled) {
                        Icon(
                            painter = org.jetbrains.compose.resources.painterResource(Res.drawable.ic_player_previous),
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
                            androidx.compose.material3.CircularProgressIndicator(
                                color = Color(0xFF04140B),
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(30.dp),
                            )
                        } else {
                            IconButton(onClick = onPlayPause, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    painter = org.jetbrains.compose.resources.painterResource(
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
                            painter = org.jetbrains.compose.resources.painterResource(Res.drawable.ic_player_next),
                            contentDescription = stringResource(Res.string.widget_next),
                            tint = if (nextEnabled) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
        }
        overlays()
    }
}

/** One round glass button of the vinyl page's left rail. */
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

/**
 * The rim time arc: track and progress strokes, the elapsed numeral
 * travelling tangentially at the playhead, the total at the far end, and
 * tap/drag seeking. A tap glides the drawn playhead to the touch point
 * over 260ms before the seek lands; a drag follows the finger and seeks
 * on release. The playhead is read only inside this leaf.
 */
@Composable
private fun VinylArcBar(
    geometry: VinylMath.ArcGeometry,
    morph: Float,
    position: PlaybackPosition,
    durationMs: Long,
    onSeekFraction: (Float) -> Unit,
    reduceAnimation: Boolean,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var glide by remember { mutableStateOf<Float?>(null) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val (centreX, centreY) = VinylMath.centreAt(geometry, morph)
    Box(
        modifier = modifier
            .pointerInput(geometry, morph, durationMs) {
                detectTapGestures { offset ->
                    val dx = offset.x - centreX
                    val dy = offset.y - centreY
                    val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                    if (kotlin.math.abs(dist - geometry.arcRadius) > 52.dp.toPx()) return@detectTapGestures
                    val target = VinylMath.fractionForArcPoint(geometry, morph, dx, dy)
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
            .pointerInput(geometry, morph, durationMs) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val dx = offset.x - centreX
                        val dy = offset.y - centreY
                        val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                        if (kotlin.math.abs(dist - geometry.arcRadius) <= 52.dp.toPx()) {
                            dragFraction = VinylMath.fractionForArcPoint(geometry, morph, dx, dy)
                        }
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeekFraction(it) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                ) { change, _ ->
                    if (dragFraction != null) {
                        val dx = change.position.x - centreX
                        val dy = change.position.y - centreY
                        dragFraction = VinylMath.fractionForArcPoint(geometry, morph, dx, dy)
                        change.consume()
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val live = VinylMath.fraction(position.positionMs, durationMs)
            val shownFraction = dragFraction ?: glide ?: live
            val startDeg = Math.toDegrees(VinylMath.startAngleAt(geometry, morph).toDouble()).toFloat()
            val endDeg = Math.toDegrees(VinylMath.endAngleAt(geometry, morph).toDouble()).toFloat()
            val stroke = 4.dp.toPx()
            val topLeft = Offset(centreX - geometry.arcRadius, centreY - geometry.arcRadius)
            val arcSize = Size(geometry.arcRadius * 2f, geometry.arcRadius * 2f)
            drawArc(
                color = Color.White.copy(alpha = 0.22f),
                startAngle = startDeg,
                sweepAngle = endDeg - startDeg,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            if (shownFraction > 0f) {
                drawArc(
                    color = VinylEmerald,
                    startAngle = startDeg,
                    sweepAngle = (endDeg - startDeg) * shownFraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            val headAngle = VinylMath.angleForFraction(geometry, morph, shownFraction)
            val (hx, hy) = VinylMath.pointOnCircle(centreX, centreY, geometry.arcRadius, headAngle)
            drawCircle(color = VinylEmerald, radius = 6.dp.toPx(), center = Offset(hx, hy))
        }
        // The travelling elapsed numeral and the total at the far end.
        val liveFraction = VinylMath.fraction(position.positionMs, durationMs)
        val shownFraction = dragFraction ?: glide ?: liveFraction
        val headAngle = VinylMath.angleForFraction(geometry, morph, shownFraction)
        val (lx, ly) = VinylMath.pointOnCircle(centreX, centreY, geometry.textRadius, headAngle)
        val density = androidx.compose.ui.platform.LocalDensity.current
        Text(
            text = vinylFormatTime(VinylMath.positionForFraction(shownFraction, durationMs)),
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        (lx - with(density) { 16.dp.toPx() }).toInt(),
                        (ly - with(density) { 10.dp.toPx() }).toInt(),
                    )
                }
                .graphicsLayer { rotationZ = VinylMath.labelRotationDegrees(headAngle) },
        )
        val endAngle = VinylMath.endAngleAt(geometry, morph)
        val (ex, ey) = VinylMath.pointOnCircle(centreX, centreY, geometry.textRadius, endAngle)
        Text(
            text = vinylFormatTime(durationMs),
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.68f),
            modifier = Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        (ex - with(density) { 16.dp.toPx() }).toInt(),
                        (ey - with(density) { 10.dp.toPx() }).toInt(),
                    )
                }
                .graphicsLayer { rotationZ = VinylMath.labelRotationDegrees(endAngle) },
        )
    }
}

/** The right-hand vertical volume slider, driven by the player's own volume state. */
@Composable
private fun VinylVolumeSlider(
    level: () -> Float,
    onChange: (Float) -> Unit,
    onChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var heightPx by remember { mutableStateOf(0f) }
    Box(
        modifier = modifier
            .width(32.dp)
            .height(170.dp)
            .onSizeChanged { heightPx = it.height.toFloat() }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        if (heightPx > 0f) onChange((1f - offset.y / heightPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = onChangeFinished,
                    onDragCancel = onChangeFinished,
                ) { change, _ ->
                    if (heightPx > 0f) {
                        onChange((1f - change.position.y / heightPx).coerceIn(0f, 1f))
                        change.consume()
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (heightPx > 0f) {
                        onChange((1f - offset.y / heightPx).coerceIn(0f, 1f))
                        onChangeFinished()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        val current = level()
        Box(
            Modifier
                .width(5.dp)
                .fillMaxHeight()
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(percent = 50))
                .background(Color.White.copy(alpha = 0.22f)),
        )
        Box(
            Modifier
                .width(5.dp)
                .fillMaxHeight(current.coerceIn(0f, 1f))
                .align(Alignment.BottomCenter)
                .clip(androidx.compose.foundation.shape.RoundedCornerShape(percent = 50))
                .background(VinylEmerald),
        )
    }
}
