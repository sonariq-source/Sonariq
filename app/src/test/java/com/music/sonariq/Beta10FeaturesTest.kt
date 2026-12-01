package com.music.sonariq

import com.music.sonariq.data.settings.LiveTheme
import com.music.sonariq.data.settings.PlayerStyle
import com.music.sonariq.download.DownloadAllPhase
import com.music.sonariq.download.DownloadState
import com.music.sonariq.download.downloadAllState
import com.music.sonariq.playback.VinylMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pure logic behind beta10's player style, live themes and download-all. */
class Beta10FeaturesTest {

    // ---- Live themes ----

    @Test
    fun liveTheme_persistedNamesRoundTrip() {
        for (theme in LiveTheme.entries) {
            assertEquals(theme, LiveTheme.fromPersistedName(theme.name))
        }
        assertEquals(LiveTheme.OFF, LiveTheme.fromPersistedName(null))
        assertEquals(LiveTheme.OFF, LiveTheme.fromPersistedName("nope"))
    }

    @Test
    fun liveTheme_particleCapsStayWithinBudget() {
        for (theme in LiveTheme.entries) {
            assertTrue(theme.particleCap <= 72)
        }
        assertEquals(0, LiveTheme.OFF.particleCap)
        assertTrue(LiveTheme.AURORA.usesGradientMotion)
        assertTrue(LiveTheme.NEON.usesGradientMotion)
    }

    // ---- Player style ----

    @Test
    fun playerStyle_persistedNamesRoundTrip() {
        for (style in PlayerStyle.entries) {
            assertEquals(style, PlayerStyle.fromPersistedName(style.name))
        }
        assertEquals(PlayerStyle.VINYL, PlayerStyle.fromPersistedName(null))
        assertEquals(PlayerStyle.VINYL, PlayerStyle.fromPersistedName("bogus"))
    }

    @Test
    fun playerStyle_explicitChoicesSurviveTheVinylDefault() {
        assertEquals(PlayerStyle.AMBIENT, PlayerStyle.fromPersistedName("AMBIENT"))
        assertEquals(PlayerStyle.VINYL, PlayerStyle.fromPersistedName("VINYL"))
        assertEquals(PlayerStyle.VINYL, PlayerStyle.fromPersistedName(null))
        assertEquals(PlayerStyle.VINYL, PlayerStyle.fromPersistedName(""))
    }

    // ---- Vinyl mapping ----

    @Test
    fun vinyl_fractionClampsAndHandlesUnknownDuration() {
        assertEquals(0.5f, VinylMath.fraction(500, 1000), 0.001f)
        assertEquals(1f, VinylMath.fraction(1500, 1000), 0.001f)
        assertEquals(0f, VinylMath.fraction(-5, 1000), 0.001f)
        assertEquals(0f, VinylMath.fraction(500, 0), 0.001f)
        assertEquals(500L, VinylMath.positionForFraction(0.5f, 1000))
        assertEquals(0L, VinylMath.positionForFraction(0.5f, 0))
    }

    @Test
    fun vinyl_pointMappingIsClockwiseFromTwelve() {
        // Twelve o'clock is the start, three o'clock a quarter, six half.
        assertEquals(0f, VinylMath.fractionForPoint(0f, -10f), 0.001f)
        assertEquals(0.25f, VinylMath.fractionForPoint(10f, 0f), 0.001f)
        assertEquals(0.5f, VinylMath.fractionForPoint(0f, 10f), 0.001f)
        assertEquals(0.75f, VinylMath.fractionForPoint(-10f, 0f), 0.001f)
        assertEquals(0f, VinylMath.fractionForPoint(0f, 0f), 0.001f)
    }

    @Test
    fun vinyl_sweepAndRotation() {
        assertEquals(180f, VinylMath.sweepDegrees(0.5f), 0.001f)
        assertEquals(360f, VinylMath.sweepDegrees(2f), 0.001f)
        assertEquals(18f, VinylMath.rotationDegrees(1000), 0.001f)
        assertEquals(0f, VinylMath.rotationDegrees(-100), 0.001f)
    }

