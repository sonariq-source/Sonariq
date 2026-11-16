package com.music.sonariq

import com.music.sonariq.data.season.SeasonalPlaylists
import com.music.sonariq.data.stats.RankedEntry
import com.music.sonariq.data.stats.ReplayPeriod
import com.music.sonariq.data.stats.ReplaySummary
import com.music.sonariq.data.stats.TrackStats
import com.music.sonariq.data.stats.biggestDiscovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The generated December lists and the Wrapped discovery: pure selections
 * over listening history, pinned so "cozy", "throwback" and "discovery"
 * keep meaning what their labels say — and keep saying nothing at all when
 * the history has nothing behind the label.
 */
class SeasonalPlaylistsTest {

    private fun track(
        id: String,
        plays: Int,
        ms: Long = 180_000L,
        hourPlays: List<Int> = emptyList(),
    ) = TrackStats(
        id = id,
        title = "Track $id",
        artist = "Artist $id",
        album = null,
        albumId = null,
        artistId = null,
        art = null,
        ms = ms,
        plays = plays,
        lastPlayedMs = 0L,
        hourPlays = hourPlays,
    )

    private fun hours(vararg plays: Pair<Int, Int>): List<Int> {
        val pattern = MutableList(24) { 0 }
        plays.forEach { (hour, count) -> pattern[hour] = count }
        return pattern
    }

    // ---- Cozy Winter Mix --------------------------------------------------

    @Test
    fun `cozy mix leaves one-play tracks out`() {
        val tracks = listOf(track("once", plays = 1), track("habit", plays = 4))
        val mix = SeasonalPlaylists.cozySelection(tracks, dayOfYear = 340)
        assertEquals(listOf("habit"), mix.map { it.id })
    }

    @Test
    fun `cozy mix prefers the evening habit over the daytime one`() {
        val evening = track("evening", plays = 6, hourPlays = hours(21 to 5, 22 to 5))
        val daytime = track("daytime", plays = 6, hourPlays = hours(10 to 5, 11 to 5))
        assertTrue(SeasonalPlaylists.cozyScore(evening) > SeasonalPlaylists.cozyScore(daytime))
        val mix = SeasonalPlaylists.cozySelection(listOf(daytime, evening), dayOfYear = 340)
        assertEquals("evening", mix.first().id)
    }

    @Test
    fun `cozy mix rotates with the day of the year`() {
        val tracks = (1..10).map { track("t$it", plays = 12 - it) }
        val dayOne = SeasonalPlaylists.cozySelection(tracks, dayOfYear = 340)
        val dayTwo = SeasonalPlaylists.cozySelection(tracks, dayOfYear = 341)
        // Same songs, same taste — a different doorway in.
        assertEquals(dayOne.map { it.id }.toSet(), dayTwo.map { it.id }.toSet())
        assertTrue(dayOne.first().id != dayTwo.first().id)
        // And the same day always reads the same way.
        assertEquals(dayOne.map { it.id }, SeasonalPlaylists.cozySelection(tracks, 340).map { it.id })
    }

    @Test
    fun `cozy mix of an empty history is empty`() {
        assertTrue(SeasonalPlaylists.cozySelection(emptyList(), dayOfYear = 340).isEmpty())
    }

    // ---- December Throwbacks ----------------------------------------------

    @Test
    fun `throwbacks rank by that month's plays`() {
        val tracks = listOf(
            track("a", plays = 3),
            track("b", plays = 9),
            track("c", plays = 5),
        )
        assertEquals(
            listOf("b", "c", "a"),
            SeasonalPlaylists.throwbackSelection(tracks).map { it.id },
        )
    }

    @Test
    fun `throwbacks of a silent month are empty`() {
        assertTrue(SeasonalPlaylists.throwbackSelection(emptyList()).isEmpty())
        assertTrue(
            SeasonalPlaylists.throwbackSelection(listOf(track("z", plays = 0))).isEmpty(),
        )
    }

    // ---- Biggest discovery --------------------------------------------------

    private fun summary(artists: List<RankedEntry>) = ReplaySummary(
        period = ReplayPeriod.THIS_YEAR,
        label = "2026",
        totalMs = 0L,
        totalPlays = 0,
        songs = emptyList(),
        artists = artists,
        albums = emptyList(),
        genres = emptyList(),
        hourOfDay = emptyList(),
        busiestDay = null,
        busiestDayMs = 0L,
        distinctSongs = 0,
        distinctArtists = 0,
        distinctAlbums = 0,
        since = null,
    )

    private fun artist(name: String, plays: Int) = RankedEntry(
        title = name,
        subtitle = null,
        artworkUrl = null,
        browseId = null,
        ms = plays * 60_000L,
        plays = plays,
    )

    @Test
    fun `discovery is the most played artist first heard this year`() {
        val year = summary(listOf(artist("Old Favourite", 90), artist("New Find", 40)))
        val allTime = summary(listOf(artist("Old Favourite", 400), artist("New Find", 40)))
        assertEquals("New Find", biggestDiscovery(year, allTime)?.title)
    }

    @Test
    fun `no discovery when the whole year is old favourites`() {
        val year = summary(listOf(artist("Old Favourite", 90)))
        val allTime = summary(listOf(artist("Old Favourite", 400)))
        assertNull(biggestDiscovery(year, allTime))
    }

    @Test
    fun `an artist missing from all time is not claimed as a discovery`() {
        // Inconsistent data must not be dressed up as a find.
        val year = summary(listOf(artist("Ghost", 10)))
        val allTime = summary(emptyList())
        assertNull(biggestDiscovery(year, allTime))
    }
}
