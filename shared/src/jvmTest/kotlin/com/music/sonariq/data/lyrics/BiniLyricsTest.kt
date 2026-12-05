package com.music.sonariq.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * [BiniLyrics.bestHit]: on the fuzzy (name) path, the hit that wins is
 * the one whose own names identify it as this recording — not simply
 * the first hit a search happened to rank highest.
 */
class BiniLyricsTest {

    private fun hit(
        trackName: String?,
        artistName: String?,
        duration: Int? = null,
    ) = BiniLyrics.Hit(
        trackName = trackName,
        artistName = artistName,
        duration = duration,
        lyricsUrl = "https://example.invalid/lyrics.ttml",
    )

    @Test
    fun bestHitPicksTheIdentityMatchOverAWrongArtistFirstHit() {
        val wrongArtist = hit("Blue Sky", "Second Singer", duration = 200)
        val rightOne = hit("Blue Sky", "First Singer", duration = 205)
        val picked = BiniLyrics.bestHit(
            listOf(wrongArtist, rightOne),
            title = "Blue Sky",
            artist = "First Singer",
            durationMs = 204_000,
        )
        assertEquals(rightOne, picked)
    }

    @Test
    fun bestHitPicksTheClosestDurationAmongIdentityMatches() {
        val far = hit("Blue Sky", "First Singer", duration = 260)
        val near = hit("Blue Sky", "First Singer", duration = 203)
        val picked = BiniLyrics.bestHit(
            listOf(far, near),
            title = "Blue Sky",
            artist = "First Singer",
            durationMs = 204_000,
        )
        assertEquals(near, picked)
    }

    @Test
    fun bestHitFallsBackToFirstWhenNoHitNamesItself() {
        val anonymous = hit(null, null, duration = 200)
        val alsoAnonymous = hit("", "", duration = 205)
        val picked = BiniLyrics.bestHit(
            listOf(anonymous, alsoAnonymous),
            title = "Blue Sky",
            artist = "First Singer",
            durationMs = 204_000,
        )
        assertEquals(anonymous, picked)
    }

    @Test
    fun bestHitIsAMissWhenEveryNamedHitContradicts() {
        val wrongArtist = hit("Blue Sky", "Second Singer", duration = 200)
        val wrongTitle = hit("Grey Sky", "First Singer", duration = 200)
        assertNull(
            BiniLyrics.bestHit(
                listOf(wrongArtist, wrongTitle),
                title = "Blue Sky",
                artist = "First Singer",
                durationMs = 200_000,
            ),
        )
    }
}
