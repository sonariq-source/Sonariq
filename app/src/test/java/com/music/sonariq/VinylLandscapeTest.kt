package com.music.sonariq

import com.music.sonariq.playback.VinylMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure geometry behind the dedicated landscape vinyl layout. */
class VinylLandscapeTest {

    @Test
    fun variant_tabletForTallLandscapeWindow() {
        assertEquals(
            VinylMath.VinylLandscapeVariant.TABLET,
            VinylMath.vinylLandscapeVariant(1280f, 800f),
        )
    }

    @Test
    fun variant_phoneCompactForShortLandscapeWindow() {
        assertEquals(
            VinylMath.VinylLandscapeVariant.PHONE_COMPACT,
            VinylMath.vinylLandscapeVariant(800f, 360f),
        )
    }

    @Test
    fun variant_boundaryAtCompactThreshold() {
        // At the threshold the window is no longer compact; just below
        // it, it is.
        assertEquals(
            VinylMath.VinylLandscapeVariant.TABLET,
            VinylMath.vinylLandscapeVariant(900f, VinylMath.LANDSCAPE_COMPACT_HEIGHT_DP),
        )
        assertEquals(
            VinylMath.VinylLandscapeVariant.PHONE_COMPACT,
            VinylMath.vinylLandscapeVariant(900f, VinylMath.LANDSCAPE_COMPACT_HEIGHT_DP - 1f),
        )
    }

    @Test
    fun discDiameter_heightBound() {
        // Height less padding on both sides is the tighter constraint,
        // taken at the mid-small scale.
        assertEquals(
            226.8f,
            VinylMath.vinylLandscapeDiscDiameterPx(
                widthPx = 1600f, heightPx = 400f, leftColumnWidthPx = 900f, paddingPx = 20f,
            ),
            0.001f,
        )
    }

    @Test
    fun discDiameter_widthBound() {
        // The left column is the tighter constraint, at the same scale.
        assertEquals(
            315f,
            VinylMath.vinylLandscapeDiscDiameterPx(
                widthPx = 1600f, heightPx = 900f, leftColumnWidthPx = 500f, paddingPx = 20f,
            ),
            0.001f,
        )
    }

    @Test
    fun discDiameter_tinySizeStaysPositive() {
        val d = VinylMath.vinylLandscapeDiscDiameterPx(
            widthPx = 60f, heightPx = 30f, leftColumnWidthPx = 30f, paddingPx = 8f,
        )
        assertTrue(d > 0f)
        assertEquals(8.82f, d, 0.001f)
    }

    @Test
    fun discDiameter_scaleIsMidSmall() {
        // The landscape record is deliberately mid-small: the scale sits in
        // the 0.60-0.65 band, and the diameter follows it exactly.
        assertTrue(VinylMath.LANDSCAPE_DISC_SCALE in 0.60f..0.65f)
        assertEquals(
            630f * VinylMath.LANDSCAPE_DISC_SCALE,
            VinylMath.vinylLandscapeDiscDiameterPx(
                widthPx = 1600f, heightPx = 670f, leftColumnWidthPx = 900f, paddingPx = 20f,
            ),
            0.001f,
        )
    }
}
