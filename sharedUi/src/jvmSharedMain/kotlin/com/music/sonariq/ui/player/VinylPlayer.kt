package com.music.sonariq.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.music.sonariq.playback.PlaybackPosition
import com.music.sonariq.playback.VinylMath
import com.music.sonariq.sharedui.resources.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val VinylEmerald = Color(0xFF1DB954)
private val VinylSeekGlideEasing = androidx.compose.animation.core.CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

private fun vinylFormatTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    return "${totalSeconds / 60}:${(totalSeconds % 60).toString().padStart(2, '0')}"
}

/**
 * The size bucket a disc's groove texture is rendered at: the disc size
 * in pixels rounded up to a multiple of 256, clamped so the texture is
 * always detailed enough and never huge. One texture per bucket, shared
 * by every disc of that size — the grooves do not depend on the track.
 */
private fun grooveTextureBucket(sizePx: Float): Int {
    if (sizePx <= 0f) return 512
    val rounded = ((kotlin.math.ceil(sizePx).toInt() + 255) / 256) * 256
    return rounded.coerceIn(512, 2048)
}

/** Process-wide groove texture cache, keyed by bucket; textures are
 * track-independent, so every disc of a size shares one. */
private val grooveTextureCache = mutableMapOf<Int, ImageBitmap>()

@Composable
private fun rememberGrooveTexture(bucket: Int): ImageBitmap? {
    val state by produceState<ImageBitmap?>(
        initialValue = synchronized(grooveTextureCache) { grooveTextureCache[bucket] },
        bucket,
    ) {
        if (value == null) {
            val created = withContext(Dispatchers.Default) {
                synchronized(grooveTextureCache) { grooveTextureCache[bucket] }
                    ?: createGrooveTexture(bucket).also {
                        synchronized(grooveTextureCache) { grooveTextureCache[bucket] = it }
                    }
            }
            value = created
        }
    }
    return state
}

/**
 * The photoreal record surface, rendered once into a bitmap: a
 * near-black base, hundreds of fine concentric grooves whose sheen
 * varies ring to ring, darker track-separation bands each with one
 * brighter lead-in ring, and two soft anisotropic highlight arcs baked
 * in — the way light sweeps across a real pressing.
 */
