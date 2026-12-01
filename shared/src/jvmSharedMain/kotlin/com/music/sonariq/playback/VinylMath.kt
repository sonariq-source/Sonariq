package com.music.sonariq.playback

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The pure geometry of the vinyl player: how far through a track the ring
 * sits, where a touch on the ring points, how fast the record turns, and
 * the giant-disc arc layout of the full-screen vinyl page. Kept free of
 * any UI so the mapping can be pinned by unit tests.
 *
 * Arc angles are radians in screen coordinates (y growing downwards),
 * measured from the positive x axis, exactly as [atan2] returns them for
 * a point relative to a centre.
 */
object VinylMath {

    /** Degrees the record turns per second while playing (3 revolutions per minute). */
    const val DEGREES_PER_SECOND: Float = 18f

    /** The cover label's diameter as a fraction of the disc's diameter. */
    const val LABEL_FRACTION: Float = 0.84f

    /** Played fraction of a track, clamped to 0..1; 0 when duration is unknown. */
    fun fraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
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

    /** The sweep angle the progress ring draws for a played fraction. */
    fun sweepDegrees(fraction: Float): Float = fraction.coerceIn(0f, 1f) * 360f

    /** Rotation after [elapsedMs] of playing at full speed. */
    fun rotationDegrees(elapsedMs: Long): Float =
        (elapsedMs.coerceAtLeast(0L) / 1000f * DEGREES_PER_SECOND) % 360f

    // ---- The giant-disc arc layout ----

    /**
     * The disc and time-arc geometry in its two states: the disc state
     * (centre at the screen's top-left corner, only a quarter of the disc
     * visible) and the lyrics state (centre top-centre above the screen,
     * only a curved rim showing). All values are pixels in screen space.
     */
    data class ArcGeometry(
        val discRadius: Float,
        /** Radius of the time arc itself: just outside the disc's rim. */
        val arcRadius: Float,
        /** Radius the travelling elapsed numeral rides on. */
        val textRadius: Float,
        val discCentreX: Float,
        val discCentreY: Float,
        val lyricsCentreX: Float,
        val lyricsCentreY: Float,
        /** Y of the disc's lowest rim point in the lyrics state. */
        val lyricsRimY: Float,
        /** Arc end angles in the disc state: start (track start) to end. */
        val discStartAngle: Float,
        val discEndAngle: Float,
        /** Arc end angles in the lyrics state: a symmetric arc at the top. */
        val lyricsStartAngle: Float,
        val lyricsEndAngle: Float,
    )

    /** Trim applied to each end of the full arc span, as a fraction of it. */
    private const val ARC_END_TRIM = 0.125f

    private fun cut(start: Float, end: Float): Pair<Float, Float> {
        val span = end - start
        return (start + span * ARC_END_TRIM) to (end - span * ARC_END_TRIM)
    }

    /**
     * Geometry for a screen of [widthPx] by [heightPx]. The disc radius
     * follows the reference proportion: as wide as 1.46 screens, capped so
     * the bottom stack keeps its room. [edgeMarginPx] is how close the
     * arc's ends pull to the screen edges; [arcGapPx] sits the arc outside
     * the rim and [textGapPx] sits the numerals outside the arc.
     * [lyricsRimYPx] is where the rim rests in the lyrics state.
     */
    fun arcGeometry(
        widthPx: Float,
        heightPx: Float,
        edgeMarginPx: Float,
        arcGapPx: Float,
        textGapPx: Float,
        lyricsRimYPx: Float,
    ): ArcGeometry {
        val discRadius = min(widthPx * 1.46f, (heightPx - 270f).coerceAtLeast(widthPx * 0.6f))
        val arcRadius = discRadius + arcGapPx
        val textRadius = arcRadius + textGapPx
        fun half(rr: Float): Float =
            asin(min(1f, ((widthPx / 2f - edgeMarginPx) / rr).coerceIn(-1f, 1f)))
        // Disc state: the arc runs from the left edge (below the centre)
        // to the right edge (above it) around the corner-anchored disc.
        val (discStart, discEnd) = cut(
            acos(min(1f, (edgeMarginPx / arcRadius).coerceIn(-1f, 1f))),
            acos(min(1f, ((widthPx - edgeMarginPx) / arcRadius).coerceIn(-1f, 1f))),
        )
        val (lyricsStart, lyricsEnd) = cut(
            (PI / 2 + half(arcRadius)).toFloat(),
            (PI / 2 - half(arcRadius)).toFloat(),
        )
        return ArcGeometry(
            discRadius = discRadius,
            arcRadius = arcRadius,
            textRadius = textRadius,
            discCentreX = 0f,
            discCentreY = 0f,
            lyricsCentreX = widthPx / 2f,
            lyricsCentreY = lyricsRimYPx - discRadius,
            lyricsRimY = lyricsRimYPx,
            discStartAngle = discStart,
            discEndAngle = discEnd,
            lyricsStartAngle = lyricsStart,
            lyricsEndAngle = lyricsEnd,
        )
    }

    /** Linear interpolation between two values; [t] clamped to 0..1. */
    fun lerp(a: Float, b: Float, t: Float): Float {
        val k = t.coerceIn(0f, 1f)
        return a + (b - a) * k
    }

    /** The centre of the disc/arc at morph value [t] (0 disc, 1 lyrics). */
    fun centreAt(geometry: ArcGeometry, t: Float): Pair<Float, Float> =
        lerp(geometry.discCentreX, geometry.lyricsCentreX, t) to
            lerp(geometry.discCentreY, geometry.lyricsCentreY, t)

    /** The arc's start angle at morph value [t]. */
    fun startAngleAt(geometry: ArcGeometry, t: Float): Float =
        lerp(geometry.discStartAngle, geometry.lyricsStartAngle, t)

    /** The arc's end angle at morph value [t]. */
    fun endAngleAt(geometry: ArcGeometry, t: Float): Float =
        lerp(geometry.discEndAngle, geometry.lyricsEndAngle, t)

    /** The angle the playhead sits at for [fraction] along the arc at morph [t]. */
    fun angleForFraction(geometry: ArcGeometry, t: Float, fraction: Float): Float =
        lerp(startAngleAt(geometry, t), endAngleAt(geometry, t), fraction.coerceIn(0f, 1f))

    /** A point on a circle: centre plus radius at [angleRad]. */
    fun pointOnCircle(cx: Float, cy: Float, radius: Float, angleRad: Float): Pair<Float, Float> =
        (cx + radius * cos(angleRad)) to (cy + radius * sin(angleRad))

    /**
     * The played fraction a touch names: [dx]/[dy] are the touch's offsets
     * from the arc's centre, and the arc at morph [t] runs from its start
     * angle to its end angle (either direction).
     */
    fun fractionForArcPoint(geometry: ArcGeometry, t: Float, dx: Float, dy: Float): Float {
        if (dx == 0f && dy == 0f) return 0f
        val start = startAngleAt(geometry, t)
        val end = endAngleAt(geometry, t)
        val angle = atan2(dy, dx)
        return ((angle - start) / (end - start)).coerceIn(0f, 1f)
    }

    /**
     * The rotation (degrees, clockwise) a numeral riding the arc at
     * [angleRad] needs so its feet rest on the text circle and its head
     * points toward the centre.
     */
    fun labelRotationDegrees(angleRad: Float): Float =
        (atan2(-cos(angleRad.toDouble()), sin(angleRad.toDouble())) * 180.0 / PI).toFloat()
}
