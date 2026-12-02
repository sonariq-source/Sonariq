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
    fun vinylDisc_isCentredAtRealLabelProportion() {
        val g = VinylMath.centredDiscGeometry(400f, 800f, verticalReservePx = 200f, ringGapPx = 14f)
        // Diameter is 86% of the width, centred in the box.
        assertEquals(344f, g.discDiameter, 0.001f)
        assertEquals(172f, g.discRadius, 0.001f)
        assertEquals(200f, g.centreX, 0.001f)
        assertEquals(400f, g.centreY, 0.001f)
        // The label is a real vinyl label, not most of the disc.
        assertEquals(0.36f, VinylMath.LABEL_FRACTION, 0.001f)
        assertEquals(344f * 0.36f, g.labelDiameter, 0.001f)
        assertEquals(172f + 14f, g.ringRadius, 0.001f)
        assertEquals(18f, VinylMath.DEGREES_PER_SECOND, 0.001f)
    }

    @Test
    fun vinylDisc_shrinksWhenHeightIsTight() {
        val g = VinylMath.centredDiscGeometry(400f, 500f, verticalReservePx = 200f, ringGapPx = 10f)
        assertEquals(300f, g.discDiameter, 0.001f)
        assertEquals(200f, g.centreX, 0.001f)
        assertEquals(250f, g.centreY, 0.001f)
    }

    @Test
    fun vinylRing_fractionRoundTripsThroughPoints() {
        for (f in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            val (dx, dy) = VinylMath.pointForFraction(f, 100f)
            assertEquals(f, VinylMath.fractionForPoint(dx, dy), 0.001f)
        }
        // Twelve o'clock is the start of the ring.
        val (topX, topY) = VinylMath.pointForFraction(0f, 100f)
        assertEquals(0f, topX, 0.001f)
        assertEquals(-100f, topY, 0.001f)
    }

    @Test
    fun vinylFallbackLabel_onlyWhenArtworkMissingOrUnloaded() {
        assertTrue(VinylMath.useFallbackLabel(hasArtwork = false, artworkLoaded = false))
        assertTrue(VinylMath.useFallbackLabel(hasArtwork = true, artworkLoaded = false))
        assertTrue(!VinylMath.useFallbackLabel(hasArtwork = true, artworkLoaded = true))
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
