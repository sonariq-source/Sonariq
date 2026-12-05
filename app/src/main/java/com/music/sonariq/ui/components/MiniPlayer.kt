package com.music.sonariq.ui.components

import com.music.sonariq.R

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.sonariq.data.model.ROW_ART_PX
import com.music.sonariq.data.model.Song
import com.music.sonariq.data.model.artworkAt
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.playback.PlaybackPosition
import androidx.media3.common.Player
import com.music.sonariq.sharedui.resources.Res as SharedRes
import com.music.sonariq.sharedui.resources.ic_player_next
import com.music.sonariq.sharedui.resources.ic_player_previous
import com.music.sonariq.sharedui.resources.open_lyrics
import com.music.sonariq.sharedui.resources.repeat_all
import com.music.sonariq.sharedui.resources.repeat_off
import com.music.sonariq.sharedui.resources.repeat_one
import com.music.sonariq.sharedui.resources.shuffle_off
import com.music.sonariq.sharedui.resources.shuffle_on
import com.music.sonariq.sharedui.resources.up_next
import com.music.sonariq.ui.icons.SonariqIcons
import com.music.sonariq.ui.components.thumbnailBorder
import com.music.sonariq.ui.haptics.Haptic
import com.music.sonariq.ui.player.GlassMode
import com.music.sonariq.ui.player.GlassTokens
import com.music.sonariq.ui.player.glassModeFor
import com.music.sonariq.ui.player.glassSurface
import com.music.sonariq.ui.player.rememberGlassSheenPhase
import com.music.sonariq.util.DeviceInfo
import com.music.sonariq.ui.theme.LocalArtworkGlassTint
import com.music.sonariq.ui.haptics.rememberHaptics
import com.music.sonariq.ui.player.PlayerDock
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * The transport buttons' touch target. Material's default 48dp is what a bar
 * this slim is really made of, so it sets the height on its own.
 */
private val GLYPH_SLOT = 40.dp

/**
 * The play and skip glyphs themselves.
 *
 * Deliberately grown inside [GLYPH_SLOT] rather than by growing the slot: the
 * slot is level with the 40dp artwork opposite it, and it is the taller of the
 * two that sets the row's height — so a bigger slot would make the whole bar
 * taller, which is not what a bigger glyph is being asked for. At 32 there is
 * still 4dp of clearance to the slot's edge on every side.
 */
private val GLYPH_SIZE = 32.dp

/** The spinner that stands in for the play glyph, kept in proportion to it. */
private val SPINNER_SIZE = 22.dp

/**
 * The gap between the two transport controls.
 *
 * Material asks for at least 8dp between adjacent touch targets, and these had
 * none: two [GLYPH_SLOT] boxes sharing an edge, so the boundary between "pause"
 * and "skip" was a line with nothing either side of it. What space there looked
 * to be was only the margin each glyph keeps inside its own slot, and a thumb
 * lands on a target's edge far more often than it lands on a glyph's.
 *
 * Taken from the title's width rather than the bar's height, so nothing above
 * or below it moves.
 */
private val TRANSPORT_GAP = 8.dp

/**
 * Vertical padding, which with the 40dp artwork sets the bar's height at 56dp
 * and so its pill radius at 28.
 */
private val ROW_PADDING_VERTICAL = 9.dp

/**
 * Horizontal padding, deliberately larger than the vertical.
 *
 * A pill's ends are semicircles, so the edge nearest the artwork is not the
 * one beside it but the one curving away above and below it. At the artwork's
 * top corner that edge has already come 8.4dp in from the left — level with
 * where square corners would have put the whole side. Padding the ends by the
 * vertical figure would leave the artwork touching the curve; 12 clears it
 * with room, and reads as centred rather than jammed into the round.
 */
private val ROW_PADDING_HORIZONTAL = 14.dp

/**
 * The artwork's corner, on the 8dp every other thumbnail in the app carries.
 *
 * It used to be 7, picked so the bar's corner could sit concentric with it.
 * A pill has no corner to be concentric with — its radius is whatever half the
 * height happens to be — so that constraint is gone and the artwork can go
 * back to matching [SongRow].
 */
private val ART_CORNER = 10.dp

/** Distance that makes a horizontal drag an intentional track change. */
private val TRACK_SWIPE_THRESHOLD = 72.dp

