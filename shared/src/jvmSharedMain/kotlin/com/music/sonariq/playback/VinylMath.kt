package com.music.sonariq.playback

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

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

    /** Linear interpolation between two values; [t] clamped to 0..1. */
    fun lerp(a: Float, b: Float, t: Float): Float {
        val k = t.coerceIn(0f, 1f)
        return a + (b - a) * k
    }

    /** A point on a circle: centre plus radius at [angleRad]. */
    fun pointOnCircle(cx: Float, cy: Float, radius: Float, angleRad: Float): Pair<Float, Float> =
        (cx + radius * cos(angleRad)) to (cy + radius * sin(angleRad))
}
