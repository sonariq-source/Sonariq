package com.music.sonariq.data.stats

import com.music.sonariq.data.model.Song
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * The derived numbers Wrapped is built from, kept apart from [ListeningStats].
 *
 * Everything here is a pure function of values the stats engine already
 * produces — a [ReplaySummary], a month's [StoredBucket], a list of playlist
 * titles. Nothing reads the disk and nothing knows about the device, so the
 * whole file is unit-testable, and a figure that looks wrong on the page can
 * be chased to the arithmetic that produced it rather than to a merge.
 */

// ── Sound status ────────────────────────────────────────────────────────────

/**
 * The shape of a year of listening, named.
 *
 * One label per listener per year, worked out from the year's own numbers:
 * whether one artist dominated, whether a small shelf was played over and
 * over, whether the listening spread wide or dug deep. The names are the
 * page's, and the order they are tested in is part of the meaning — see
 * [soundStatusFor].
 */
enum class SoundStatus { DEVOTED, ON_REPEAT, WANDERER, EXPLORER, DEEP_DIVER, ALL_ROUNDER }

/** Which figure earned a [SoundStatus], so the page can show its working. */
enum class StatusMetric {
    TOP_ARTIST_SHARE_PCT,
    AVG_PLAYS_PER_SONG_X10,
    DISTINCT_ARTISTS,
    DISTINCT_GENRES,
    PLAYS_PER_ARTIST,
    TOTAL_PLAYS,
}

/**
 * A year's [SoundStatus] with the number that decided it.
 *
 * [metricValue] is in the unit [metric] names: a whole percentage for
 * [StatusMetric.TOP_ARTIST_SHARE_PCT], tenths of a play for
 * [StatusMetric.AVG_PLAYS_PER_SONG_X10] (so 35 reads as 3.5 plays per song),
 * plain counts for the rest.
 */
data class SoundStatusResult(
    val status: SoundStatus,
    val metric: StatusMetric,
    val metricValue: Long,
)

/**
 * The [SoundStatus] for a finished [year], or null when the year is too
 * thin to characterise.
 *
 * A year with a handful of plays has no shape yet — under ten plays, or
 * fewer than five distinct songs, or no artist at all reads as "not enough
 * listening to name", and the page leaves the label out rather than pinning
 * one on noise.
 *
 * The tests run in priority order and the first match wins, most distinctive
 * first: devotion to one artist outranks everything, a small shelf on repeat
 * outranks breadth, and a year that matches nothing narrower is honestly an
 * all-rounder's.
 */
fun soundStatusFor(year: ReplaySummary): SoundStatusResult? {
    if (year.totalPlays < 10 || year.distinctSongs < 5 || year.artists.isEmpty()) return null
    val topArtistSharePct = year.artists.first().plays * 100 / year.totalPlays
    val avgPlaysPerSongX10 = year.totalPlays * 10 / year.distinctSongs
    val playsPerArtist =
        if (year.distinctArtists > 0) year.totalPlays / year.distinctArtists else 0
    // Genres are ranked by time, so the top genre's share is a share of
    // minutes; a year with no genre tags yet has no spread to measure, and
    // is treated as wholly one genre so it cannot pass as an explorer's.
    val topGenreSharePct = if (year.genres.isNotEmpty() && year.totalMs > 0) {
        year.genres.first().ms * 100 / year.totalMs
    } else {
        100
    }
    return when {
        topArtistSharePct >= 35 -> SoundStatusResult(
            SoundStatus.DEVOTED, StatusMetric.TOP_ARTIST_SHARE_PCT, topArtistSharePct.toLong(),
        )
        avgPlaysPerSongX10 >= 30 -> SoundStatusResult(
            SoundStatus.ON_REPEAT, StatusMetric.AVG_PLAYS_PER_SONG_X10,
            avgPlaysPerSongX10.toLong(),
        )
        year.distinctArtists >= 40 && topArtistSharePct <= 10 -> SoundStatusResult(
            SoundStatus.WANDERER, StatusMetric.DISTINCT_ARTISTS, year.distinctArtists.toLong(),
        )
        year.genres.size >= 6 && topGenreSharePct <= 35 -> SoundStatusResult(
            SoundStatus.EXPLORER, StatusMetric.DISTINCT_GENRES, year.genres.size.toLong(),
        )
        playsPerArtist >= 25 && year.distinctArtists <= 15 -> SoundStatusResult(
            SoundStatus.DEEP_DIVER, StatusMetric.PLAYS_PER_ARTIST, playsPerArtist.toLong(),
        )
        else -> SoundStatusResult(
            SoundStatus.ALL_ROUNDER, StatusMetric.TOTAL_PLAYS, year.totalPlays.toLong(),
        )
    }
}

// ── Listening place ─────────────────────────────────────────────────────────

/**
 * Where a year of listening sounds like it happened.
 *
 * Purely a flavour label for the Wrapped page — a place named after the
 * dominant genre, with the hour the listening peaks at as the fallback for
 * a year whose genres carry no place of their own.
 */
