package com.music.sonariq.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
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
import com.music.sonariq.util.DeviceInfo
import com.music.sonariq.ui.theme.LocalArtworkGlassTint
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.roundToInt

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
 * The pill has no height of its own — it is whatever its contents come to — so
 * taking 2dp off the inset above would have shortened the whole bar by 4. The
 * same 2dp is added back here instead, which leaves the bar's outer height
 * exactly where it was and moves the boundary rather than the bar. The two
 * numbers are a pair: change one and the bar's height moves unless the other
 * moves against it.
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

/** The docked bar's outline: square to the screen edge it is flush with. */
private val DOCK_SHAPE = RoundedCornerShape(0.dp)

/**
 * Sonariq's navigation: a docked, full-width glass bar flush with the bottom
 * of the screen. Every destination shows its icon over its label; the
 * selected one is marked by the soundline — a five-bar mini waveform under
 * its label — instead of a pill. The bar itself is navigation-tier glass
 * with the edge light along its top edge, and it pads itself by the
 * navigation-bar inset so it sits correctly over gesture and three-button
 * navigation alike.
 *
 * With Liquid Glass on at the real tier (Android 12+, dynamic blur
 * allowed), the bar's surface is the real refracting glass —
 * [Modifier.liquidGlass] over the recorded page backdrop — so page
 * content visibly blurs, saturates and bends behind it as it scrolls,
 * tinted by the playing track's artwork. Below that tier the bar wears
 * the shared glass material (see [glassSurface]): the graded, lit,
 * rimmed material with the travelling sheen on the material-only tier.
 * Off, it is the matte navigation tint with the drawn edge light,
 * exactly as before.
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
    // The artwork tint rides with the glass: with the glass off the bar
    // is the matte navigation tint exactly as before, untinted. In every
    // glass mode the bar's surface takes the playing track's colour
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
            .then(
                if (mode == GlassMode.REAL) {
                    Modifier.liquidGlass(DOCK_SHAPE, tint = activeTint)
                } else {
                    Modifier.glassSurface(
                        shape = RectangleShape,
                        mode = mode,
                        tint = activeTint,
                        tier = GlassTokens.navGlass,
                        tierAlpha = GlassTokens.navGlassAlpha,
                        solidColor = GlassTokens.navSurface,
                        rim = false,
                        sheenPhase = sheen,
                    )
                },
            )
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        // The real glass draws its own rim light; the drawn edge line is
        // the stand-in every other tier wears.
        if (mode != GlassMode.REAL) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(GlassTokens.edgeLight),
            )
        }
        // The sliding highlight: a soft pill that travels to the selected
        // tab on the shared glass spring, behind the glyphs. The soundline
        // under the selected label stays exactly as it was — the highlight
        // is a second, quieter marker, not a replacement for it.
        var barWidthPx by remember { mutableIntStateOf(0) }
        val highlightFraction by animateFloatAsState(
            targetValue = if (tabs.isEmpty()) 0f else selectedIndex.toFloat() / tabs.size,
            animationSpec = if (reduceAnimation) snap() else GlassSpring,
            label = "dockHighlight",
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { barWidthPx = it.width },
        ) {
            if (tabs.isNotEmpty() && barWidthPx > 0) {
                val tabWidthPx = barWidthPx.toFloat() / tabs.size
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .graphicsLayer {
                            translationX = highlightFraction * barWidthPx -
                                highlightFraction * 16.dp.toPx()
                        }
                        .width(with(LocalDensity.current) { (tabWidthPx - 16.dp.toPx()).toDp() })
                        .height(58.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        ),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, tab ->
                    DockedTab(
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

@Composable
private fun DockedTab(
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
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                if (!selected) haptics.play(Haptic.Select)
                onClick()
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(30.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = tab.icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(23.dp),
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
        // The selection marker's slot is always present so the bar's height
        // never breathes as selection moves; the soundline itself only
        // sounds under the selected tab.
        Box(
            modifier = Modifier.height(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                NavWaveIndicator(color = tint)
            }
        }
    }
}
