package com.music.sonariq

import com.music.sonariq.data.stats.StoredBucket
import com.music.sonariq.data.stats.TrackEntry
import com.music.sonariq.data.stats.longestStreakOf
import com.music.sonariq.data.stats.yearStartFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The pure arithmetic behind the year's first day and the longest streak.
 * All fixtures are built from the real bucket shapes, so a change to those
 * shapes breaks here first.
 */
class WrappedExtrasTest {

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
