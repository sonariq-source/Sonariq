package com.music.sonariq.data.season

import com.music.sonariq.data.stats.ReplaySummary
import com.music.sonariq.data.stats.SoundStatusResult
import java.util.Base64

/**
 * A year of listening wrapped as a party code: the headline numbers of a
 * Wrapped, encoded into one copyable code that friends can import and stand
 * beside their own.
 *
 * ## Shared contract — read before touching the format
 *
 * This wire format is a SHARED CONTRACT with the Wrapped page on the
 * Sonariq website, which decodes the same codes in the browser. The field
 * order below and the version digit are fixed: any format change bumps the
 * version in BOTH codebases, or codes minted by one side stop reading on
 * the other.
 *
 * The shape follows the app's other shareable codes — a versioned prefix
 * over a base64url payload of length-prefixed fields, so titles and names
 * may contain any punctuation without spoofing the framing. Decoding is
 * strict: a truncated paste, a code from a different feature, a number that
 * does not parse or lands outside its sane range all read as "not a party
 * code", never as a half-imported summary.
 */
object WrappedParty {

    const val PREFIX = "SQW1."

    /** A party code pasted into a chat should stay pasteable: cap the code. */
    const val MAX_CODE_CHARS = 2_000

    /**
     * Text fields are clamped to this at encode time, so even a summary full
     * of long names stays far under [MAX_CODE_CHARS].
     */
    private const val MAX_TEXT_CHARS = 120

    /**
     * The headline numbers one Wrapped hands over, in wire order.
     *
     * [listeningAge] travels empty in version 1: the app records no release
     * years for the music it hears, so there is no honest figure to put in
     * it. The field exists so a later version can fill it without moving
     * every field after it.
     */
    data class Summary(
        val year: Int,
        val label: String,
        val minutes: Long,
        val plays: Int,
        val distinctArtists: Int,
        val topArtist: String,
        val topArtistPlays: Int,
        val topArtistSharePct: Int,
        val topSongTitle: String,
        val topSongArtist: String,
        val topGenre: String,
        val statusId: String,
        val statusMetric: String,
        val listeningAge: String,
    )

    /** Wrap [summary] as a party code. */
    fun encode(summary: Summary): String {
        val builder = StringBuilder()
        builder.append("1")
        builder.appendField(summary.year.toString())
        builder.appendField(summary.label.take(MAX_TEXT_CHARS))
        builder.appendField(summary.minutes.toString())
        builder.appendField(summary.plays.toString())
        builder.appendField(summary.distinctArtists.toString())
        builder.appendField(summary.topArtist.take(MAX_TEXT_CHARS))
        builder.appendField(summary.topArtistPlays.toString())
        builder.appendField(summary.topArtistSharePct.toString())
        builder.appendField(summary.topSongTitle.take(MAX_TEXT_CHARS))
        builder.appendField(summary.topSongArtist.take(MAX_TEXT_CHARS))
        builder.appendField(summary.topGenre.take(MAX_TEXT_CHARS))
        builder.appendField(summary.statusId.take(MAX_TEXT_CHARS))
        builder.appendField(summary.statusMetric.take(MAX_TEXT_CHARS))
        builder.appendField(summary.listeningAge.take(MAX_TEXT_CHARS))
        return PREFIX + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(builder.toString().toByteArray(Charsets.UTF_8))
    }

    /** Unwrap a code, or null when it is not an intact party code. */
    fun decode(code: String): Summary? {
        val trimmed = code.trim()
        if (trimmed.length > MAX_CODE_CHARS) return null
        if (!trimmed.startsWith(PREFIX)) return null
        val raw = runCatching {
            String(
                Base64.getUrlDecoder().decode(trimmed.removePrefix(PREFIX)),
                Charsets.UTF_8,
            )
        }.getOrNull() ?: return null
        return runCatching { parse(raw) }.getOrNull()
    }

    private fun parse(raw: String): Summary? {
        val reader = Reader(raw)
        if (reader.readVersion() != 1) return null
        val year = reader.readField()?.toIntOrNull() ?: return null
        val label = reader.readField() ?: return null
        val minutes = reader.readField()?.toLongOrNull() ?: return null
        val plays = reader.readField()?.toIntOrNull() ?: return null
        val distinctArtists = reader.readField()?.toIntOrNull() ?: return null
        val topArtist = reader.readField() ?: return null
        val topArtistPlays = reader.readField()?.toIntOrNull() ?: return null
        val topArtistSharePct = reader.readField()?.toIntOrNull() ?: return null
        val topSongTitle = reader.readField() ?: return null
        val topSongArtist = reader.readField() ?: return null
        val topGenre = reader.readField() ?: return null
        val statusId = reader.readField() ?: return null
        val statusMetric = reader.readField() ?: return null
        val listeningAge = reader.readField() ?: return null
        if (!reader.exhausted()) return null
        // The counts a real Wrapped can hold. A code claiming a year outside
        // the app's own era, a negative play count or a share past a hundred
        // percent is damaged or foreign, however well it parses.
        if (year !in 2000..2100) return null
        if (minutes < 0 || plays < 0 || distinctArtists < 0 || topArtistPlays < 0) return null
        if (topArtistSharePct !in 0..100) return null
        return Summary(
            year = year,
            label = label,
            minutes = minutes,
            plays = plays,
            distinctArtists = distinctArtists,
            topArtist = topArtist,
            topArtistPlays = topArtistPlays,
            topArtistSharePct = topArtistSharePct,
            topSongTitle = topSongTitle,
            topSongArtist = topSongArtist,
            topGenre = topGenre,
            statusId = statusId,
            statusMetric = statusMetric,
            listeningAge = listeningAge,
        )
    }

