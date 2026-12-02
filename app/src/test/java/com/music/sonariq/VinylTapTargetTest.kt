package com.music.sonariq

import com.music.sonariq.playback.VinylMath
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The pure tap-target resolution behind the vinyl record: the disc body
 * toggles play/pause, the ring band seeks, and the ring wins where its
 * band overlaps the disc's rim. Geometry mirrors the record composable:
 * for a 400px assembly the ring sits at radius 193 (half width minus
 * 7px), its band reaches 30px either side, and the disc rim is at 186
 * (half width minus the disc's 14px inset).
 */
class VinylTapTargetTest {

    private val discRadius = 186f
    private val ringRadius = 193f
    private val bandHalfWidth = 30f

    private fun target(radius: Float): VinylMath.VinylTapTarget =
        VinylMath.tapTarget(radius, discRadius, ringRadius, bandHalfWidth)

    @Test
    fun centreIsDisc() {
        assertEquals(VinylMath.VinylTapTarget.DISC, target(0f))
    }

    @Test
    fun midGrooveIsDisc() {
        assertEquals(VinylMath.VinylTapTarget.DISC, target(100f))
    }

    @Test
    fun discJustInsideRingBandIsDisc() {
        // The band's inner edge is at 163; just inside it the tap is
        // still the disc's, even though it is near the rim.
        assertEquals(VinylMath.VinylTapTarget.DISC, target(162f))
    }

    @Test
    fun ringBandInnerEdgeIsRing() {
        assertEquals(VinylMath.VinylTapTarget.RING, target(163f))
    }

    @Test
    fun ringCentreIsRing() {
        assertEquals(VinylMath.VinylTapTarget.RING, target(ringRadius))
    }

    @Test
    fun ringBandWinsOverDiscRim() {
        // The disc rim (186) lies inside the ring band: the seek wins,
        // so a rim tap never toggles playback by accident.
        assertEquals(VinylMath.VinylTapTarget.RING, target(discRadius))
    }

    @Test
    fun ringBandOuterEdgeIsRing() {
        assertEquals(VinylMath.VinylTapTarget.RING, target(223f))
    }

    @Test
    fun outsideEverythingIsNone() {
        assertEquals(VinylMath.VinylTapTarget.NONE, target(224f))
        assertEquals(VinylMath.VinylTapTarget.NONE, target(400f))
    }

    @Test
    fun negativeRadiusIsNone() {
        assertEquals(VinylMath.VinylTapTarget.NONE, target(-1f))
    }
}