private fun createGrooveTexture(sizePx: Int): ImageBitmap {
    val bitmap = ImageBitmap(sizePx, sizePx)
    val scope = CanvasDrawScope()
    scope.draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = GraphicsCanvas(bitmap),
        size = Size(sizePx.toFloat(), sizePx.toFloat()),
    ) {
        val radius = size.minDimension / 2f
        drawCircle(color = Color(0xFF0A0A0D), radius = radius)
        val random = kotlin.random.Random(42)
        // Much finer than before: at 2048 the band holds well over a
        // thousand strokes, fine enough that individual grooves stop
        // reading as rings and start reading as a surface.
        val step = (sizePx / 4096f).coerceAtLeast(0.25f)
        // Loudness banding: the band is split into seeded passages, each
        // with its own sheen and groove spacing — loud, shiny passages
        // sit slightly wider and catch more light; quiet, dull ones sit
        // tighter and darker. Sheen blends across a few grooves at each
        // boundary so the banding reads as passages, not stripes.
        val segmentCount = 56
        val sheens = FloatArray(segmentCount) { 0.45f + random.nextFloat() * 1.05f }
        val spacings = FloatArray(segmentCount) { 0.85f + random.nextFloat() * 0.5f }
        val bandOuter = 0.978f
        val bandInner = 0.46f
        val bandWidth = bandOuter - bandInner
        var groove = bandOuter
        while (groove > bandInner) {
            val progress = (bandOuter - groove) / bandWidth
            val segPos = (progress * segmentCount).coerceIn(0f, segmentCount - 0.001f)
            val segIdx = segPos.toInt()
            val fracInSeg = segPos - segIdx
            val sheen = if (segIdx < segmentCount - 1 && fracInSeg > 0.8f) {
                val t = (fracInSeg - 0.8f) / 0.2f
                sheens[segIdx] + (sheens[segIdx + 1] - sheens[segIdx]) * t
            } else {
                sheens[segIdx]
            }
            val jitter = 0.9f + random.nextFloat() * 0.2f
            drawCircle(
                color = Color.White.copy(alpha = (0.055f * sheen * jitter).coerceIn(0.01f, 0.11f)),
                radius = radius * groove,
                style = Stroke(width = step * 0.6f),
            )
            groove -= (step / radius) * spacings[segIdx]
        }
        // Lead-in: sparse, slightly brighter, widely spaced rings in the
        // quiet zone before the music starts.
        for (lead in listOf(0.982f, 0.988f, 0.993f, 0.998f)) {
            drawCircle(
                color = Color.White.copy(alpha = 0.13f),
                radius = radius * lead,
                style = Stroke(width = step * 0.8f),
            )
        }
        // Run-out / dead wax: a duller field between the groove band and
        // the label, with two wide run-out rings.
        var wax = 0.365f
        while (wax < 0.455f) {
            drawCircle(
                color = Color.White.copy(alpha = 0.012f + random.nextFloat() * 0.014f),
                radius = radius * wax,
                style = Stroke(width = step * 0.6f),
            )
            wax += (step * 3f) / radius
        }
        for (ring in listOf(0.40f, 0.435f)) {
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = radius * ring,
                style = Stroke(width = radius * 0.010f),
            )
        }
        // Surface truth, near-invisible: seeded dust specks inside the
        // groove annulus only, a few hairline scratch arcs and two radial
        // hairlines.
        val speckScale = sizePx / 2048f
        repeat(500) {
            val angle = random.nextFloat() * 360f
            val frac = bandInner + random.nextFloat() * bandWidth
            val rad = angle.toDouble() * kotlin.math.PI / 180.0
            drawCircle(
                color = Color.White.copy(alpha = 0.02f + random.nextFloat() * 0.03f),
                radius = (0.5f + random.nextFloat() * 1.0f) * speckScale.coerceAtLeast(0.25f),
                center = Offset(
                    center.x + (radius * frac * kotlin.math.cos(rad)).toFloat(),
                    center.y + (radius * frac * kotlin.math.sin(rad)).toFloat(),
                ),
            )
        }
        repeat(8) {
            val frac = bandInner + random.nextFloat() * bandWidth
            drawArc(
                color = Color.White.copy(alpha = 0.03f + random.nextFloat() * 0.02f),
                startAngle = random.nextFloat() * 360f,
                sweepAngle = 5f + random.nextFloat() * 20f,
                useCenter = false,
                topLeft = Offset(center.x - radius * frac, center.y - radius * frac),
                size = Size(radius * frac * 2f, radius * frac * 2f),
                style = Stroke(width = 0.7f * speckScale.coerceAtLeast(0.35f)),
            )
        }
        repeat(2) {
            val rad = (random.nextFloat() * 360f).toDouble() * kotlin.math.PI / 180.0
            val inner = radius * (bandInner + random.nextFloat() * 0.1f)
            val outer = inner + radius * (0.08f + random.nextFloat() * 0.12f)
            drawLine(
                color = Color.White.copy(alpha = 0.03f),
                start = Offset(
                    center.x + (inner * kotlin.math.cos(rad)).toFloat(),
                    center.y + (inner * kotlin.math.sin(rad)).toFloat(),
                ),
                end = Offset(
                    center.x + (outer * kotlin.math.cos(rad)).toFloat(),
                    center.y + (outer * kotlin.math.sin(rad)).toFloat(),
                ),
                strokeWidth = 0.7f * speckScale.coerceAtLeast(0.35f),
            )
        }
        // Track separations: a wider dark gap that swallows the grooves,
        // with one brighter lead-in ring at its outer edge.
        for (band in listOf(0.90f, 0.815f, 0.73f, 0.645f, 0.56f, 0.485f)) {
            drawCircle(
                color = Color(0xFF0A0A0D),
                radius = radius * band,
                style = Stroke(width = radius * 0.016f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.16f),
                radius = radius * (band + 0.010f),
                style = Stroke(width = step * 0.8f),
            )
        }
        // Baked anisotropic highlights: soft arcs where light catches
        // the grooves, low and wide on one side, tighter on the other.
        var sheen = 0.46f
        while (sheen <= 0.96f) {
            drawArc(
                color = Color.White.copy(alpha = 0.055f),
                startAngle = 168f,
                sweepAngle = 58f,
                useCenter = false,
                topLeft = Offset(center.x - radius * sheen, center.y - radius * sheen),
                size = Size(radius * sheen * 2f, radius * sheen * 2f),
                style = Stroke(width = step * 1.4f),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.04f),
                startAngle = -8f,
                sweepAngle = 46f,
                useCenter = false,
                topLeft = Offset(center.x - radius * sheen, center.y - radius * sheen),
                size = Size(radius * sheen * 2f, radius * sheen * 2f),
                style = Stroke(width = step * 1.4f),
            )
            sheen += step / radius
        }
        // Spectral fringe: faint tinted companions offset a degree or so
        // either side of the baked arcs — barely-visible diffraction
        // shimmer, drawn coarser than the arcs themselves.
        val fringeTints = listOf(
            Color.Red.copy(alpha = 0.022f),
            Color.Green.copy(alpha = 0.018f),
            Color.Blue.copy(alpha = 0.022f),
        )
        var fringe = 0.46f
        while (fringe <= 0.96f) {
            for ((index, tint) in fringeTints.withIndex()) {
                val shift = (index - 1) * 1.2f
                drawArc(
                    color = tint,
                    startAngle = 168f + shift,
                    sweepAngle = 58f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * fringe, center.y - radius * fringe),
                    size = Size(radius * fringe * 2f, radius * fringe * 2f),
                    style = Stroke(width = step * 1.4f),
                )
                drawArc(
                    color = tint,
                    startAngle = -8f + shift,
                    sweepAngle = 46f,
                    useCenter = false,
                    topLeft = Offset(center.x - radius * fringe, center.y - radius * fringe),
                    size = Size(radius * fringe * 2f, radius * fringe * 2f),
                    style = Stroke(width = step * 1.4f),
                )
            }
            fringe += (step * 4f) / radius
        }
    }
    return bitmap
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
 * artwork: a printed record label like a real pressing — solid deep
 * emerald, the brand name in small caps near the top, and the track's
 * title and artist printed below the spindle hole. The record is never
 * blank.
 */
