package com.music.sonariq.playback

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The pure geometry of the vinyl player: how far through a track the ring
 * sits, where a touch on the ring points, how fast the record turns, and
 * the centred-disc layout of the full-screen vinyl page. Kept free of
 * any UI so the mapping can be pinned by unit tests.
 */
object VinylMath {

    /** Degrees the record turns per second while playing (3 revolutions per minute). */
    const val DEGREES_PER_SECOND: Float = 18f

    /** The cover label's diameter as a fraction of the disc's diameter. */
    const val LABEL_FRACTION: Float = 0.36f

    /** The disc's diameter as a fraction of the available width. */
    const val DISC_WIDTH_FRACTION: Float = 0.86f

    /** Played fraction of a track, clamped to 0..1; 0 when duration is unknown. */
    fun fraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * The played fraction a point on a straight progress line names:
     * [xPx] along a line [widthPx] wide, clamped to 0..1; 0 when the
     * width is unknown. The landscape player's seek line maps touches
     * through this, the way the ring maps them through [fractionForPoint].
     */
    fun fractionForLinearPoint(xPx: Float, widthPx: Float): Float {
        if (widthPx <= 0f) return 0f
        return (xPx / widthPx).coerceIn(0f, 1f)
    }

    /** The position a played fraction names, in milliseconds. */
    fun positionForFraction(fraction: Float, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        return (fraction.coerceIn(0f, 1f) * durationMs).toLong()
    }

    /**
     * The played fraction a point on the ring names. Angles are measured
     * clockwise from twelve o'clock, matching how the ring is drawn:
     * [dx]/[dy] are offsets from the centre in pixels, y growing downwards.
     */
    fun fractionForPoint(dx: Float, dy: Float): Float {
        if (dx == 0f && dy == 0f) return 0f
        var degrees = atan2(dx.toDouble(), -dy.toDouble()) * 180.0 / PI
        if (degrees < 0.0) degrees += 360.0
        return (degrees / 360.0).toFloat()
    }

    /**
     * The offset from a circle's centre of the point at [fraction] around
     * it, clockwise from twelve o'clock — the inverse of [fractionForPoint].
     */
    fun pointForFraction(fraction: Float, radius: Float): Pair<Float, Float> {
        val angle = fraction.coerceIn(0f, 1f).toDouble() * 2.0 * PI
        return (sin(angle) * radius).toFloat() to (-cos(angle) * radius).toFloat()
    }

    /** The sweep angle the progress ring draws for a played fraction. */
    fun sweepDegrees(fraction: Float): Float = fraction.coerceIn(0f, 1f) * 360f

    // ---- Tap targets on the record ----

    /** What a tap on the record assembly means, by where it lands. */
    enum class VinylTapTarget { DISC, RING, NONE }

    /**
     * Resolves a tap [radiusPx] from the centre of the record assembly
     * to its target. The progress ring owns its band — [ringRadiusPx]
     * plus or minus [ringBandHalfWidthPx] — and wins where the band
     * overlaps the disc's outer grooves, so a seek tap near the rim
     * never toggles playback. Inside the band, the disc body itself
     * ([discRadiusPx] and in) is the play/pause target. Anything
     * outside both is no target at all.
     */
    fun tapTarget(
        radiusPx: Float,
        discRadiusPx: Float,
        ringRadiusPx: Float,
        ringBandHalfWidthPx: Float,
    ): VinylTapTarget = when {
        radiusPx >= 0f && kotlin.math.abs(radiusPx - ringRadiusPx) <= ringBandHalfWidthPx ->
            VinylTapTarget.RING
        radiusPx >= 0f && radiusPx <= discRadiusPx -> VinylTapTarget.DISC
        else -> VinylTapTarget.NONE
    }

    // ---- What sits at the top of the portrait player ----

    /** What the portrait player's top slot shows. */
    enum class LyricsTopVisual { RECORD, SQUARE_ARTWORK }

    /**
     * The top slot's visual: the clean lyrics view (portrait, lyrics
     * open, queue closed) shows the track's square artwork instead of
     * the record; every other shape — the full player, the queue view,
     * and landscape in any state — keeps the record.
     */
    fun lyricsTopVisual(
        landscape: Boolean,
        lyricsOpen: Boolean,
        queueOpen: Boolean,
    ): LyricsTopVisual =
        if (!landscape && lyricsOpen && !queueOpen) {
            LyricsTopVisual.SQUARE_ARTWORK
        } else {
            LyricsTopVisual.RECORD
        }

