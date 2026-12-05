package com.music.sonariq.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.ui.haptics.Haptic
import com.music.sonariq.ui.haptics.rememberHaptics
import com.music.sonariq.ui.player.GlassMode
import com.music.sonariq.ui.player.GlassTokens
import com.music.sonariq.ui.player.glassModeFor
import com.music.sonariq.ui.player.glassSurface
import com.music.sonariq.ui.player.rememberGlassSheenPhase
import com.music.sonariq.ui.theme.LocalArtworkGlassTint
import com.music.sonariq.util.DeviceInfo
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs

data class BottomTab(
    val label: String,
    val icon: ImageVector,
)

/**
 * The gap between the pill's glass edge and the tabs inside it.
 *
 * Tighter than the 8 it was, which shows up as a selection indicator reaching
 * closer to the edge on all four sides rather than floating in the middle of a
 * wide margin.
 *
 * Shared with [GlassNavBar], which is meant to measure the same as this bar
 * rather than merely near it.
 */
internal val PILL_INSET = 6.dp

/**
 * How far the floating bars stand off the bottom edge: the system navigation
 * bar's inset, but never less than a gesture bar's.
 *
 * With the gesture hint (or the navigation bar itself) switched off that inset
 * is zero, and the tab bar dropped onto the screen's very edge. It keeps the
 * height it has with the hint showing instead. Three-button navigation is
 * taller than the floor, so it still wins there.
 */
internal val floatingBarInsets: WindowInsets
    @Composable get() = WindowInsets.navigationBars.union(WindowInsets(bottom = GESTURE_BAR_FLOOR))

/** A gesture bar's inset — 45px at the test phone's 3x density. */
private val GESTURE_BAR_FLOOR = 15.dp

/**
 * Each tab's own vertical padding, and the counterweight to [PILL_INSET].
 *
 * The pill's height is fixed (see [NAV_PILL_HEIGHT]) and the tab's contents
 * are sized to meet it exactly: this padding, the 28dp glyph slot, the
 * icon-label gap and a label line come to [NAV_INDICATOR_HEIGHT], and the
 * pill adds [PILL_INSET] above and below that. The numbers are a set: change
 * one and the tab no longer fills the pill unless another moves against it.
 */
internal val TAB_VERTICAL_PADDING = 9.dp

/** The gap between a tab's glyph and its label, in both bars. */
internal val TAB_ICON_LABEL_GAP = 2.dp

/**
 * The spring the selection indicator and the tab glyphs both travel on.
 *
 * Damping 0.72 rather than the 0.5 it was: half-damped overshoots two or three
 * times, and a run of diminishing bounces is what makes a control read as a
 * spring rather than as a material. This settles on the second approach — one
 * soft pass beyond the mark and done — which is the difference between bouncy
 * and alive.
 *
 * Stiffness 320 puts the whole movement at roughly a third of a second, quick
 * enough that the tap and the arrival feel like one event.
 */
internal val GlassSpring = spring<Float>(dampingRatio = 0.72f, stiffness = 320f)

/**
 * How far the indicator elongates along its travel, at full stride.
 *
 * This is the part that reads as liquid rather than as a sliding rectangle. A
 * shape crossing a gap under its own momentum does not stay the shape it was:
 * it draws out along the direction it is going and gathers itself back at the
 * end. Driven off how far there is still to go, so it is widest in the middle
 * of the trip and exactly itself once it arrives — no state to keep, and it
 * falls out of a drag for free, since dragging is nothing but a long way still
 * to go.
 *
 * Sixteen percent is enough to be felt and not enough to be caught at: past
 * about a fifth the pill starts reading as a stretched image of itself.
 */
internal const val STRETCH = 0.16f

/**
 * How much of the stretch is taken back out of the indicator's height.
 *
 * Half, not all. Conserving area exactly is what a drop of water does, and it
 * is too much here — the indicator sits behind a glyph that is not deforming
 * with it, and a full counter-squash reads as the pill being crushed rather
 * than drawn. Half keeps the sense of something with a volume to redistribute
 * while leaving the glyph its ground.
 */
internal const val SQUASH = 0.5f

/** The floating pill's outline: a true capsule, half-height radius. */
private val PILL_SHAPE = RoundedCornerShape(percent = 50)

/**
 * The widest the floating pill ever gets. A phone's width is well under it,
 * so on a phone the pill is gutter-to-gutter; on a wide window — a tablet's
 * landscape pane — an uncapped pill would stretch into a banner, so it stops
 * here and centres itself instead.
 */
