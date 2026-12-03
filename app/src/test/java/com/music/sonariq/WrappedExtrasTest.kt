package com.music.sonariq

import com.music.sonariq.data.model.Song
import com.music.sonariq.data.stats.RankedEntry
import com.music.sonariq.data.stats.RankedSong
import com.music.sonariq.data.stats.ReplayPeriod
import com.music.sonariq.data.stats.ReplaySummary
import com.music.sonariq.data.stats.SoundStatus
import com.music.sonariq.data.stats.StatusMetric
import com.music.sonariq.data.stats.StoredBucket
import com.music.sonariq.data.stats.TrackEntry
import com.music.sonariq.data.stats.WrappedPlace
import com.music.sonariq.data.stats.listeningPlaceFor
import com.music.sonariq.data.stats.longestStreakOf
import com.music.sonariq.data.stats.rankPlaylists
import com.music.sonariq.data.stats.soundStatusFor
import com.music.sonariq.data.stats.yearStartFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The pure arithmetic behind Wrapped: the sound status and its priority
 * order, the listening place, playlist ranking, the year's first day and
 * the longest streak. All fixtures are built from the real summary and
 * bucket shapes, so a change to those shapes breaks here first.
 */
class WrappedExtrasTest {

    private fun entry(title: String, ms: Long = 0L, plays: Int = 0) =
        RankedEntry(title, null, null, null, ms, plays)

    private fun song(id: String, title: String = "Song $id") =
        RankedSong(Song(videoId = id, title = title, artist = "Artist $id", thumbnailUrl = null), 0L, 0)

    private fun summary(
        totalPlays: Int = 100,
        totalMs: Long = 6_000_000L,
        songs: List<RankedSong> = listOf(song("s1")),
        artists: List<RankedEntry> = listOf(entry("Top Artist", plays = 10)),
        genres: List<RankedEntry> = emptyList(),
        distinctSongs: Int = 50,
        distinctArtists: Int = 20,
    ) = ReplaySummary(
        period = ReplayPeriod.THIS_YEAR,
        label = "2026",
        totalMs = totalMs,
        totalPlays = totalPlays,
        songs = songs,
        artists = artists,
        albums = emptyList(),
        genres = genres,
        hourOfDay = List(24) { 0L },
        busiestDay = null,
        busiestDayMs = 0L,
        distinctSongs = distinctSongs,
        distinctArtists = distinctArtists,
        distinctAlbums = 0,
        since = "2026-01",
    )

    // ── soundStatusFor ──────────────────────────────────────────────────────

    @Test
    fun `devoted at a top artist share of exactly 35`() {
        val result = soundStatusFor(
            summary(
                totalPlays = 100,
                artists = listOf(entry("Top Artist", plays = 35)),
                distinctSongs = 20,
            ),
        )
        assertEquals(SoundStatus.DEVOTED, result?.status)
        assertEquals(StatusMetric.TOP_ARTIST_SHARE_PCT, result?.metric)
        assertEquals(35L, result?.metricValue)
    }

    @Test
    fun `a share of 34 is not devoted and falls through`() {
        // Nothing narrower matches either: the average is under three plays
        // a song, the artist count is mid-range, plays per artist is low and
        // the one genre holds all the minutes, so the year is an all-rounder's.
        val result = soundStatusFor(
            summary(
                totalPlays = 100,
                totalMs = 6_000_000L,
                artists = listOf(entry("Top Artist", plays = 34)),
                genres = listOf(entry("Rock", ms = 6_000_000L)),
                distinctSongs = 50,
                distinctArtists = 10,
            ),
        )
        assertEquals(SoundStatus.ALL_ROUNDER, result?.status)
        assertEquals(StatusMetric.TOTAL_PLAYS, result?.metric)
        assertEquals(100L, result?.metricValue)
    }

    @Test
    fun `on repeat when the average reaches three plays per song`() {
        val result = soundStatusFor(
            summary(
                totalPlays = 100,
                artists = listOf(entry("Top Artist", plays = 20)),
                distinctSongs = 20,
            ),
        )
        assertEquals(SoundStatus.ON_REPEAT, result?.status)
        assertEquals(StatusMetric.AVG_PLAYS_PER_SONG_X10, result?.metric)
        assertEquals(50L, result?.metricValue)
    }

    @Test
    fun `wanderer spreads wide with no artist holding the year`() {
        val result = soundStatusFor(
            summary(
                totalPlays = 200,
                artists = listOf(entry("Top Artist", plays = 10)),
                distinctSongs = 100,
                distinctArtists = 45,
            ),
        )
        assertEquals(SoundStatus.WANDERER, result?.status)
        assertEquals(StatusMetric.DISTINCT_ARTISTS, result?.metric)
        assertEquals(45L, result?.metricValue)
    }