    /** Rotation after [elapsedMs] of playing at full speed. */
    fun rotationDegrees(elapsedMs: Long): Float =
        (elapsedMs.coerceAtLeast(0L) / 1000f * DEGREES_PER_SECOND) % 360f

    /** Whether the designed fallback label must stand in for the artwork. */
    fun useFallbackLabel(hasArtwork: Boolean, artworkLoaded: Boolean): Boolean =
        !hasArtwork || !artworkLoaded

    // ---- The centred-disc layout ----

    /**
     * Geometry of the centred record: a disc centred horizontally in the
     * available box, its label, and the progress ring just outside it.
     * All values are pixels in the box's space.
     */
    data class CentredDiscGeometry(
        val discDiameter: Float,
        val discRadius: Float,
        val centreX: Float,
        val centreY: Float,
        val labelDiameter: Float,
        /** Radius of the progress ring: just outside the disc's rim. */
        val ringRadius: Float,
        val ringDiameter: Float,
    )

    /**
     * The centred disc for a box of [widthPx] by [heightPx]. The diameter
     * is [DISC_WIDTH_FRACTION] of the width, shrunk when the height left
     * after [verticalReservePx] (the stacks above and below the record)
     * cannot hold it, so the record never crowds the bottom stack.
     * [ringGapPx] sits the progress ring outside the rim.
     */
    fun centredDiscGeometry(
        widthPx: Float,
        heightPx: Float,
        verticalReservePx: Float = 0f,
        ringGapPx: Float = 0f,
    ): CentredDiscGeometry {
        val byWidth = widthPx * DISC_WIDTH_FRACTION
        val byHeight = (heightPx - verticalReservePx).coerceAtLeast(0f)
        val diameter = min(byWidth, byHeight)
        val radius = diameter / 2f
        return CentredDiscGeometry(
            discDiameter = diameter,
            discRadius = radius,
            centreX = widthPx / 2f,
            centreY = heightPx / 2f,
            labelDiameter = diameter * LABEL_FRACTION,
            ringRadius = radius + ringGapPx,
            ringDiameter = (radius + ringGapPx) * 2f,
        )
    }

    // ---- The dedicated landscape vinyl layout ----

    /** Which shape the dedicated landscape vinyl layout takes. */
    enum class VinylLandscapeVariant { PHONE_COMPACT, TABLET }

    /**
     * Height in dp below which the landscape vinyl layout compacts.
     * Mirrors the standard landscape player's compact threshold
     * (LANDSCAPE_COMPACT_HEIGHT, 440.dp in LandscapePlayer.kt); duplicated
     * here so this pure-geometry object stays free of UI dependencies.
     */
    const val LANDSCAPE_COMPACT_HEIGHT_DP: Float = 440f

    /** The landscape vinyl variant for a window of [widthDp] by [heightDp]. */
    fun vinylLandscapeVariant(widthDp: Float, heightDp: Float): VinylLandscapeVariant =
        if (heightDp < LANDSCAPE_COMPACT_HEIGHT_DP) {
            VinylLandscapeVariant.PHONE_COMPACT
        } else {
            VinylLandscapeVariant.TABLET
        }

    /**
     * The landscape turntable's disc diameter in pixels (record plus its
     * progress ring): sized by the height on offer — the full height less
     * [paddingPx] on both sides — and never wider than the left column
     * ([leftColumnWidthPx]). Sane inputs always yield a positive diameter.
     */
    fun vinylLandscapeDiscDiameterPx(
        widthPx: Float,
        heightPx: Float,
        leftColumnWidthPx: Float,
        paddingPx: Float,
    ): Float {
        val byHeight = (heightPx - 2f * paddingPx).coerceAtLeast(0f)
        val byWidth = leftColumnWidthPx.coerceAtLeast(0f)
        val raw = min(byHeight, byWidth)
        return if (raw > 0f) raw.coerceAtLeast(1f) else 0f
    }

    /** Linear interpolation between two values; [t] clamped to 0..1. */
    fun lerp(a: Float, b: Float, t: Float): Float {
        val k = t.coerceIn(0f, 1f)
        return a + (b - a) * k
    }

    /** A point on a circle: centre plus radius at [angleRad]. */
    fun pointOnCircle(cx: Float, cy: Float, radius: Float, angleRad: Float): Pair<Float, Float> =
        (cx + radius * cos(angleRad)) to (cy + radius * sin(angleRad))