/**
 * How much further a drag may go sideways than up and still be a pull. A
 * thumb swiping up from the bottom of the screen travels on an arc, and judged
 * level, 1:1, a good share of real pulls came out sideways — too short to skip
 * a track, so they did nothing at all. Steeper than about 34 degrees above
 * level is a pull.
 */
private const val PULL_BIAS = 1.5f

/**
 * The finger distance over which the bar's own rise slows to about half its
 * starting rate. It is the player that follows the finger; the bar gives a
 * little and then less, so the pull visibly takes hold of something before
 * the player has come up over it.
 */
private val PULL_LIFT_EASE = 72.dp

/** The bar's rise per pixel of finger as a pull starts. */
private const val PULL_LIFT_RATE = 0.5f

/**
 * How far the bar rises for [pulled] pixels of finger: [PULL_LIFT_RATE] of the
 * finger to begin with, slowing the further it goes — a rubber band with no
 * end to it, so the bar keeps creeping up for as long as the finger does
 * rather than meeting a ceiling. Its rate is RATE / sqrt(1 + pulled / ease).
 */
private fun pullLift(pulled: Float, ease: Float): Float =
    if (pulled <= 0f || ease <= 0f) {
        0f
    } else {
        PULL_LIFT_RATE * 2f * ease * (sqrt(1f + pulled / ease) - 1f)
    }

/**
 * Pulling the mini player up into the full player, the way the full player is
 * pulled back down into it: the player follows the finger the whole way, and
 * on release carries on to whichever end the gesture meant — open for a flick
 * upwards or for most of the way up, closed for anything less.
 *
 * Implemented by the host, which owns the player's sheet.
 */
interface MiniPlayerPull {
    /** The finger moved this far, in pixels — negative is upwards. */
    fun drag(delta: Float)

    /** The finger lifted, moving this fast in pixels a second. */
    fun release(velocity: Float)
}

/**
 * Both of the bar's drags, for both mini-player materials: sideways through
 * the queue — a left swipe advances, a right one goes back, matching the full
 * player's artwork — and up into the player through [pull].
 *
 * One detector rather than one per axis, so a gesture is decided once, by the
 * way it is heading as it passes the touch slop. Two detectors raced each
 * other to their own axis's slop, and the sideways one was asked first — see
 * [PULL_BIAS] for what that did to pulls. The tap to expand is left to the
 * clickable, and is cancelled by this consuming the drag, as it was before.
 *
 * Under a pull the bar itself rises with it, less and less ([pullLift]), so this goes
 * where the bar's own transforms start: the finger is read outside that lift,
 * so a rising bar doesn't take distance off the finger it is following.
 *
 * Track swipes wait until the finger lifts, so one long gesture never skips
 * more than one item.
 */
