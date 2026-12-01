package com.music.sonariq.playback

import kotlin.math.PI
import kotlin.math.atan2

/**
 * The pure geometry of the vinyl player: how far through a track the ring
 * sits, where a touch on the ring points, and how fast the record turns.
 * Kept free of any UI so the mapping can be pinned by unit tests.
 */
object VinylMath {

    /** Degrees the record turns per second while playing (33 rpm). */
    const val DEGREES_PER_SECOND: Float = 198f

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
}
