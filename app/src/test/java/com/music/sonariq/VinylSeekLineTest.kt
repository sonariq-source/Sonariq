package com.music.sonariq

import com.music.sonariq.playback.VinylMath
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The pure mapping behind the landscape vinyl seek line: a touch along
 * a straight line names a played fraction, clamped at both ends.
 */
class VinylSeekLineTest {

    @Test
    fun startOfLineIsZero() {
        assertEquals(0f, VinylMath.fractionForLinearPoint(0f, 400f), 0.001f)
    }

    @Test
    fun middleOfLineIsHalf() {
        assertEquals(0.5f, VinylMath.fractionForLinearPoint(200f, 400f), 0.001f)
    }

    @Test
    fun endOfLineIsOne() {
        assertEquals(1f, VinylMath.fractionForLinearPoint(400f, 400f), 0.001f)
    }

    @Test
    fun pastTheEndsClamps() {
        assertEquals(0f, VinylMath.fractionForLinearPoint(-20f, 400f), 0.001f)
        assertEquals(1f, VinylMath.fractionForLinearPoint(440f, 400f), 0.001f)
    }

    @Test
    fun unknownWidthIsZero() {
        assertEquals(0f, VinylMath.fractionForLinearPoint(100f, 0f), 0.001f)
        assertEquals(0f, VinylMath.fractionForLinearPoint(100f, -5f), 0.001f)
    }
}