    @Test
    fun `explorer covers many genres with none dominating`() {
        val genres = listOf("Rock", "Jazz", "Folk", "Soul", "Latin", "Ambient")
            .map { entry(it, ms = 1_000_000L) }
        val result = soundStatusFor(
            summary(
                totalPlays = 100,
                totalMs = 6_000_000L,
                artists = listOf(entry("Top Artist", plays = 20)),
                genres = genres,
                distinctSongs = 50,
                distinctArtists = 30,
            ),
        )
        assertEquals(SoundStatus.EXPLORER, result?.status)
        assertEquals(StatusMetric.DISTINCT_GENRES, result?.metric)
        assertEquals(6L, result?.metricValue)
    }

    @Test
    fun `deep diver plays a small shelf hard`() {
        val result = soundStatusFor(
            summary(
                totalPlays = 300,
                artists = listOf(entry("Top Artist", plays = 30)),
                distinctSongs = 150,
                distinctArtists = 10,
            ),
        )
        assertEquals(SoundStatus.DEEP_DIVER, result?.status)
        assertEquals(StatusMetric.PLAYS_PER_ARTIST, result?.metric)
        assertEquals(30L, result?.metricValue)
    }

    @Test
    fun `all rounder is the honest fallback`() {
        val result = soundStatusFor(
            summary(
                totalPlays = 50,
                artists = listOf(entry("Top Artist", plays = 10)),
                genres = listOf(entry("Rock", ms = 3_000_000L), entry("Pop", ms = 3_000_000L)),
                distinctSongs = 25,
                distinctArtists = 20,
            ),
        )
        assertEquals(SoundStatus.ALL_ROUNDER, result?.status)
        assertEquals(StatusMetric.TOTAL_PLAYS, result?.metric)
        assertEquals(50L, result?.metricValue)
    }

    @Test
    fun `thin years have no status`() {
        assertNull(soundStatusFor(summary(totalPlays = 9)))
        assertNull(soundStatusFor(summary(distinctSongs = 4)))
        assertNull(soundStatusFor(summary(artists = emptyList())))
    }

    // ── listeningPlaceFor ───────────────────────────────────────────────────

    @Test
    fun `k-pop is placed by its tradition not by pop`() {
        assertEquals(
            WrappedPlace.ARCADE,
            listeningPlaceFor(listOf(entry("K-Pop")), null),
        )
    }

    @Test
    fun `heavy metal goes to the storm highway`() {
        assertEquals(
            WrappedPlace.STORM_HIGHWAY,
            listeningPlaceFor(listOf(entry("Heavy Metal")), null),
        )
    }

    @Test
    fun `the ranked walk skips an unmatched first genre`() {
        assertEquals(
            WrappedPlace.BASEMENT_CLUB,
            listeningPlaceFor(listOf(entry("Vaporwave"), entry("Jazz")), null),
        )
    }

    @Test
    fun `the first matching genre wins over a later one`() {
        assertEquals(
            WrappedPlace.GARAGE_STUDIO,
            listeningPlaceFor(listOf(entry("Indie Rock"), entry("Jazz")), null),
        )
    }

    @Test
    fun `peak hour places a year with no matching genre`() {
        assertEquals(WrappedPlace.NIGHT_BUS, listeningPlaceFor(emptyList(), 23))
        assertEquals(WrappedPlace.NIGHT_BUS, listeningPlaceFor(emptyList(), 2))
        assertEquals(WrappedPlace.SUNRISE_KITCHEN, listeningPlaceFor(emptyList(), 7))
        assertEquals(WrappedPlace.PARK_BENCH, listeningPlaceFor(emptyList(), 13))
        assertEquals(WrappedPlace.BALCONY_STREET, listeningPlaceFor(emptyList(), 19))
    }

    @Test
    fun `no genre and no peak hour is no place`() {
        assertNull(listeningPlaceFor(emptyList(), null))
        assertNull(listeningPlaceFor(listOf(entry("Vaporwave")), null))
    }

    // ── rankPlaylists ───────────────────────────────────────────────────────

    @Test
    fun `playlist plays are the sum of their songs`() {
        val ranked = rankPlaylists(
            playlists = listOf(
                "Road" to listOf("a", "b", "c"),
                "Quiet" to listOf("d"),
            ),
            playsByTrack = mapOf("a" to 3, "b" to 2, "d" to 4),
        )
        assertEquals(2, ranked.size)
        assertEquals("Road", ranked[0].title)
        assertEquals(5, ranked[0].plays)
        assertEquals(2, ranked[0].songsHeard)
        assertEquals(3, ranked[0].songCount)
        assertEquals("Quiet", ranked[1].title)
        assertEquals(4, ranked[1].plays)
    }