    // ---- The tonearm ----
    //
    // A pivoting arm whose cartridge tracks the groove as the track
    // plays. All coordinates are relative to the disc centre, in the
    // same units as [discRadius], with y growing downwards (screen
    // space). The pivot sits up and to the right of the record, as on
    // a real deck.

    /** Radius of the outermost groove, as a fraction of the disc radius. */
    const val OUTER_GROOVE_FRACTION: Float = 0.96f

    /** Radius of the innermost groove, as a fraction of the disc radius. */
    const val INNER_GROOVE_FRACTION: Float = 0.44f

    /** Pivot offset from the disc centre, as fractions of the disc radius. */
    const val PIVOT_X_FRACTION: Float = 0.94f
    const val PIVOT_Y_FRACTION: Float = -0.80f

    /** Arm length from pivot to cartridge tip, as a fraction of the disc radius. */
    const val ARM_LENGTH_FRACTION: Float = 1.30f

    /** How far the parked arm rests past its lead-in position, in degrees. */
    private const val PARK_OFFSET_DEGREES: Float = 14f

    /** The groove radius the stylus rides at [progress] through the track. */
    fun grooveRadius(progress: Float, discRadius: Float): Float =
        lerp(OUTER_GROOVE_FRACTION * discRadius, INNER_GROOVE_FRACTION * discRadius, progress)

    /** The tonearm pivot, relative to the disc centre. */
    fun tonearmPivot(discRadius: Float): Pair<Float, Float> =
        (PIVOT_X_FRACTION * discRadius) to (PIVOT_Y_FRACTION * discRadius)

    /**
     * The cartridge tip at [progress], relative to the disc centre.
     * The tip lies where the circle of arm length around the pivot meets
     * the groove circle around the centre; of the two intersections the
     * one with the larger x is the real deck's side. By construction the
     * tip's distance from the centre is exactly the groove radius.
     */
    fun tonearmTip(progress: Float, discRadius: Float): Pair<Float, Float> {
        val (px, py) = tonearmPivot(discRadius)
        val r = grooveRadius(progress, discRadius)
        val arm = ARM_LENGTH_FRACTION * discRadius
        val d = sqrt(px * px + py * py)
        // Direction from the pivot toward the centre (the disc centre is
        // the origin), and the angle at the pivot of the pivot–centre–tip
        // triangle, from the law of cosines.
        val phi = atan2(-py.toDouble(), -px.toDouble())
        val cosAlpha = ((d * d + arm * arm - r * r) / (2f * d * arm)).coerceIn(-1f, 1f)
        val alpha = acos(cosAlpha.toDouble())
        val plus = (px + arm * cos(phi + alpha)).toFloat() to (py + arm * sin(phi + alpha)).toFloat()
        val minus = (px + arm * cos(phi - alpha)).toFloat() to (py + arm * sin(phi - alpha)).toFloat()
        return if (plus.first >= minus.first) plus else minus
    }

    /** The arm's direction at [progress]: degrees from the pivot to the tip. */
    fun tonearmAngleDegrees(progress: Float, discRadius: Float): Float {
        val (px, py) = tonearmPivot(discRadius)
        val (tx, ty) = tonearmTip(progress, discRadius)
        return (atan2((ty - py).toDouble(), (tx - px).toDouble()) * 180.0 / PI).toFloat()
    }

    /** The tip for an explicit arm direction, relative to the disc centre. */
    fun tonearmTipForAngle(angleDegrees: Float, discRadius: Float): Pair<Float, Float> {
        val (px, py) = tonearmPivot(discRadius)
        val arm = ARM_LENGTH_FRACTION * discRadius
        val rad = angleDegrees.toDouble() * PI / 180.0
        return (px + arm * cos(rad)).toFloat() to (py + arm * sin(rad)).toFloat()
    }

    /**
     * The parked arm direction: the lead-in direction rotated by
     * [PARK_OFFSET_DEGREES] whichever way swings the tip farther from
     * the centre, so the parked cartridge rests clear of the record.
     */
    fun tonearmParkedAngleDegrees(discRadius: Float): Float {
        val base = tonearmAngleDegrees(0f, discRadius)
        fun tipDistance(angle: Float): Float {
            val (tx, ty) = tonearmTipForAngle(angle, discRadius)
            return sqrt(tx * tx + ty * ty)
        }
        val plus = base + PARK_OFFSET_DEGREES
        val minus = base - PARK_OFFSET_DEGREES
        return if (tipDistance(plus) >= tipDistance(minus)) plus else minus
    }
}
