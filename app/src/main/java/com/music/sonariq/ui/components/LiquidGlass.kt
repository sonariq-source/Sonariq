/*
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [com.music.sonariq.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0), cut down from Echo's full per-component/vibrancy-slider config
 * to the single on/off switch Sonariq exposes in Settings. It is used by the
 * floating nav bar and, while enabled, the app-wide floating top controls.
 */
package com.music.sonariq.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.ui.components.backdrop.Backdrop
import com.music.sonariq.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.sonariq.ui.components.backdrop.drawBackdrop
import com.music.sonariq.ui.components.backdrop.effects.blur
import com.music.sonariq.ui.components.backdrop.effects.colorControls
import com.music.sonariq.ui.components.backdrop.effects.lens
import com.music.sonariq.ui.components.backdrop.highlight.Highlight
import com.music.sonariq.ui.player.GlassTokens
import com.music.sonariq.ui.player.glassModeFor
import com.music.sonariq.ui.player.glassSurface
import com.music.sonariq.ui.theme.LocalArtworkGlassTint
import com.music.sonariq.ui.components.backdrop.shadow.Shadow
import androidx.compose.ui.unit.dp

/** Whether Liquid Glass is turned on — see [AppSettings.liquidGlass]. */
val LocalLiquidGlassEnabled = staticCompositionLocalOf { false }

/** The backdrop content (app UI) that a liquid glass surface samples from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/**
 * Where a [liquidGlass] surface composed under it also records the glass it
 * draws — the sampled, blurred and tinted backdrop, without its rim or shadow —
 * so a lens above it can refract that surface rather than the page behind it.
 * The tab bar's travelling selection pill is the one reader; see
 * [com.music.sonariq.ui.components.floatingtabbar.GlassSelectionPill].
 */
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

/** Apple-matched defaults (Echo's GlassEffectConfig()), tuned up for a more
 * luminous, liquid look: milkier blur, more vivid refraction, stronger lens
 * bend and a brighter rim. The resolution scale is unchanged, so the cost is
 * the same — the blur hides the upscale. */
private const val VIBRANCY = 1.6f
private const val BLUR_RADIUS_DP = 12f
private const val LENS_HEIGHT = 0.65f
private const val LENS_AMOUNT = 0.7f
private const val LENS_MAX_DP = 48f
private const val SURFACE_OPACITY = 0.32f

/**
 * Resolution fraction the glass surface records and processes its backdrop at.
 *
 * A third, which is what Echo's `glassResolutionScale` comes to at this blur
 * radius. It was briefly raised to a half while the sharp-text bug was being
 * chased — wrongly, as it turned out: the cause was a transparent backdrop, not
 * the resample (see MainActivity's `paintBackdrop`). A third is nine times fewer
 * pixels than full resolution through the colour matrix, the blur and the lens
 * shader, on as many as six surfaces at once in the middle of a fold, and the
 * blur is what hides the upscale.
 */
private const val GLASS_RESOLUTION_SCALE = 0.25f

/**
 * The hairline along a bar's edge, and what stands in for the glass rim
 * wherever the glass itself is not drawn.
 *
 * A surface filled with the theme's own `surface` colour has no edge of its own
 * against a dark page — it is the same near-black the page is. The glass gets
 * its edge from [Highlight], and this is that edge for everything that does not.
 */
internal val GLASS_EDGE_WIDTH = 0.5.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.16f)

/**
 * The rim light for a full liquid-glass surface: wider and brighter than the
 * default hairline, so the glass edge catches the light like real glass.
 */
internal val GLASS_HIGHLIGHT = Highlight(
    width = 1.dp,
    blurRadius = 0.75f.dp,
    alpha = 1f,
)

/**
 * Icon and label colour for content sitting on a glass surface.
 *
 * Glass shows whatever is behind it rather than the theme's surface colour, so
 * the usual onSurface greys have nothing dependable to sit against. Pure black
 * or white off the theme's luminance is the only tint that holds against
 * arbitrary artwork, and it is what Echo's own glass nav bar uses.
 */
@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Selected-tab indicator colour for a glass surface: the inverse of
 * [glassContentColor] rather than the same tint at lower alpha — white in
 * light theme, black in dark theme, so the pill reads as a shaded scrim
 * rather than as more of the same tint already on the glyph and label.
 */
@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.White else Color(0xFF32D979)