private val NAV_PILL_MAX_WIDTH = 560.dp

/** The air between the pill and the system navigation area below it. */
private val NAV_PILL_LIFT = 10.dp

/** The indicator's breathing room inside its tab's share of the pill. */
private val INDICATOR_INSET = 3.dp

/**
 * The floating pill's height, fixed. It is the height the dock this pill
 * replaced always had — the old bar's contents came to it and its sliding
 * highlight was pinned at 58dp inside 6dp of padding — and it is stated
 * outright rather than measured because a measured height can latch wrong:
 * the first pill derived the indicator's height from the pill's own measured
 * height, which made the pair a ratchet — any transient oversize in one
 * layout pass was adopted by the other and never came back, and on a wide
 * tablet window the bar ballooned into an oval a third of the screen tall.
 * A stated height cannot do that, on any form factor.
 */
internal val NAV_PILL_HEIGHT = 70.dp

/**
 * The selection capsule's height: the pill's height inside its inset, the
 * same 58dp the pre-pill dock pinned its highlight to. Fixed for the same
 * reason as [NAV_PILL_HEIGHT] — the capsule is exactly one tab cell tall,
 * never a share of whatever height the pill happens to be measured at.
 */
internal val NAV_INDICATOR_HEIGHT = NAV_PILL_HEIGHT - PILL_INSET * 2

/** The width of one tab's cell inside the pill, in pixels. */
internal fun navTabWidthPx(contentWidthPx: Int, insetPx: Float, tabCount: Int): Float =
    if (tabCount <= 0) 0f else (contentWidthPx - insetPx * 2) / tabCount

/** The indicator's width in pixels: one tab cell, less its breathing room on both sides. */
internal fun navIndicatorWidthPx(tabWidthPx: Float, insetPx: Float): Float =
    (tabWidthPx - insetPx * 2).coerceAtLeast(0f)

/** The indicator's left offset in pixels for a position kept in tab units. */
internal fun navIndicatorOffsetPx(position: Float, tabWidthPx: Float, insetPx: Float): Float =
    position * tabWidthPx + insetPx

/**
 * Sonariq's navigation: a floating glass pill, standing off every edge of the
 * screen — a gutter of air on both sides, the navigation-bar inset and a
 * lift of its own below — with no bar, box or pane behind it. The page runs
 * underneath and shows through the glass.
 *
 * Every destination shows its icon over its label inside the one capsule.
 * The selected one is marked by a soft capsule of tinted glass that glides
 * between tabs on [GlassSpring], stretching as it travels and gathering
 * itself back as it arrives (see [STRETCH]); the glyph over it swells a
 * touch as it lands. Page content answers with its own motion — a tab swap
 * fades and scales the page (see MainActivity's AnimatedContent) — so the
 * travel reads in both the bar and the page at once.
 *
 * The pill's surface is the same navigation-tier glass as the rest of the
 * chrome. With Liquid Glass on at the real tier (Android 12+, dynamic blur
 * allowed) it is the real refracting glass — [Modifier.liquidGlass] over the
 * recorded page backdrop — tinted by the playing track's artwork. Below that
 * tier it wears the shared glass material (see [glassSurface]): the graded,
 * lit, rimmed material with the travelling sheen on the material-only tier,
 * plus a soft shadow the real glass draws for itself but the material does
 * not. Off, it is the matte navigation tint as a plain capsule.
 */