    @Test
    fun `playlists with no plays are not ranked`() {
        val ranked = rankPlaylists(
            playlists = listOf(
                "Heard" to listOf("a"),
                "Untouched" to listOf("z"),
                "Empty" to emptyList(),
            ),
            playsByTrack = mapOf("a" to 1, "z" to 0),
        )
        assertEquals(listOf("Heard"), ranked.map { it.title })
    }

    @Test
    fun `ties break on the title folded and the limit applies`() {
        val ranked = rankPlaylists(
            playlists = listOf(
                "Bravo" to listOf("a"),
                "alpha" to listOf("b"),
                "Charlie" to listOf("c"),
            ),
            playsByTrack = mapOf("a" to 5, "b" to 5, "c" to 5),
            limit = 2,
        )
        assertEquals(listOf("alpha", "Bravo"), ranked.map { it.title })
    }

    // ── yearStartFrom ───────────────────────────────────────────────────────

    private fun track(id: String, title: String, dayPlays: Map<Int, Int>) = TrackEntry(
        id = id,
        title = title,
        artist = "Artist $id",
        dayPlays = dayPlays.toMutableMap(),
    )

    @Test
    fun `the earliest day with listening is the year start`() {
        // Day 12 has far more listening; day 5 still opens the year.
        val bucket = StoredBucket(
            month = "2026-03",
            tracks = listOf(
                track("t1", "First Song", mapOf(5 to 2, 12 to 9)),
                track("t2", "Second Song", mapOf(5 to 3)),
                track("t3", "Later Song", mapOf(12 to 4)),
            ),
            days = mapOf(5 to 1_000L, 12 to 9_000L),
        )
        val start = yearStartFrom(bucket)
        assertEquals(LocalDate.of(2026, 3, 5), start?.date)
        assertFalse(start!!.isYearStart)
        assertEquals(listOf("t2", "t1"), start.tracks.map { it.song.videoId })
        assertEquals(listOf(3, 2), start.tracks.map { it.playsThatDay })
    }

    @Test
    fun `listening on the first of january is a true year start`() {
        val bucket = StoredBucket(
            month = "2026-01",
            tracks = listOf(track("t1", "Opener", mapOf(1 to 1))),
            days = mapOf(1 to 500L),
        )
        val start = yearStartFrom(bucket)
        assertEquals(LocalDate.of(2026, 1, 1), start?.date)
        assertTrue(start!!.isYearStart)
    }

    @Test
    fun `an empty bucket has no year start`() {
        assertNull(yearStartFrom(StoredBucket(month = "2026-03")))
    }

    @Test
    fun `a day past the month's length is ignored`() {
        // February 2026 has 28 days; the 30th is not a day it can hold.
        val bucket = StoredBucket(
            month = "2026-02",
            tracks = listOf(track("t1", "Real Day", mapOf(10 to 1))),
            days = mapOf(30 to 9_999L, 10 to 100L),
        )
        assertEquals(LocalDate.of(2026, 2, 10), yearStartFrom(bucket)?.date)
        val onlyImpossible = StoredBucket(
            month = "2026-02",
            tracks = listOf(track("t1", "Ghost", mapOf(30 to 1))),
            days = mapOf(30 to 9_999L),
        )
        assertNull(yearStartFrom(onlyImpossible))
    }

    // ── longestStreakOf ─────────────────────────────────────────────────────

    @Test
    fun `a streak runs across a month boundary`() {
        val days = mapOf(
            "2026-01-30" to 100L,
            "2026-01-31" to 100L,
            "2026-02-01" to 100L,
            "2026-02-02" to 100L,
            "2026-02-10" to 100L,
        )
        assertEquals(4, longestStreakOf(days))
    }

    @Test
    fun `a gap breaks the run`() {
        val days = mapOf(
            "2026-03-01" to 100L,
            "2026-03-02" to 100L,
            "2026-03-04" to 100L,
            "2026-03-05" to 100L,
            "2026-03-06" to 100L,
        )
        assertEquals(3, longestStreakOf(days))
    }

    @Test
    fun `empty and silent days give no streak`() {
        assertEquals(0, longestStreakOf(emptyMap()))
        assertEquals(
            1,
            longestStreakOf(
                mapOf("2026-03-01" to 100L, "2026-03-02" to 0L, "2026-03-03" to 100L),
            ),
        )
    }
}