@Composable
private fun VinylFallbackLabel(
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF0E3B24)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = size.minDimension * 0.485f,
                style = Stroke(width = size.minDimension * 0.012f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = size.minDimension * 0.44f,
                style = Stroke(width = size.minDimension * 0.008f),
            )
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Text(
                text = "SONARIQ",
                color = Color.White.copy(alpha = 0.92f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = maxHeight * 0.15f)
                    .width(maxWidth * 0.78f),
            )
            // Microprint along the label's bottom edge, like the small
            // print on a real pressing. A straight centred line rather
            // than arc-set type: arc placement is fragile in this shared
            // code, and at this size the line reads the same.
            Text(
                text = "33 1/3 RPM · SIDE A",
                color = Color.White.copy(alpha = 0.66f),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 7.sp),
                letterSpacing = 1.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -(maxHeight * 0.10f))
                    .width(maxWidth * 0.78f),
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = maxHeight * 0.20f)
                    .width(maxWidth * 0.78f),
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = artist,
                    color = Color.White.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * One real record: a photoreal grooved disc (a cached texture, rendered
 * once per size bucket), its artwork (or the printed fallback) as a
 * centre label at a real label proportion, and a spindle hole. The
 * texture and label turn as one rotating layer; the light that falls on
 * the record — two soft diagonal wedges and the bright metal platter
 * rim — sits in a still overlay above it, the way light stays put while
 * a record spins under it. Shared by the portrait and landscape
 * players, parameterised only by the size its caller gives it.
 */
