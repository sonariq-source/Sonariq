package com.music.sonariq

import com.music.sonariq.playback.VinylMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards added in the beta18 vinyl audit: fraction seeks mean nothing
 * without a known duration, and the tonearm geometry must stay finite
 * for a zero-size disc (a first frame, a hidden player) instead of
 * dividing by a zero pivot distance and producing NaN.
 */
class VinylMathGuardsTest {

    @Test
    fun canSeekNeedsAKnownDuration() {
        assertFalse(VinylMath.canSeek(0L))
        assertFalse(VinylMath.canSeek(-5L))
        assertTrue(VinylMath.canSeek(1L))
        assertTrue(VinylMath.canSeek(60_000L))
    }

    @Test
    fun tonearmTipIsFiniteAtZeroRadius() {
        val (x, y) = VinylMath.tonearmTip(0.5f, 0f)
        assertEquals(0f, x, 0.001f)
        assertEquals(0f, y, 0.001f)
    }

    @Test
    fun tonearmTipIsFiniteAtNegativeRadius() {
        val (x, y) = VinylMath.tonearmTip(0.5f, -10f)
        assertTrue(x.isFinite() && y.isFinite())
    }

    @Test
    fun tonearmAnglesAreFiniteAtZeroRadius() {
        assertEquals(0f, VinylMath.tonearmAngleDegrees(0.5f, 0f), 0.001f)
        assertTrue(VinylMath.tonearmParkedAngleDegrees(0f).isFinite())
    }

    @Test
    fun tonearmTipRidesTheGrooveCircle() {
        val radius = 100f
        for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val (x, y) = VinylMath.tonearmTip(progress, radius)
            val distance = kotlin.math.sqrt(x * x + y * y)
            assertEquals(VinylMath.grooveRadius(progress, radius), distance, 0.5f)
        }
    }
}