@Composable
internal fun Modifier.miniPlayerGestures(
    pull: MiniPlayerPull?,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    /** Listening in a party whose host holds the controls. Swipes say so instead of skipping. */
    locked: Boolean = false,
    onBlocked: () -> Unit = {},
): Modifier {
    // Playback state updates can recompose the bar while a finger is down.
    // Keep the gesture coroutine alive through those updates while still
    // dispatching to the latest controller callbacks when the drag finishes.
    val currentPull by rememberUpdatedState(pull)
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val currentLocked by rememberUpdatedState(locked)
    val currentOnBlocked by rememberUpdatedState(onBlocked)
    val scope = rememberCoroutineScope()
    // Read at draw only, in the layer below: a pull moves the bar without
    // recomposing it.
    val lift = remember { mutableFloatStateOf(0f) }
    val settle = remember { arrayOfNulls<Job>(1) }
    return pointerInput(Unit) {
        val trackThreshold = TRACK_SWIPE_THRESHOLD.toPx()
        val liftEase = PULL_LIFT_EASE.toPx()
        val maxVelocity = viewConfiguration.maximumFlingVelocity
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val pointer = down.id
            // Up to the slop: which way this is heading, or nothing at all.
            var start: PointerInputChange? = null
            var vertical = false
            while (start == null) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == pointer }
                    ?: return@awaitEachGesture
                // Lifted inside the slop is a tap, and the tap is the clickable's.
                if (!change.pressed || change.isConsumed) return@awaitEachGesture
                val moved = change.position - down.position
                if (moved.getDistance() < viewConfiguration.touchSlop) continue
                vertical = moved.y < 0f && abs(moved.x) < -moved.y * PULL_BIAS
                // Downwards has nothing to do on the bar, and nor has a pull
                // with no player to pull: left as they always were, a drag that
                // ends inside the bar still counts as its tap.
                if (!vertical && abs(moved.x) < abs(moved.y)) return@awaitEachGesture
                if (vertical && currentPull == null) return@awaitEachGesture
                change.consume()
                start = change
            }
            val slopped = start ?: return@awaitEachGesture

            if (!vertical) {
                var dragged = slopped.position.x - down.position.x
                // Read before consuming: a consumed change reports no movement.
                val finished = drag(pointer) { change ->
                    dragged += change.positionChange().x
                    change.consume()
                }
                if (!finished) return@awaitEachGesture
                val crossed = dragged <= -trackThreshold || dragged >= trackThreshold
                when {
                    currentLocked -> if (crossed) currentOnBlocked()
                    dragged <= -trackThreshold -> currentOnNext()
                    dragged >= trackThreshold -> currentOnPrevious()
                }
                return@awaitEachGesture
            }

            val target = currentPull ?: return@awaitEachGesture
            settle[0]?.cancel()
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(down)
            tracker.addPointerInputChange(slopped)
            // The player gets all of it from the touch down, slop included, so
            // it starts out level with the finger. The bar starts from here,
            // from nothing: lifted by the slop as well, it jumped a few pixels
            // in one frame before it began to follow.
            target.drag(slopped.position.y - down.position.y)
            var pulled = 0f
            val finished = drag(pointer) { change ->
                val delta = change.positionChange().y
                change.consume()
                tracker.addPointerInputChange(change)
                pulled -= delta
                target.drag(delta)
                lift.floatValue = pullLift(pulled, liftEase)
            }
            target.release(
                if (finished) tracker.calculateVelocity().y.coerceIn(-maxVelocity, maxVelocity) else 0f,
            )
            // Let go, the bar springs home: under the player on its way up, or
            // in full view if the pull fell short and the player went back.
            val from = lift.floatValue
            settle[0] = scope.launch {
                animate(
                    initialValue = from,
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.65f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) { value, _ -> lift.floatValue = value }
            }
        }
    }.graphicsLayer { translationY = -lift.floatValue }
}

/**
 * The mini player's cover as one end of the player opening and closing — see
 * [PlayerDock]. Shared by both mini-player materials.
 *
 * Reports where it is on being placed, and nothing more: the coordinates are
 * the same object for as long as the cover is on screen, and the player turns
 * them into a position only on the frames it is actually flying to them, so a
 * bar folding and unfolding on every scroll pays nothing for this.
 *
 * Stands aside while the player's own artwork is on its way to or from here.
 * Read at draw, off the sheet's offset — a layer property per frame of the
 * sheet's travel, never a recomposition of the bar.
 */
@Composable
internal fun Modifier.playerDockArt(dock: PlayerDock?, corner: Dp): Modifier {
    if (dock == null) return this
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(dock) {
        onDispose { placed[0]?.let(dock::releaseMiniArt) }
    }
    return this
        .onPlaced { coordinates ->
            placed[0] = coordinates
            dock.reportMiniArt(coordinates, corner)
        }
        .graphicsLayer { alpha = if (dock.coversMiniArt) 0f else 1f }
}

/**
 * The widest the wide bar ever gets. On a tablet in landscape the pill
 * spans most of the width and stops there, centred — a bar stretched
 * edge to edge would stop reading as a floating pill.
 */
private val WIDE_BAR_MAX_WIDTH = 920.dp

/** From this window width up, a landscape window takes the wide bar. */
private val WIDE_BAR_MIN_WIDTH = 900.dp