@Composable
internal fun VinylDisc(
    request: ImageRequest,
    rotation: Float,
    title: String,
    artist: String,
    modifier: Modifier = Modifier,
) {
    var discSizePx by remember { mutableStateOf(0f) }
    val textureBucket = grooveTextureBucket(discSizePx)
    // Built off the composition path (see rememberGrooveTexture): until
    // it lands, the plain near-black base disc below stands in, so the
    // record is never blank and the first open never janks.
    val grooveTexture = rememberGrooveTexture(textureBucket)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .onSizeChanged { discSizePx = it.width.toFloat() }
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
            // The plain base disc, always present under the texture.
            Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0D)))
            // The grooved surface, turning with the record.
            if (grooveTexture != null) {
                Image(
                    bitmap = grooveTexture,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                )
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
                            VinylFallbackLabel(
                                title = title,
                                artist = artist,
                                modifier = Modifier.fillMaxSize(),
                            )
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
        // The still light: soft diagonal wedges across the grooves and
        // the bright metal rim of the platter, clipped to the disc.
        Canvas(
            Modifier
                .fillMaxSize()
                .clip(CircleShape),
        ) {
            val radius = size.minDimension / 2f
            // The gloss is clipped to the groove annulus: the paper
            // label stays matte, the way it does on a real record. The
            // metal rim below is drawn outside this clip, as before.
            val labelRadius = radius * VinylMath.LABEL_FRACTION
            val labelPath = Path().apply {
                addOval(
                    Rect(
                        left = center.x - labelRadius,
                        top = center.y - labelRadius,
                        right = center.x + labelRadius,
                        bottom = center.y + labelRadius,
                    ),
                )
            }
            clipPath(labelPath, ClipOp.Difference) {
                withTransform({ rotate(-32f, center) }) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            start = Offset(size.width * 0.13f, 0f),
                            end = Offset(size.width * 0.49f, 0f),
                        ),
                        topLeft = Offset(size.width * 0.13f, -size.height * 0.1f),
                        size = Size(size.width * 0.36f, size.height * 1.2f),
                    )
                }
                withTransform({ rotate(21f, center) }) {
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.10f),
                                Color.Transparent,
                            ),
                            start = Offset(size.width * 0.56f, 0f),
                            end = Offset(size.width * 0.78f, 0f),
                        ),
                        topLeft = Offset(size.width * 0.56f, -size.height * 0.1f),
                        size = Size(size.width * 0.22f, size.height * 1.2f),
                    )
                }
                // A soft top light over the grooves.
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.05f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.4f,
                    ),
                    size = Size(size.width, size.height * 0.4f),
                )
            }
            // The metal lip: a bright angular-gradient ring at the rim,
            // with a hairline of darkness just inside it.
            val rimWidth = 2.5.dp.toPx()
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF6E7278),
                        Color(0xFFF2F4F6),
                        Color(0xFF9BA0A6),
                        Color(0xFFE8EAED),
                        Color(0xFF55585E),
                        Color(0xFF6E7278),
                    ),
                    center = center,
                ),
                radius = radius - rimWidth / 2f,
                style = Stroke(width = rimWidth),
            )
            drawCircle(
                color = Color.Black.copy(alpha = 0.55f),
                radius = radius - rimWidth - 0.75.dp.toPx(),
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/** The shortest-path interpolation between two angles, in degrees. */
private fun lerpAngleDegrees(from: Float, to: Float, fraction: Float): Float {
    var delta = (to - from) % 360f
    if (delta > 180f) delta -= 360f
    if (delta < -180f) delta += 360f
    return from + delta * fraction.coerceIn(0f, 1f)
}

private val VinylArmEasing = androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * One pass of the tonearm's shapes: counterweight stub, pivot base, tube
 * with its highlight, angled headshell and stylus. Drawn twice by
 * [VinylRecord] — a flat-black shadow pass (offset, widths widened) and
 * the real pass on top — so the geometry lives in exactly one place.
 */
private fun DrawScope.drawVinylTonearm(
    centre: Offset,
    pivot: Offset,
    tip: Offset,
    discRadius: Float,
    armAngle: Float,
    offset: Offset,
    widthScale: Float,
    shadow: Boolean,
) {
    val r = discRadius * widthScale
    val pivotO = pivot + offset
    val tipO = tip + offset
    val centreO = centre + offset
    fun ink(color: Color): Color =
        if (shadow) Color.Black.copy(alpha = 0.18f) else color
    val armRad = armAngle.toDouble() * kotlin.math.PI / 180.0
    val dirX = kotlin.math.cos(armRad).toFloat()
    val dirY = kotlin.math.sin(armRad).toFloat()
    // Counterweight stub, opposite the tip.
    drawLine(
        color = ink(Color(0xFF1B1B1F)),
        start = pivotO,
        end = Offset(pivotO.x - dirX * discRadius * 0.22f, pivotO.y - dirY * discRadius * 0.22f),
        strokeWidth = r * 0.075f,
        cap = StrokeCap.Round,
    )
    // Pivot base: a dark drum with a metallic ring and cap.
    drawCircle(color = ink(Color(0xFF17171A)), radius = r * 0.11f, center = pivotO)
    drawCircle(
        color = ink(Color(0xFF8A8F98)),
        radius = r * 0.11f,
        center = pivotO,
        style = Stroke(width = r * 0.012f),
    )
    drawCircle(color = ink(Color(0xFF3A3A40)), radius = r * 0.045f, center = pivotO)
    // The tube, with a thin highlight along its upper edge.
    drawLine(
        color = ink(Color(0xFF2A2A2E)),
        start = pivotO,
        end = tipO,
        strokeWidth = r * 0.045f,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = if (shadow) ink(Color.White) else Color.White.copy(alpha = 0.18f),
        start = Offset(pivotO.x - dirY * r * 0.014f, pivotO.y + dirX * r * 0.014f),
        end = Offset(tipO.x - dirY * r * 0.014f, tipO.y + dirX * r * 0.014f),
        strokeWidth = r * 0.013f,
        cap = StrokeCap.Round,
    )
    // The headshell: angled toward the centre like a real offset
    // headshell, with two silver screws, and the stylus nub resting on
    // the groove point itself.
    val toCentre = kotlin.math.atan2(
        (centreO.y - tipO.y).toDouble(),
        (centreO.x - tipO.x).toDouble(),
    ) * 180.0 / kotlin.math.PI
    var centreDelta = (toCentre - armAngle) % 360.0
    if (centreDelta > 180.0) centreDelta -= 360.0
    if (centreDelta < -180.0) centreDelta += 360.0
    val shellAngle = armAngle + if (centreDelta >= 0.0) 18f else -18f
    withTransform({ rotate(shellAngle, tipO) }) {
        drawRoundRect(
            color = ink(Color(0xFF1C1C20)),
            topLeft = Offset(tipO.x - r * 0.04f, tipO.y - r * 0.0425f),
            size = Size(r * 0.20f, r * 0.085f),
            cornerRadius = CornerRadius(r * 0.02f, r * 0.02f),
        )
        drawCircle(
            color = ink(Color(0xFFC0C4CC)),
            radius = r * 0.009f,
            center = Offset(tipO.x + r * 0.045f, tipO.y - r * 0.02f),
        )
        drawCircle(
            color = ink(Color(0xFFC0C4CC)),
            radius = r * 0.009f,
            center = Offset(tipO.x + r * 0.045f, tipO.y + r * 0.02f),
        )
    }
    drawCircle(color = ink(Color(0xFFC0C4CC)), radius = r * 0.014f, center = tipO)
}

/**
 * The record with its full circular progress ring: an emerald progress
 * stroke and playhead dot over a subtle track ring, starting at twelve
 * o'clock. A tap on the ring glides the drawn playhead to the touch over
 * a short tween before the seek lands; a drag follows the finger and
 * seeks on release. A tap on the disc body itself toggles play/pause —
 * the tap targets are resolved by [VinylMath.tapTarget], the ring band
 * winning where it overlaps the disc's rim — and flashes the new state's
 * glyph over the label for a beat. A working tonearm rides the groove: it swings in
 * from its rest when playback runs, tracks the same fraction the ring
 * shows (seeks and drags included), and lifts back to its rest when
 * playback stops, a panel opens, or the track changes.
 */
@Composable
internal fun VinylRecord(
    request: ImageRequest,
    position: PlaybackPosition,
    durationMs: Long,
    isPlaying: Boolean,
    onSeekFraction: (Float) -> Unit,
    trackKey: String,
    title: String,
    artist: String,
    armParked: Boolean = false,
    onTogglePlayPause: () -> Unit = {},
    showProgressRing: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val rotation = rememberVinylRotation(isPlaying)
    val scope = rememberCoroutineScope()
    var glide by remember { mutableStateOf<Float?>(null) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    // The play/pause glyph flash over the label after a disc-body tap:
    // true shows the play glyph (playback just started), false the pause
    // glyph, null nothing. It clears itself well under a second later.
    // The tap detector below is keyed on the duration alone, so it reads
    // the play state through an updated-state handle, never a stale one.
    val isPlayingNow = rememberUpdatedState(isPlaying)
    var glyphFlash by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(glyphFlash) {
        if (glyphFlash != null) {
            delay(550)
            glyphFlash = null
        }
    }
    var sizePx by remember { mutableStateOf(Size.Zero) }
    val liveFraction = VinylMath.fraction(position.positionMs, durationMs)
    val shownFraction = dragFraction ?: glide ?: liveFraction

    // The tonearm swing: 0 rests parked off the record, 1 rides the
    // groove. A track change lifts the arm home first, then swings it
    // back in; a plain play/pause or panel change swings it directly.
    val swing = remember { Animatable(0f) }
    val armTarget = if (isPlaying && !armParked) 1f else 0f
    val armTargetState = rememberUpdatedState(armTarget)
    var seenTrackKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(trackKey, armTarget, reduceAnimation) {
        val trackChanged = seenTrackKey != null && seenTrackKey != trackKey
        seenTrackKey = trackKey
        if (reduceAnimation) {
            swing.snapTo(armTargetState.value)
        } else if (trackChanged) {
            swing.animateTo(0f, tween(260, easing = VinylArmEasing))
            swing.animateTo(armTargetState.value, tween(600, easing = VinylArmEasing))
        } else {
            swing.animateTo(armTargetState.value, tween(600, easing = VinylArmEasing))
        }
    }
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
                    // The disc body ends where the VinylDisc padding
                    // (14.dp inside this box) puts its rim. With no ring
                    // drawn (the landscape scene), the whole disc is the
                    // play/pause target and seeking lives on the line.
                    val discRadius = if (showProgressRing) {
                        size.width / 2f - 14.dp.toPx()
                    } else {
                        size.width / 2f
                    }
                    val target = if (showProgressRing) {
                        VinylMath.tapTarget(radius, discRadius, ringRadius, 30.dp.toPx())
                    } else if (radius <= discRadius) {
                        VinylMath.VinylTapTarget.DISC
                    } else {
                        VinylMath.VinylTapTarget.NONE
                    }
                    when (target) {
                        VinylMath.VinylTapTarget.DISC -> {
                            // The disc body is the play/pause button.
                            // This detector is the record's own, so the
                            // tap is settled here: a surrounding scene's
                            // double-tap seek never sees it, and seeking
                            // stays on the ring and the times.
                            glyphFlash = !isPlayingNow.value
                            onTogglePlayPause()
                        }
                        VinylMath.VinylTapTarget.RING -> {
                            val seekTarget = VinylMath.fractionForPoint(dx, dy)
                            if (reduceAnimation) {
                                onSeekFraction(seekTarget)
                            } else {
                                scope.launch {
                                    val start = glide ?: VinylMath.fraction(position.positionMs, durationMs)
                                    val anim = androidx.compose.animation.core.Animatable(start)
                                    anim.animateTo(
                                        seekTarget,
                                        androidx.compose.animation.core.tween(260, easing = VinylSeekGlideEasing),
                                    ) { glide = value }
                                    glide = null
                                    onSeekFraction(seekTarget)
                                }
                            }
                        }
                        VinylMath.VinylTapTarget.NONE -> Unit
                    }
                }
            }
            .pointerInput(durationMs, showProgressRing) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val dx = offset.x - size.width / 2f
                        val dy = offset.y - size.height / 2f
                        val radius = kotlin.math.sqrt(dx * dx + dy * dy)
                        val ringRadius = size.width / 2f - 7.dp.toPx()
                        if (showProgressRing &&
                            kotlin.math.abs(radius - ringRadius) <= 30.dp.toPx()
                        ) {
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
            title = title,
            artist = artist,
            modifier = Modifier.fillMaxSize().padding(14.dp),
        )
        if (showProgressRing) {
        Canvas(Modifier.fillMaxSize()) {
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
        // The tonearm, drawn last and touch-transparent (a plain Canvas
        // takes no gestures): pivot base and counterweight at the
        // top-right, the tube running to the cartridge, and an angled
        // headshell whose stylus sits on the groove the ring shows.
        Canvas(Modifier.fillMaxSize()) {
            val discRadius = (size.width - 28.dp.toPx()) / 2f
            if (discRadius > 0f) {
                val centre = Offset(size.width / 2f, size.height / 2f)
                val parkedAngle = VinylMath.tonearmParkedAngleDegrees(discRadius)
                val playingAngle = VinylMath.tonearmAngleDegrees(shownFraction, discRadius)
                val armAngle = lerpAngleDegrees(parkedAngle, playingAngle, swing.value)
                val (pvx, pvy) = VinylMath.tonearmPivot(discRadius)
                val pivot = Offset(centre.x + pvx, centre.y + pvy)
                val (tvx, tvy) = VinylMath.tonearmTipForAngle(armAngle, discRadius)
                val tip = Offset(centre.x + tvx, centre.y + tvy)
                // Shadow pass first: the same geometry in flat black,
                // shifted down-left and slightly wider, then the real
                // arm on top. No blur, no extra layers.
                drawVinylTonearm(
                    centre = centre, pivot = pivot, tip = tip,
                    discRadius = discRadius, armAngle = armAngle,
                    offset = Offset(-discRadius * 0.014f, discRadius * 0.022f),
                    widthScale = 1.15f, shadow = true,
                )
                drawVinylTonearm(
                    centre = centre, pivot = pivot, tip = tip,
                    discRadius = discRadius, armAngle = armAngle,
                    offset = Offset.Zero, widthScale = 1f, shadow = false,
                )
            }
        }
        // The disc-tap feedback: the new state's glyph, flashed over
        // the label on a soft dark disc and gone in well under a
        // second. Touch-transparent (a plain overlay with no gestures).
        AnimatedVisibility(
            visible = glyphFlash != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(280)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.38f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (glyphFlash == true) {
                            Res.drawable.ic_player_play
                        } else {
                            Res.drawable.ic_player_pause
                        },
                    ),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

/**
 * The landscape player's progress line: a straight emerald progress bar
 * with a playhead dot, in place of the ring the portrait record wears.
 * A tap jumps straight to the touched fraction; a drag scrubs the drawn
 * playhead and seeks on release — both through the same seek path the
 * ring uses.
 */
@Composable
private fun VinylSeekLine(
    position: PlaybackPosition,
    durationMs: Long,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val shownFraction = dragFraction ?: VinylMath.fraction(position.positionMs, durationMs)
    Box(
        modifier = modifier
            .height(28.dp)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    onSeekFraction(VinylMath.fractionForLinearPoint(offset.x, size.width.toFloat()))
                }
            }
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { offset ->
                        dragFraction = VinylMath.fractionForLinearPoint(offset.x, size.width.toFloat())
                    },
                    onDragEnd = {
                        dragFraction?.let { onSeekFraction(it) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                ) { change, _ ->
                    if (dragFraction != null) {
                        dragFraction = VinylMath.fractionForLinearPoint(
                            change.position.x,
                            size.width.toFloat(),
                        )
                        change.consume()
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val lineY = size.height / 2f
            val stroke = 4.dp.toPx()
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(0f, lineY),
                end = Offset(size.width, lineY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            if (shownFraction > 0f) {
                drawLine(
                    color = VinylEmerald,
                    start = Offset(0f, lineY),
                    end = Offset(size.width * shownFraction, lineY),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(
                color = VinylEmerald,
                radius = 6.dp.toPx(),
                center = Offset(size.width * shownFraction, lineY),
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
// Shared vinyl chrome: the header block, glass pill, transport and actions
// rows, used by BOTH the portrait page and the dedicated landscape layout
// so the two shapes never drift apart.
// ---------------------------------------------------------------------------

/** Artist over title, as the vinyl pages stack them. */
@Composable
private fun VinylHeaderBlock(
    artist: String,
    title: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = artist,
            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.68f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = title,
            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The glass pill: favourite | menu. */
@Composable
private fun VinylGlassPill(
    showLike: Boolean,
    liked: Boolean,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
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
}

/** Previous / emerald play-pause / next. */
@Composable
private fun VinylTransportRow(
    isPlaying: Boolean,
    isLoading: Boolean,
    previousEnabled: Boolean,
    nextEnabled: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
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
                .size(if (compact) 60.dp else 72.dp)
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
}

/** Lyrics, queue, shuffle, repeat (with badge) and the volume bar. */
@Composable
private fun VinylActionsRow(
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    hideVolumeBar: Boolean,
    volumeLevel: () -> Float,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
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

// ---------------------------------------------------------------------------
// The full-screen vinyl player page (portrait).
//
// A real record, centred horizontally in the upper-middle of the screen
// at about 86% of the screen width, ringed by the full circular progress
// ring. Under it: the elapsed/total times, then the bottom stack —
// artist, title, a glass pill (favourite | menu) and the transport row.
// The side rails of the earlier layout fought the centred record, so the
// lyrics, queue, shuffle and repeat actions now sit in one compact row
// under the transport, beside a horizontal volume bar. Opening the queue
// simply shrinks the record toward the top and the panel takes the
// middle; the bottom stack stays where it was. Opening lyrics is the
// clean view instead: the square artwork and the words are all that
// stay, the bottom stack leaves, and a floating lyrics button over the
// artwork's corner is the way back.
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
    // Lyrics open is the clean view: only the square artwork and the
    // words stay on screen. The queue keeps the full chrome, as before.
    val lyricsOnly = lyricsOpen
    val topVisual = VinylMath.lyricsTopVisual(
        landscape = false,
        lyricsOpen = lyricsOpen,
        queueOpen = queueOpen,
    )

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
                Box {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when (topVisual) {
                            VinylMath.LyricsTopVisual.SQUARE_ARTWORK -> {
                                // The clean lyrics view borrows the
                                // standard player's square artwork: the
                                // track's cover as a plain rounded square
                                // in the record's shrunken footprint,
                                // inert like the header thumbnail. The
                                // progress ring belongs to the record, so
                                // it does not follow the square — no ring,
                                // no tonearm, no mini record here.
                                SlidingArtworkImage(
                                    request = request,
                                    modifier = Modifier
                                        .size(discDp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            }
                            VinylMath.LyricsTopVisual.RECORD -> VinylRecord(
                                request = request,
                                position = position,
                                durationMs = durationMs,
                                isPlaying = isPlaying && position.advancing,
                                onSeekFraction = onSeekFraction,
                                trackKey = trackKey,
                                title = title,
                                artist = artist,
                                armParked = panelOpen,
                                onTogglePlayPause = onPlayPause,
                                modifier = Modifier.size(discDp),
                            )
                        }
                        if (!panelOpen) {
                            VinylTimes(
                                position = position,
                                durationMs = durationMs,
                                modifier = Modifier.width(discDp).padding(horizontal = 6.dp),
                            )
                        }
                    }
                    if (lyricsOnly) {
                        // The way back in the clean view: with the
                        // actions row gone, a floating lyrics button
                        // rides the record's top corner and closes the
                        // panel, restoring the full player.
                        VinylRailButton(
                            highlighted = true,
                            contentDescription = stringResource(Res.string.close_lyrics),
                            onClick = onToggleLyrics,
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Icon(
                                imageVector = com.music.sonariq.ui.icons.SonariqIcons.LyricsQuote,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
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
            // In the lyrics-only view the whole stack leaves the screen
            // (collapsed, not dimmed) so the panel takes its room.
            AnimatedVisibility(visible = !lyricsOnly) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                VinylHeaderBlock(artist = artist, title = title)
                Spacer(Modifier.height(12.dp))
                VinylGlassPill(
                    showLike = showLike,
                    liked = liked,
                    onToggleLike = onToggleLike,
                    onOpenMenu = onOpenMenu,
                )
                Spacer(Modifier.height(12.dp))
                VinylTransportRow(
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    previousEnabled = previousEnabled,
                    nextEnabled = nextEnabled,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                )
                Spacer(Modifier.height(10.dp))
                // The compact actions row that replaced the side rails.
                VinylActionsRow(
                    lyricsOpen = lyricsOpen,
                    queueOpen = queueOpen,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    hideVolumeBar = hideVolumeBar,
                    volumeLevel = volumeLevel,
                    onToggleLyrics = onToggleLyrics,
                    onToggleQueue = onToggleQueue,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onVolumeChange = onVolumeChange,
                    onVolumeChangeFinished = onVolumeChangeFinished,
                )
            }
            }
        }
        overlays()
    }
}

// ---------------------------------------------------------------------------
// The dedicated landscape vinyl layout: a purpose-built turntable scene,
// not the standard landscape layout with a record swapped into its
// artwork slot. Left, the record alone on its deck, sized by the height
// on offer — no progress ring around it here; progress is a straight
// line in the bottom block instead. Right, the shared vinyl chrome —
// header and glass pill, the caller's middle content (queue / lyrics),
// then the progress line, times, transport and actions, always composed
// so play/pause is reachable without scrolling.
// On a phone-height window the paddings and type shrink. In either
// variant the header folds away while the lyrics are open so the words
// get the room; the bottom block never folds.
// ---------------------------------------------------------------------------

@Composable
internal fun VinylLandscapePlayerScreen(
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
    middleContent: @Composable () -> Unit,
    overlays: @Composable () -> Unit,
    sceneModifier: Modifier = Modifier,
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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.Center,
        ) {
            val variant = VinylMath.vinylLandscapeVariant(maxWidth.value, maxHeight.value)
            val compact = variant == VinylMath.VinylLandscapeVariant.PHONE_COMPACT
            val pad = if (compact) 8.dp else 16.dp
            Row(
                modifier = Modifier
                    .widthIn(max = LANDSCAPE_PLAYER_MAX_WIDTH)
                    .fillMaxSize()
                    .padding(horizontal = pad, vertical = pad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left: the turntable scene, kept clean — no stats
                // overlay, no visualizer over the record.
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(0.55f)
                        .fillMaxHeight()
                        .then(sceneModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val scenePad = if (compact) 4.dp else 8.dp
                    val diameterDp = with(density) {
                        VinylMath.vinylLandscapeDiscDiameterPx(
                            widthPx = maxWidth.toPx(),
                            heightPx = maxHeight.toPx(),
                            leftColumnWidthPx = maxWidth.toPx(),
                            paddingPx = scenePad.toPx(),
                        ).toDp()
                    }
                    if (variant == VinylMath.VinylLandscapeVariant.TABLET && diameterDp > 0.dp) {
                        // A subtle deck plate under the record.
                        Box(
                            Modifier
                                .size(diameterDp + 28.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color.Black.copy(alpha = 0.18f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.04f),
                                    shape = RoundedCornerShape(24.dp),
                                ),
                        )
                    }
                    if (diameterDp > 0.dp) {
                        VinylRecord(
                            request = request,
                            position = position,
                            durationMs = durationMs,
                            isPlaying = isPlaying && position.advancing,
                            onSeekFraction = onSeekFraction,
                            trackKey = trackKey,
                            title = title,
                            artist = artist,
                            armParked = panelOpen,
                            onTogglePlayPause = onPlayPause,
                            // No ring in landscape: progress is the
                            // line in the right column's bottom block.
                            showProgressRing = false,
                            modifier = Modifier.size(diameterDp),
                        )
                    }
                }
                Spacer(Modifier.width(pad))
                // Right: header, the caller's middle, then the bottom
                // block — always composed, whatever is open.
                Column(
                    modifier = Modifier
                        .weight(0.45f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The header folds away while lyrics are open in
                    // both variants, so the words get the room; the
                    // transport and actions below never fold in
                    // landscape, where the width affords them.
                    AnimatedVisibility(visible = !lyricsOpen) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            VinylHeaderBlock(artist = artist, title = title, compact = compact)
                            Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                            VinylGlassPill(
                                showLike = showLike,
                                liked = liked,
                                onToggleLike = onToggleLike,
                                onOpenMenu = onOpenMenu,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) { middleContent() }
                    VinylSeekLine(
                        position = position,
                        durationMs = durationMs,
                        onSeekFraction = onSeekFraction,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                    VinylTimes(
                        position = position,
                        durationMs = durationMs,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                    Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
                    VinylTransportRow(
                        isPlaying = isPlaying,
                        isLoading = isLoading,
                        previousEnabled = previousEnabled,
                        nextEnabled = nextEnabled,
                        onPlayPause = onPlayPause,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        compact = compact,
                    )
                    Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
                    VinylActionsRow(
                        lyricsOpen = lyricsOpen,
                        queueOpen = queueOpen,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        hideVolumeBar = hideVolumeBar,
                        volumeLevel = volumeLevel,
                        onToggleLyrics = onToggleLyrics,
                        onToggleQueue = onToggleQueue,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onVolumeChange = onVolumeChange,
                        onVolumeChangeFinished = onVolumeChangeFinished,
                    )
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
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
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