/**
 * A lightweight liquid glass over a stable background: the shared glass
 * material (see [glassSurface]) with no backdrop capture or blur of its
 * own, so it renders the full graded, lit, rimmed material on every
 * device the toggle reaches — including below Android 12, where this
 * path used to draw nothing glassy at all. When Liquid Glass is off,
 * [fallbackColor] preserves the control's existing filled appearance.
 */
@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val mode = glassModeFor(
        enabled = LocalLiquidGlassEnabled.current,
        blurCapable = isGlassSupported(),
        reduceDynamicBlur = reduceDynamicBlur,
    )
    return glassSurface(
        shape = shape,
        mode = mode,
        tint = LocalArtworkGlassTint.current,
        tier = GlassTokens.surface,
        tierAlpha = 0.55f,
        solidColor = fallbackColor,
        materialAlpha = 0.55f,
    )
}

/**
 * Renders this composable as a liquid glass surface sampling [LocalAppBackdrop]:
 * vibrancy, blur and lens refraction, then a surface tint laid over the sample.
 * The tint is the playing track's artwork colour where the caller passes one
 * (see [com.music.sonariq.ui.theme.LocalArtworkGlassTint] at the call sites),
 * so the glass wears the song the way every other glass surface in the app
 * does; with no tint the theme-adaptive glass colour stands (light glass on
 * light theme, the Premium Emerald glass colour on dark). Returns the receiver
 * unchanged on devices without RenderEffect support — callers gate on the
 * glass mode (see glassModeFor in the shared UI) so this is only composed
 * where the platform can draw it.
 *
 * Under "reduce dynamic blur" the surface is filled solid instead, which is what
 * that setting promises everywhere else in the app. It is checked here rather
 * than at each call site so there is one answer to it: [MainActivity] also stops
 * recording the backdrop layer when it is on, and a surface that still tried to
 * sample would be sampling a layer nothing is drawing into.
 *
 * Only surfaces composed over the recorded page layer can wear this — the
 * app chrome. A surface inside the recorded page would be sampling the very
 * layer it is being recorded into, and a surface inside a sheet window sits
 * in a composition the page's backdrop never reaches; those render the
 * REAL tier through the shared material instead.
 *
 * [shape] is restricted to [CornerBasedShape] because the backdrop's lens effect
 * throws for any other shape type.
 */
@Composable
fun Modifier.liquidGlass(shape: CornerBasedShape, tint: Color? = null): Modifier {
    if (!isGlassSupported()) return this
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    if (reduceDynamicBlur) {
        return background(MaterialTheme.colorScheme.surface, shape)
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
    }
    val backdrop = LocalAppBackdrop.current
    val exportedBackdrop = LocalGlassExport.current
    val density = LocalDensity.current
    val blurPx = with(density) { BLUR_RADIUS_DP.dp.toPx() } * GLASS_RESOLUTION_SCALE
    val lensHeightPx = with(density) { (LENS_HEIGHT * LENS_MAX_DP).dp.toPx() } * GLASS_RESOLUTION_SCALE
    val lensAmountPx = with(density) { (LENS_AMOUNT * LENS_MAX_DP).dp.toPx() } * GLASS_RESOLUTION_SCALE
    val surfaceTintColor = tint ?: if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF17251D)
    }

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1f + 0.5f * VIBRANCY)
            blur(blurPx)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = true,
                    // Chromatic aberration off: it costs a full extra render
                    // pass for a fringe nobody sees at phone scale. The lens
                    // bend stays — that's the visible part.
                    chromaticAberration = false,
                )
            }
        },
        highlight = { GLASS_HIGHLIGHT },
        shadow = { Shadow.Default },
        onDrawSurface = {
            drawRect(color = surfaceTintColor.copy(alpha = SURFACE_OPACITY), size = size)
            // Top light: a soft sheen falling from the top edge gives the
            // glass its lit depth, like light catching real glass.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    startY = 0f,
                    endY = size.height * 0.45f,
                ),
                size = size,
            )
            // Winter frost: while the season is on, a paler, colder band
            // gathers at the top edge of the pane — the same treatment the
            // shared material wears, read from the one season flag.
            if (com.music.sonariq.ui.player.WinterGlass.frostEdges) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFEAFBFF).copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = size.height * 0.25f,
                    ),
                    size = size,
                )
            }
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = GLASS_RESOLUTION_SCALE,
    )
}