/** Frosted mini player that rides just above the floating tab bar. */
@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    hazeState: HazeState,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    /** @see com.music.sonariq.data.listentogether.ListenTogether.State.controlsLocked */
    controlsLocked: Boolean = false,
    onBlockedControl: () -> Unit = {},
    /** Where the player's artwork lands when it closes into this bar. */
    dock: PlayerDock? = null,
    /** Dragging the bar up into the player. */
    pull: MiniPlayerPull? = null,
    /**
     * The shared playhead, for the progress line along the bar's foot.
     * Passed as the object, never its value: the line reads it in its own
     * tiny scope, so a tick recomposes the line and nothing else.
     */
    position: PlaybackPosition? = null,
    /** The current track's duration, settling once per track. */
    durationMs: Long = 0L,
    /** The wide bar's transport extras; the compact bar never draws them. */
    shuffleEnabled: Boolean = false,
    /** Media3's repeat values — the same ones the full player speaks. */
    repeatMode: Int = 0,
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    /** The wide bar's right side: the song menu, and the player opened at a page. */
    onOpenMenu: () -> Unit = {},
    onOpenLyrics: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by AppSettings.effectiveReduceDynamicBlur.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    // Two form factors of one bar, chosen by the window it lands in: a
    // phone's portrait window gets the compact pill — artwork, titles,
    // play and next — and a tablet's landscape window the wide pill,
    // which adds the full transport on its left and the menu, lyrics
    // and queue entries on its right, the titles centred between them.
    // Both float as their own pill directly above the dock, which is
    // a separate part and never restyled by either form.
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val windowWidth = with(density) { windowInfo.containerSize.width.toDp() }
    val windowHeight = with(density) { windowInfo.containerSize.height.toDp() }
    val wideBar = windowWidth >= WIDE_BAR_MIN_WIDTH && windowWidth > windowHeight
    // A true pill in both forms: the radius is half the bar's height
    // whatever that height settles at.
    //
    // With Liquid Glass on at the real tier (Android 12+, dynamic blur
    // allowed), the pill's surface is the real refracting glass —
    // [Modifier.liquidGlass] over the recorded page backdrop — so the
    // page blurs, saturates and bends behind the pill as it scrolls
    // under it, tinted by the playing track's artwork. Below that tier
    // the pill wears the shared glass material (see [glassSurface]):
    // the graded, lit material with the travelling sheen on the
    // material-only tier. Off, it is the matte elevated surface with
    // the drawn hairline, exactly as before.
    val shape = RoundedCornerShape(percent = 50)
    val mode = glassModeFor(
        enabled = LocalLiquidGlassEnabled.current,
        blurCapable = isGlassSupported(),
        reduceDynamicBlur = reduceDynamicBlur,
    )
    // As with the navigation bar, the artwork tint rides with the
    // material — the matte card with the glass off is the untinted
    // elevated surface exactly as before.
    val artworkTint = LocalArtworkGlassTint.current
    val activeTint = if (mode == GlassMode.OFF) null else artworkTint
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    // The travelling sheen belongs to the material tiers only: on the
    // real glass the specular highlight is the life, and a band drawn
    // over the refraction would double-draw the light.
    val sheen = rememberGlassSheenPhase(
        active = mode == GlassMode.MATERIAL_ONLY &&
            !reduceAnimation && !DeviceInfo.isTv,
    )
    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = (if (wideBar) {
                Modifier.width(minOf(maxWidth, WIDE_BAR_MAX_WIDTH))
            } else {
                Modifier.fillMaxWidth()
            })
                .padding(horizontal = if (wideBar) 0.dp else 12.dp)
                .padding(top = 6.dp, bottom = 8.dp)
                .miniPlayerGestures(
                    pull = pull,
                    onNext = {
                        haptics.play(Haptic.SkipNext)
                        onNext()
                    },
                    onPrevious = {
                        haptics.play(Haptic.SkipPrevious)
                        onPrevious()
                    },
                    locked = controlsLocked,
                    onBlocked = onBlockedControl,
                )
                .clip(shape)
                .then(
                    if (mode == GlassMode.REAL) {
                        Modifier.liquidGlass(shape, tint = activeTint)
                    } else {
                        Modifier
                            .glassSurface(
                                shape = shape,
                                mode = mode,
                                tint = activeTint,
                                tier = GlassTokens.playbackGlass,
                                tierAlpha = GlassTokens.playbackGlassAlpha,
                                solidColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                rim = false,
                                sheenPhase = sheen,
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
                    },
                )
                // The whole pill expands the player; transport controls keep their own click targets.
                .clickable(onClick = onExpand),
        ) {
            if (wideBar) {
                WideMiniPlayerRow(
                    song = song,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode,
                    controlsLocked = controlsLocked,
                    dock = dock,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onOpenMenu = onOpenMenu,
                    onOpenLyrics = onOpenLyrics,
                    onOpenQueue = onOpenQueue,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = ROW_PADDING_HORIZONTAL,
                            vertical = ROW_PADDING_VERTICAL,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MiniPlayerArtwork(song = song, dock = dock)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        MiniPlayerTitles(song = song)
                    }
                    MiniPlayerPlayButton(
                        isPlaying = isPlaying,
                        isLoading = isLoading,
                        onPlayPause = onPlayPause,
                    )
                    Spacer(Modifier.width(TRANSPORT_GAP))
                    // Faded and inert rather than removed while the host holds the
                    // controls, so the bar keeps its shape — see [controlsLocked].
                    IconButton(
                        onClick = {
                            haptics.play(Haptic.SkipNext)
                            onNext()
                        },
                        enabled = !controlsLocked,
                        modifier = Modifier.size(GLYPH_SLOT),
                    ) {
                        MiniPlayerNextGlyph(
                            tint = MaterialTheme.colorScheme.onBackground
                                .copy(alpha = if (controlsLocked) 0.3f else 1f),
                        )
                    }
                }
            }
            if (position != null) {
                // The progress line runs along the pill's own bottom edge, full
                // width, clipped by the pill's curve.
                MiniPlayerProgress(
                    position = position,
                    durationMs = durationMs,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

/** The bar's cover, shared by both form factors — see [playerDockArt]. */
@Composable
private fun MiniPlayerArtwork(song: Song, dock: PlayerDock?) {
    AsyncImage(
        model = rememberRemoteArtworkUrl(song)?.artworkAt(ROW_ART_PX),
        contentDescription = null,
        modifier = Modifier
            .size(46.dp)
            .playerDockArt(dock, ART_CORNER)
            .clip(RoundedCornerShape(ART_CORNER))
            .thumbnailBorder(RoundedCornerShape(ART_CORNER))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

/** Title over artist, the way both form factors stack them. */
@Composable
private fun MiniPlayerTitles(song: Song) {
    ExplicitSongTitle(
        song = song,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        text = song.artist,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The play key, shared by both form factors: the spinner while the stream
 * resolves, else the primary disc with the glyph on it.
 */
@Composable
private fun MiniPlayerPlayButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    onPlayPause: () -> Unit,
) {
    val haptics = rememberHaptics()
    if (isLoading) {
        Box(Modifier.size(GLYPH_SLOT), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onBackground,
                strokeWidth = 2.dp,
                modifier = Modifier.size(SPINNER_SIZE),
            )
        }
    } else {
        IconButton(
            onClick = {
                haptics.play(if (isPlaying) Haptic.Pause else Haptic.Resume)
                onPlayPause()
            },
            modifier = Modifier
                .size(GLYPH_SLOT)
                .clip(androidx.compose.foundation.shape.CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(if (isPlaying) R.string.pause else R.string.play),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(GLYPH_SIZE),
            )
        }
    }
}

/**
 * The wide bar's row: the full transport on the left (shuffle, previous,
 * play, next, repeat), the cover and titles centred, and the menu, lyrics
 * and queue entries on the right — the full player's own controls, at the
 * bar's scale, wired to the same callbacks the player uses.
 *
 * Three overlays in one box rather than a row with weighted spacers, so
 * the centre is the pill's centre whatever the two clusters measure.
 */
@Composable
private fun WideMiniPlayerRow(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    controlsLocked: Boolean,
    dock: PlayerDock?,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val haptics = rememberHaptics()
    val contentTint = MaterialTheme.colorScheme.onBackground
    // Faded and inert rather than removed while the host holds the
    // controls, so the cluster keeps its shape — see [controlsLocked].
    val lockedTint = contentTint.copy(alpha = 0.3f)
    val transportTint = if (controlsLocked) lockedTint else contentTint
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = 18.dp,
                vertical = ROW_PADDING_VERTICAL,
            ),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    haptics.play(if (shuffleEnabled) Haptic.ToggleOff else Haptic.ToggleOn)
                    onToggleShuffle()
                },
                enabled = !controlsLocked,
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                Icon(
                    imageVector = SonariqIcons.Shuffle,
                    contentDescription = org.jetbrains.compose.resources.stringResource(
                        if (shuffleEnabled) SharedRes.string.shuffle_on else SharedRes.string.shuffle_off,
                    ),
                    tint = when {
                        controlsLocked -> lockedTint
                        shuffleEnabled -> contentTint
                        else -> contentTint.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = {
                    haptics.play(Haptic.SkipPrevious)
                    onPrevious()
                },
                enabled = !controlsLocked,
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                MiniPlayerPreviousGlyph(tint = transportTint)
            }
            MiniPlayerPlayButton(
                isPlaying = isPlaying,
                isLoading = isLoading,
                onPlayPause = onPlayPause,
            )
            IconButton(
                onClick = {
                    haptics.play(Haptic.SkipNext)
                    onNext()
                },
                enabled = !controlsLocked,
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                MiniPlayerNextGlyph(tint = transportTint)
            }
            IconButton(
                onClick = {
                    haptics.play(
                        when (repeatMode) {
                            Player.REPEAT_MODE_OFF -> Haptic.ToggleOn
                            Player.REPEAT_MODE_ONE -> Haptic.ToggleOff
                            else -> Haptic.Select
                        },
                    )
                    onCycleRepeat()
                },
                enabled = !controlsLocked,
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = SonariqIcons.Repeat,
                        contentDescription = org.jetbrains.compose.resources.stringResource(
                            when (repeatMode) {
                                Player.REPEAT_MODE_ONE -> SharedRes.string.repeat_one
                                Player.REPEAT_MODE_ALL -> SharedRes.string.repeat_all
                                else -> SharedRes.string.repeat_off
                            },
                        ),
                        tint = when {
                            controlsLocked -> lockedTint
                            repeatMode != Player.REPEAT_MODE_OFF -> contentTint
                            else -> contentTint.copy(alpha = 0.45f)
                        },
                        modifier = Modifier.size(24.dp),
                    )
                    if (repeatMode == Player.REPEAT_MODE_ONE) {
                        Text(
                            text = "1",
                            color = if (controlsLocked) lockedTint else contentTint,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 5.dp, y = 5.dp),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.Center)
                .widthIn(max = 360.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniPlayerArtwork(song = song, dock = dock)
            Spacer(Modifier.width(10.dp))
            Column {
                MiniPlayerTitles(song = song)
            }
        }
        Row(
            modifier = Modifier.align(Alignment.CenterEnd),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenMenu()
                },
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = stringResource(R.string.more),
                    tint = contentTint,
                    modifier = Modifier.size(26.dp),
                )
            }
            IconButton(
                onClick = {
                    haptics.play(Haptic.Tap)
                    onOpenLyrics()
                },
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                Icon(
                    imageVector = SonariqIcons.LyricsQuote,
                    contentDescription = org.jetbrains.compose.resources.stringResource(
                        SharedRes.string.open_lyrics,
                    ),
                    tint = contentTint,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = {
                    haptics.play(Haptic.Expand)
                    onOpenQueue()
                },
                modifier = Modifier.size(GLYPH_SLOT),
            ) {
                Icon(
                    imageVector = SonariqIcons.Queue,
                    contentDescription = org.jetbrains.compose.resources.stringResource(
                        SharedRes.string.up_next,
                    ),
                    tint = contentTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * The mini player's progress line: how far through the track the playhead
 * is, along the bar's foot. Its own composable on purpose — the playhead
 * ticks twice a second, and the read lives here so the tick recomposes
 * this 2dp line and nothing else on the bar.
 */
@Composable
private fun MiniPlayerProgress(
    position: PlaybackPosition,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val fraction = if (durationMs > 0L) {
        (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        modifier = modifier
            .height(2.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

/**
 * The full player's skip-forward glyph, at the mini player's scale.
 *
 * Sized against the play glyph beside it the way the full player sizes it
 * against its own play button — about half as wide again and two thirds as
 * tall — and squashed by the same 0.85, so the two players' next buttons
 * read as one glyph at two sizes. Shared with the glass bar's docked player.
 */
@Composable
internal fun MiniPlayerNextGlyph(tint: Color) {
    Icon(
        painter = painterResource(SharedRes.drawable.ic_player_next),
        contentDescription = stringResource(R.string.widget_next),
        tint = tint,
        modifier = Modifier
            .size(NEXT_GLYPH_SIZE)
            .graphicsLayer { scaleY = 0.85f },
    )
}

/** [MiniPlayerNextGlyph]'s twin, facing the other way. */
@Composable
internal fun MiniPlayerPreviousGlyph(tint: Color) {
    Icon(
        painter = painterResource(SharedRes.drawable.ic_player_previous),
        contentDescription = stringResource(R.string.widget_previous),
        tint = tint,
        modifier = Modifier
            .size(NEXT_GLYPH_SIZE)
            .graphicsLayer { scaleY = 0.85f },
    )
}

private val NEXT_GLYPH_SIZE = 25.dp
