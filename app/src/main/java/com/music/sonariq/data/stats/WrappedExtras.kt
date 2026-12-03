package com.music.sonariq.data.stats

import com.music.sonariq.data.model.Song
import java.time.LocalDate
import java.time.YearMonth

/**
 * Pure reductions over the stats engine's stored buckets, kept apart from
 * [ListeningStats].
 *
 * Nothing here reads the disk and nothing knows about the device, so the
 * whole file is unit-testable, and a figure that looks wrong on the page can
 * be chased to the arithmetic that produced it rather than to a merge.
 */

// ── The year's first day ────────────────────────────────────────────────────

/** One track played on a year's first listening day, and how often. */
data class YearStartTrack(val song: Song, val playsThatDay: Int)

/**
 * A year's first listening day and what was played on it.
 *
 * [isYearStart] separates the tidy case — listening began on the first of
 * January itself — from a year whose first plays landed later, which the
 * page words differently rather than back-dating.
 */
data class YearStart(val date: LocalDate, val tracks: List<YearStartTrack>) {
    val isYearStart: Boolean get() = date.dayOfYear == 1
}

/**
 * The [YearStart] inside one month [bucket], or null when it holds none.
 *
 * The earliest day with any listening is the day — not the busiest, which
 * would crown a day in the middle of the month as the year's opening. Days
 * are day-of-month keys inside the bucket, so a key past the month's own
 * length (a damaged or foreign bucket) is ignored rather than trusted. The
 * day's tracks are the ones played on it, most-played first.
 */
fun yearStartFrom(bucket: StoredBucket): YearStart? {
    val month = runCatching { YearMonth.parse(bucket.month) }.getOrNull() ?: return null
    val length = month.lengthOfMonth()
    val day = bucket.days.entries
        .filter { (dayOfMonth, ms) -> ms > 0 && dayOfMonth in 1..length }
        .minByOrNull { it.key }
        ?.key ?: return null
    val tracks = bucket.tracks.mapNotNull { track ->
        val plays = track.dayPlays[day] ?: 0
        if (plays <= 0) {
            null
        } else {
            YearStartTrack(
                song = Song(
                    videoId = track.id,
                    title = track.title,
                    artist = track.artist,
                    thumbnailUrl = track.art,
                    artistId = track.artistId,
                    albumId = track.albumId,
                    albumName = track.album,
                ),
                playsThatDay = plays,
            )
        }
    }.sortedWith(
        compareByDescending<YearStartTrack> { it.playsThatDay }.thenBy { it.song.title },
    )
    if (tracks.isEmpty()) return null
    return YearStart(date = month.atDay(day), tracks = tracks)
}

// ── Streaks ───────────────────────────────────────────────────────────────

/**
 * The longest run of consecutive days with listening in [days].
 *
 * [days] maps `YYYY-MM-DD` to milliseconds, the shape the merged buckets
 * already keep. A day counts only with time on it; keys that do not parse
 * as dates are ignored rather than breaking the run they sit inside. Zero
 * for an empty map — there is no streak to speak of.
 */
fun longestStreakOf(days: Map<String, Long>): Int {
    val dates = days.entries.mapNotNull { (key, ms) ->
        if (ms <= 0L) null else runCatching { LocalDate.parse(key) }.getOrNull()
    }.toSortedSet()
    var best = 0
    var run = 0
    var previous: LocalDate? = null
    for (date in dates) {
        run = if (previous != null && date == previous.plusDays(1)) run + 1 else 1
        if (run > best) best = run
        previous = date
    }
    return best
}