enum class WrappedPlace {
    GARAGE_STUDIO, ROOFTOP_PARTY, NEON_CORNER, WAREHOUSE_FLOOR, BASEMENT_CLUB,
    CONCERT_HALL, PORCH_FIELD, DINER_BOOTH, STORM_HIGHWAY, TRAIN_WINDOW,
    STREET_FESTIVAL, ARCADE, CHAPEL_DAWN, NIGHT_BUS, SUNRISE_KITCHEN,
    PARK_BENCH, BALCONY_STREET,
}

/**
 * The place for a set of ranked [genres], walked in ranked order.
 *
 * The first genre that matches any rule decides — the ranking is the
 * listener's own, so a year mostly given to one sound is placed by that
 * sound even if a later genre would have matched too. Within a genre the
 * rules run in the order written, narrowest first: the specific tags are
 * checked before the broad ones they contain, so a year of one particular
 * pop tradition is placed by that tradition and not by "pop" plain.
 *
 * When no genre matches, the peak hour places the year by when it was
 * listened to instead. Null only when there is nothing to go on at all.
 */
fun listeningPlaceFor(genres: List<RankedEntry>, peakHour: Int?): WrappedPlace? {
    for (genre in genres) {
        placeForGenre(genre.title.lowercase(Locale.ROOT))?.let { return it }
    }
    return when (peakHour) {
        null -> null
        in 22..23, in 0..4 -> WrappedPlace.NIGHT_BUS
        in 5..11 -> WrappedPlace.SUNRISE_KITCHEN
        in 12..17 -> WrappedPlace.PARK_BENCH
        in 18..21 -> WrappedPlace.BALCONY_STREET
        else -> null
    }
}

/** One genre title against the keyword rules, in the order they are checked. */
private fun placeForGenre(title: String): WrappedPlace? = when {
    "k-pop" in title || "kpop" in title || "j-pop" in title || "jpop" in title ->
        WrappedPlace.ARCADE
    "metal" in title -> WrappedPlace.STORM_HIGHWAY
    "hip-hop" in title || "hip hop" in title || "rap" in title -> WrappedPlace.NEON_CORNER
    "electronic" in title || "dance" in title || "edm" in title || "house" in title ||
        "techno" in title || "dubstep" in title -> WrappedPlace.WAREHOUSE_FLOOR
    "jazz" in title -> WrappedPlace.BASEMENT_CLUB
    "classical" in title || "opera" in title || "orchestral" in title ->
        WrappedPlace.CONCERT_HALL
    "lo-fi" in title || "lofi" in title || "chill" in title || "ambient" in title ->
        WrappedPlace.TRAIN_WINDOW
    "r&b" in title || "rnb" in title || "soul" in title || "funk" in title ->
        WrappedPlace.DINER_BOOTH
    "latin" in title || "reggaeton" in title || "salsa" in title ->
        WrappedPlace.STREET_FESTIVAL
    "gospel" in title || "worship" in title || "christian" in title ->
        WrappedPlace.CHAPEL_DAWN
    "folk" in title || "country" in title || "acoustic" in title -> WrappedPlace.PORCH_FIELD
    "rock" in title || "alternative" in title || "indie" in title || "punk" in title ->
        WrappedPlace.GARAGE_STUDIO
    "pop" in title -> WrappedPlace.ROOFTOP_PARTY
    else -> null
}

// ── Playlist ranking ────────────────────────────────────────────────────────

/**
 * One playlist's standing in a year: how much of it was actually played.
 *
 * [songsHeard] counts entries with at least one play against the playlist's
 * own [songCount], so the page can tell a playlist played end to end from
 * one with a single heavy track.
 */
data class PlaylistRank(
    val title: String,
    val plays: Int,
    val songsHeard: Int,
    val songCount: Int,
)

/**
 * Playlists ranked by the plays their songs collected, most first.
 *
 * [playlists] pairs each playlist's title with its songs' ids in order;
 * [playsByTrack] is the play count per id. A playlist whose songs were never
 * played is not ranked at all — a chart of zeroes helps nobody — and ties
 * break on the title, folded, so the order is stable and alphabetical where
 * the listening itself does not separate them.
 */
fun rankPlaylists(
    playlists: List<Pair<String, List<String>>>,
    playsByTrack: Map<String, Int>,
    limit: Int = 5,
): List<PlaylistRank> = playlists.mapNotNull { (title, ids) ->
    var plays = 0
    var heard = 0
    ids.forEach { id ->
        val count = playsByTrack[id] ?: 0
        plays += count
        if (count > 0) heard++
    }
    if (plays <= 0) null else PlaylistRank(title, plays, heard, ids.size)
}.sortedWith(
    compareByDescending<PlaylistRank> { it.plays }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
).take(limit)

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

// ── Year highlights and streaks ─────────────────────────────────────────────

/** The one-line version of a year, for lists that show several years at once. */
data class YearHighlight(
    val year: Int,
    val topArtist: String?,
    val topGenre: String?,
    val minutes: Long,
    val plays: Int,
)

/** The [YearHighlight] for [summary], or null when the year is empty. */
fun yearHighlightOf(year: Int, summary: ReplaySummary): YearHighlight? {
    if (summary.isEmpty) return null
    return YearHighlight(
        year = year,
        topArtist = summary.artists.firstOrNull()?.title,
        topGenre = summary.genres.firstOrNull()?.title,
        minutes = summary.minutes,
        plays = summary.totalPlays,
    )
}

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