    @Test
    fun vinylArc_discIsAnchoredAtTheTopLeftCorner() {
        val g = VinylMath.arcGeometry(400f, 800f, 14f, 18f, 14f, 120f)
        assertEquals(0f, g.discCentreX, 0.001f)
        assertEquals(0f, g.discCentreY, 0.001f)
        assertEquals(200f, g.lyricsCentreX, 0.001f)
        assertEquals(120f - g.discRadius, g.lyricsCentreY, 0.001f)
        assertEquals(g.discRadius + 18f, g.arcRadius, 0.001f)
        assertEquals(g.arcRadius + 14f, g.textRadius, 0.001f)
        assertEquals(0.84f, VinylMath.LABEL_FRACTION, 0.001f)
        assertEquals(18f, VinylMath.DEGREES_PER_SECOND, 0.001f)
    }

    @Test
    fun vinylArc_fractionRoundTripsThroughPoints() {
        val g = VinylMath.arcGeometry(400f, 800f, 14f, 18f, 14f, 120f)
        for (t in listOf(0f, 0.5f, 1f)) {
            val (cx, cy) = VinylMath.centreAt(g, t)
            for (f in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val angle = VinylMath.angleForFraction(g, t, f)
                val (x, y) = VinylMath.pointOnCircle(cx, cy, g.arcRadius, angle)
                assertEquals(f, VinylMath.fractionForArcPoint(g, t, x - cx, y - cy), 0.01f)
            }
        }
        // The lyrics arc is symmetric about the bottom of its circle.
        val mid = VinylMath.angleForFraction(g, 1f, 0.5f)
        assertEquals((Math.PI / 2).toFloat(), mid, 0.01f)
        // The morph centre travels from the corner to top-centre.
        val (mx, my) = VinylMath.centreAt(g, 0.5f)
        assertEquals(100f, mx, 0.001f)
        assertEquals(g.lyricsCentreY / 2f, my, 0.001f)
    }

    @Test
    fun vinylArc_labelRotationKeepsFeetOnTheCircle() {
        // At the bottom of the circle the numeral stands upright.
        assertEquals(0f, VinylMath.labelRotationDegrees((Math.PI / 2).toFloat()), 0.5f)
        // At the right-hand side it lies rotated a quarter turn.
        assertEquals(-90f, VinylMath.labelRotationDegrees(0f), 0.5f)
    }

    // ---- Download-all aggregation ----

    @Test
    fun downloadAll_idleUntilEveryTrackSaved() {
        val ids = listOf("a", "b", "c")
        val partial = downloadAllState(ids, saved = setOf("a"), active = emptyMap(), requestedIds = emptySet())
        assertEquals(DownloadAllPhase.IDLE, partial.phase)
        assertEquals(1, partial.savedCount)
        assertEquals(3, partial.total)
        val done = downloadAllState(ids, saved = setOf("a", "b", "c"), active = emptyMap(), requestedIds = emptySet())
        assertEquals(DownloadAllPhase.SAVED, done.phase)
        assertEquals(3, done.savedCount)
    }

    @Test
    fun downloadAll_downloadingOnlyForOwnRequestedTracks() {
        val ids = listOf("a", "b")
        val own = downloadAllState(
            ids,
            saved = emptySet(),
            active = mapOf("a" to DownloadState.Running(0.5f)),
            requestedIds = setOf("a"),
        )
        assertEquals(DownloadAllPhase.DOWNLOADING, own.phase)
        // The same track running for another collection does not count.
        val other = downloadAllState(
            ids,
            saved = emptySet(),
            active = mapOf("a" to DownloadState.Running(0.5f)),
            requestedIds = emptySet(),
        )
        assertEquals(DownloadAllPhase.IDLE, other.phase)
        // A failure is not a wait.
        val failed = downloadAllState(
            ids,
            saved = emptySet(),
            active = mapOf("a" to DownloadState.Failed("boom")),
            requestedIds = setOf("a"),
        )
        assertEquals(DownloadAllPhase.IDLE, failed.phase)
    }

    @Test
    fun downloadAll_emptyCollectionIsIdle() {
        val state = downloadAllState(emptyList(), saved = emptySet(), active = emptyMap(), requestedIds = emptySet())
        assertEquals(DownloadAllPhase.IDLE, state.phase)
        assertEquals(0, state.total)
    }
}