    /**
     * The party [Summary] for a finished [year], under the listener's chosen
     * [label].
     *
     * Everything is read off the summary as it stands: the top artist and
     * song are the ranked firsts, the share is the top artist's plays over
     * the year's. A year too thin for a [status] travels with an empty status
     * rather than one invented for the code. The year itself is read back
     * from the summary's label, which for a year period is the year spelt
     * out — a [ReplaySummary] carries no other statement of which year it
     * describes.
     */
    fun summaryOf(year: ReplaySummary, status: SoundStatusResult?, label: String): Summary {
        val topArtist = year.artists.firstOrNull()
        val topArtistPlays = topArtist?.plays ?: 0
        val topSong = year.songs.firstOrNull()?.song
        return Summary(
            year = year.label.toIntOrNull() ?: 0,
            label = label.trim(),
            minutes = year.minutes,
            plays = year.totalPlays,
            distinctArtists = year.distinctArtists,
            topArtist = topArtist?.title ?: "",
            topArtistPlays = topArtistPlays,
            topArtistSharePct = if (year.totalPlays > 0) {
                topArtistPlays * 100 / year.totalPlays
            } else {
                0
            },
            topSongTitle = topSong?.title ?: "",
            topSongArtist = topSong?.artist ?: "",
            topGenre = year.genres.firstOrNull()?.title ?: "",
            statusId = status?.status?.name ?: "",
            statusMetric = status?.metricValue?.toString() ?: "",
            listeningAge = "",
        )
    }

    private fun StringBuilder.appendField(value: String) {
        append(value.length).append(':').append(value)
    }

    /** A cursor over the payload; every read is bounds-checked, null on damage. */
    private class Reader(private val raw: String) {
        private var index = 0

        fun readVersion(): Int? {
            // The version is a single leading digit, written by encode
            // immediately before the first field's length prefix.
            if (index >= raw.length) return null
            val digit = raw[index]
            if (!digit.isDigit()) return null
            index += 1
            return digit.digitToInt()
        }

        fun readField(): String? {
            val colon = raw.indexOf(':', index)
            if (colon < 0) return null
            val length = raw.substring(index, colon).toIntOrNull() ?: return null
            val start = colon + 1
            val end = start + length
            if (length < 0 || end > raw.length) return null
            index = end
            return raw.substring(start, end)
        }

        fun exhausted(): Boolean = index == raw.length
    }
}

// ── Party winners ───────────────────────────────────────────────────────────

/** The five contests a party of imported summaries is judged on. */
enum class PartyCategory { MINUTES, PLAYS, ARTISTS, DEVOTION, TOP_ARTIST_PLAYS }

/**
 * One contest's outcome: who won it, by index into the compared list, and
 * the winning figure.
 */
data class PartyWin(val category: PartyCategory, val winnerIndex: Int, val value: Long)

/**
 * The winners across a party of imported [entries], one [PartyWin] per
 * category that has a winner.
 *
 * A party takes at least two: with nobody to stand beside, there is nothing
 * to win, and the result is empty. The scan keeps the strictly greatest, so
 * the earliest entry wins a tie — the first code imported holds its crown.
 * A category whose best figure is zero is omitted: nobody wins a contest
 * nobody entered.
 */
fun partyWinners(entries: List<WrappedParty.Summary>): List<PartyWin> {
    if (entries.size < 2) return emptyList()
    val contests: List<Pair<PartyCategory, (WrappedParty.Summary) -> Long>> = listOf(
        PartyCategory.MINUTES to { it.minutes },
        PartyCategory.PLAYS to { it.plays.toLong() },
        PartyCategory.ARTISTS to { it.distinctArtists.toLong() },
        PartyCategory.DEVOTION to { it.topArtistSharePct.toLong() },
        PartyCategory.TOP_ARTIST_PLAYS to { it.topArtistPlays.toLong() },
    )
    return contests.mapNotNull { (category, figure) ->
        var winnerIndex = -1
        var best = 0L
        entries.forEachIndexed { index, entry ->
            val value = figure(entry)
            if (value > best) {
                best = value
                winnerIndex = index
            }
        }
        if (winnerIndex < 0) null else PartyWin(category, winnerIndex, best)
    }
}