@Composable
fun FloatingBottomBar(
    tabs: List<BottomTab>,
    selectedIndex: Int,
    onTabSelected: (Int) -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.effectiveReduceDynamicBlur.collectAsStateWithLifecycle()
    val mode = glassModeFor(
        enabled = LocalLiquidGlassEnabled.current,
        blurCapable = isGlassSupported(),
        reduceDynamicBlur = reduceDynamicBlur,
    )
    // The artwork tint rides with the glass: with the glass off the pill
    // is the matte navigation tint exactly as before, untinted. In every
    // glass mode the pill's surface takes the playing track's colour
    // (see [LocalArtworkGlassTint]) and shifts with it on a track change.
    val artworkTint = LocalArtworkGlassTint.current
    val activeTint = if (mode == GlassMode.OFF) null else artworkTint
    // The travelling sheen belongs to the material tiers only: on the
    // real glass the specular highlight is the life, and a band drawn
    // over the refraction would double-draw the light.
    val sheen = rememberGlassSheenPhase(
        active = mode == GlassMode.MATERIAL_ONLY &&
            !reduceAnimation && !DeviceInfo.isTv,
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(floatingBarInsets)
            .padding(start = BAR_GUTTER, end = BAR_GUTTER, top = 2.dp, bottom = NAV_PILL_LIFT),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = NAV_PILL_MAX_WIDTH)
                .fillMaxWidth()
                .height(NAV_PILL_HEIGHT)
                .then(
                    if (mode == GlassMode.REAL) {
                        Modifier.liquidGlass(PILL_SHAPE, tint = activeTint)
                    } else {
                        Modifier
                            .shadow(18.dp, PILL_SHAPE, clip = false)
                            .glassSurface(
                                shape = PILL_SHAPE,
                                mode = mode,
                                tint = activeTint,
                                tier = GlassTokens.navGlass,
                                tierAlpha = GlassTokens.navGlassAlpha,
                                solidColor = GlassTokens.navSurface,
                                rim = true,
                                sheenPhase = sheen,
                            )
                    },
                ),
        ) {
            // The gliding indicator: a tinted capsule that travels to the
            // selected tab on the shared glass spring, behind the glyphs.
            // Its position is kept in tab units and converted against the
            // measured width, so a change in the tab set (offline mode
            // hiding Search) re-derives the geometry rather than storing
            // pixels that no longer mean anything. Only the width is
            // measured: the pill's width is set by its constraints and the
            // indicator never feeds it, so the measurement cannot chase
            // itself. The heights are the fixed [NAV_PILL_HEIGHT] and
            // [NAV_INDICATOR_HEIGHT] — an earlier version of this bar took
            // the indicator's height from the pill's measured height, and
            // the pair latched each other's mistakes (see NAV_PILL_HEIGHT).
            var contentWidthPx by remember { mutableIntStateOf(0) }
            val position by animateFloatAsState(
                targetValue = selectedIndex.toFloat(),
                animationSpec = if (reduceAnimation) snap() else GlassSpring,
                label = "navIndicatorPosition",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { contentWidthPx = it.width }
                    .padding(PILL_INSET),
            ) {
                if (tabs.isNotEmpty() && contentWidthPx > 0) {
                    val density = LocalDensity.current
                    val insetPx = with(density) { PILL_INSET.toPx() }
                    val indicatorInsetPx = with(density) { INDICATOR_INSET.toPx() }
                    // The tabs divide the width inside the pill's inset.
                    val tabWidthPx = navTabWidthPx(contentWidthPx, insetPx, tabs.size)
                    // Widest mid-journey, itself on arrival: the stretch is
                    // driven by how much of the trip is still to go.
                    val remaining = abs(selectedIndex - position).coerceIn(0f, 1f)
                    val stretch = 1f + STRETCH * remaining
                    val indicatorWidth = with(density) {
                        navIndicatorWidthPx(tabWidthPx, indicatorInsetPx).toDp()
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .graphicsLayer {
                                translationX = navIndicatorOffsetPx(
                                    position,
                                    tabWidthPx,
                                    indicatorInsetPx,
                                )
                                scaleX = stretch
                                scaleY = 1f - (stretch - 1f) * SQUASH
                            }
                            .width(indicatorWidth)
                            .height(NAV_INDICATOR_HEIGHT)
                            .clip(PILL_SHAPE)
                            .background(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            ),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        PillTab(
                            tab = tab,
                            selected = index == selectedIndex,
                            animate = !reduceAnimation,
                            onClick = { onTabSelected(index) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PillTab(
    tab: BottomTab,
    selected: Boolean,
    animate: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val tint by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = if (animate) tween(220) else snap(),
        label = "tabTint",
    )
    // The glyph swells a little as its tab becomes the selected one — the
    // landing half of the indicator's glide, in the content rather than
    // behind it.
    val glyphScale by animateFloatAsState(
        targetValue = if (selected) 1.14f else 1f,
        animationSpec = if (animate) GlassSpring else snap(),
        label = "tabGlyphScale",
    )
    Column(
        modifier = modifier
            .clip(PILL_SHAPE)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!selected) haptics.play(Haptic.Select)
                onClick()
            }
            .padding(vertical = TAB_VERTICAL_PADDING - 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = glyphScale
                        scaleY = glyphScale
                    },
            )
        }
        Spacer(Modifier.height(TAB_ICON_LABEL_GAP))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
