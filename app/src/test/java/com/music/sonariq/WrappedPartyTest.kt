package com.music.sonariq

import com.music.sonariq.data.model.Song
import com.music.sonariq.data.season.PartyCategory
import com.music.sonariq.data.season.PlaylistGift
import com.music.sonariq.data.season.WrappedParty
import com.music.sonariq.data.season.partyWinners
import com.music.sonariq.data.stats.RankedEntry
import com.music.sonariq.data.stats.RankedSong
import com.music.sonariq.data.stats.ReplayPeriod
import com.music.sonariq.data.stats.ReplaySummary
import com.music.sonariq.data.stats.SoundStatus
import com.music.sonariq.data.stats.SoundStatusResult
import com.music.sonariq.data.stats.StatusMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * Party codes: the shared wire format, pinned by a conformance vector the
 * website's decoder must agree with byte for byte, and the strictness the
 * import box relies on — a damaged or foreign code reads as "not a party
 * code", never as a half-imported summary. Plus the party winners.
 */
class WrappedPartyTest {

    private val vectorSummary = WrappedParty.Summary(
        year = 2026,
        label = "Test Listener",
        minutes = 1234,
        plays = 567,
        distinctArtists = 42,
        topArtist = "The Testers",
        topArtistPlays = 100,
        topArtistSharePct = 18,
        topSongTitle = "Signal & Noise",
        topSongArtist = "The Testers",
        topGenre = "Rock",
        statusId = "WANDERER",
        statusMetric = "42",
        listeningAge = "",
    )

    private val vectorCode =
        "SQW1.MTQ6MjAyNjEzOlRlc3QgTGlzdGVuZXI0OjEyMzQzOjU2NzI6NDIxMTpUaGUgVGVzdGVyczM6" +
            "MTAwMjoxODE0OlNpZ25hbCAmIE5vaXNlMTE6VGhlIFRlc3RlcnM0OlJvY2s4OldBTkRFUkVSMjo0MjA6"

    @Test
    fun `the conformance vector encodes exactly`() {
        assertEquals(vectorCode, WrappedParty.encode(vectorSummary))
    }

    @Test
    fun `the conformance vector decodes back`() {
        assertEquals(vectorSummary, WrappedParty.decode(vectorCode))
    }

    @Test
    fun `a round trip carries empty optional fields`() {
        val bare = WrappedParty.Summary(
            year = 2025, label = "", minutes = 0, plays = 0, distinctArtists = 0,
            topArtist = "", topArtistPlays = 0, topArtistSharePct = 0,
            topSongTitle = "", topSongArtist = "", topGenre = "",
            statusId = "", statusMetric = "", listeningAge = "",
        )
        assertEquals(bare, WrappedParty.decode(WrappedParty.encode(bare)))
    }

    /** A code built by hand, so damaged payloads can be stated exactly. */
    private fun codeOf(fields: List<String>): String {
        val payload = buildString {
            append("1")
            fields.forEach { append(it.length).append(':').append(it) }
        }
        return WrappedParty.PREFIX + Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payload.toByteArray(Charsets.UTF_8))
    }

    private fun fieldsOf(summary: WrappedParty.Summary): List<String> = listOf(
        summary.year.toString(), summary.label, summary.minutes.toString(),
        summary.plays.toString(), summary.distinctArtists.toString(), summary.topArtist,
        summary.topArtistPlays.toString(), summary.topArtistSharePct.toString(),
        summary.topSongTitle, summary.topSongArtist, summary.topGenre,
        summary.statusId, summary.statusMetric, summary.listeningAge,
    )

    @Test
    fun `damaged codes read as not a party code`() {
        // A foreign prefix.
        assertNull(WrappedParty.decode("SQX1." + vectorCode.removePrefix(WrappedParty.PREFIX)))
        // A truncated paste.
        assertNull(WrappedParty.decode(vectorCode.dropLast(10)))
        // Not a code at all.
        assertNull(WrappedParty.decode("hello"))
        assertNull(WrappedParty.decode(""))
    }

    @Test
    fun `a gift code is not a party code`() {
        val gift = PlaylistGift.encode(
            "Road Trip", "For the drive",
            listOf(Song(videoId = "a1", title = "Song", artist = "Artist", thumbnailUrl = null)),
        )
        assertTrue(gift.startsWith(PlaylistGift.PREFIX))
        assertNull(WrappedParty.decode(gift))
    }

    @Test
    fun `implausible numbers are rejected`() {
        val fields = fieldsOf(vectorSummary).toMutableList()
        fields[3] = "many"
        assertNull(WrappedParty.decode(codeOf(fields)))
        fields[3] = "567"
        fields[7] = "101"
        assertNull(WrappedParty.decode(codeOf(fields)))
        fields[7] = "18"
        fields[0] = "1999"
        assertNull(WrappedParty.decode(codeOf(fields)))
    }

    @Test
    fun `trailing garbage after the last field is rejected`() {
        assertNull(WrappedParty.decode(codeOf(fieldsOf(vectorSummary) + "extra")))
    }

    // ── summaryOf ───────────────────────────────────────────────────────────

    @Test
    fun `summaryOf reads the headline figures off a year`() {
        val topArtist = RankedEntry("The Testers", null, null, null, 5_400_000L, 100)
        val year = ReplaySummary(
            period = ReplayPeriod.THIS_YEAR,
            label = "2026",
            totalMs = 74_040_000L,
            totalPlays = 567,
            songs = listOf(
                RankedSong(
                    Song(
                        videoId = "s1", title = "Signal & Noise",
                        artist = "The Testers", thumbnailUrl = null,
                    ),
                    600_000L, 40,
                ),
            ),
            artists = listOf(topArtist),
            albums = emptyList(),
            genres = listOf(RankedEntry("Rock", null, null, null, 9_000_000L, 200)),
            hourOfDay = List(24) { 0L },
            busiestDay = null,
            busiestDayMs = 0L,
            distinctSongs = 300,
            distinctArtists = 42,
            distinctAlbums = 12,
            since = "2026-01",
        )
        val status = SoundStatusResult(SoundStatus.WANDERER, StatusMetric.DISTINCT_ARTISTS, 42)
        val summary = WrappedParty.summaryOf(year, status, "  Test Listener  ")
        assertEquals(2026, summary.year)
        assertEquals("Test Listener", summary.label)
        assertEquals(1234L, summary.minutes)
        assertEquals(567, summary.plays)
        assertEquals(42, summary.distinctArtists)
        assertEquals("The Testers", summary.topArtist)
        assertEquals(100, summary.topArtistPlays)
        assertEquals(17, summary.topArtistSharePct)
        assertEquals("Signal & Noise", summary.topSongTitle)
        assertEquals("The Testers", summary.topSongArtist)
        assertEquals("Rock", summary.topGenre)
        assertEquals("WANDERER", summary.statusId)
        assertEquals("42", summary.statusMetric)
        assertEquals("", summary.listeningAge)
    }

    // ── partyWinners ────────────────────────────────────────────────────────

    private fun partySummary(
        minutes: Long = 0, plays: Int = 0, distinctArtists: Int = 0,
        topArtistPlays: Int = 0, topArtistSharePct: Int = 0,
    ) = WrappedParty.Summary(
        year = 2026, label = "Listener", minutes = minutes, plays = plays,
        distinctArtists = distinctArtists, topArtist = "The Testers",
        topArtistPlays = topArtistPlays, topArtistSharePct = topArtistSharePct,
        topSongTitle = "Song", topSongArtist = "The Testers", topGenre = "Rock",
        statusId = "", statusMetric = "", listeningAge = "",
    )

    @Test
    fun `each category crowns its own winner`() {
        val entries = listOf(
            partySummary(minutes = 500, plays = 900, distinctArtists = 10, topArtistPlays = 50, topArtistSharePct = 5),
            partySummary(minutes = 900, plays = 100, distinctArtists = 60, topArtistPlays = 20, topArtistSharePct = 20),
            partySummary(minutes = 100, plays = 300, distinctArtists = 30, topArtistPlays = 200, topArtistSharePct = 66),
        )
        val wins = partyWinners(entries).associateBy { it.category }
        assertEquals(5, wins.size)
        assertEquals(1, wins[PartyCategory.MINUTES]?.winnerIndex)
        assertEquals(900L, wins[PartyCategory.MINUTES]?.value)
        assertEquals(0, wins[PartyCategory.PLAYS]?.winnerIndex)
        assertEquals(900L, wins[PartyCategory.PLAYS]?.value)
        assertEquals(1, wins[PartyCategory.ARTISTS]?.winnerIndex)
        assertEquals(60L, wins[PartyCategory.ARTISTS]?.value)
        assertEquals(2, wins[PartyCategory.DEVOTION]?.winnerIndex)
        assertEquals(66L, wins[PartyCategory.DEVOTION]?.value)
        assertEquals(2, wins[PartyCategory.TOP_ARTIST_PLAYS]?.winnerIndex)
        assertEquals(200L, wins[PartyCategory.TOP_ARTIST_PLAYS]?.value)
    }

    @Test
    fun `a tie keeps the earliest entry`() {
        val entries = listOf(
            partySummary(minutes = 700, plays = 10),
            partySummary(minutes = 700, plays = 20),
        )
        val minutes = partyWinners(entries).first { it.category == PartyCategory.MINUTES }
        assertEquals(0, minutes.winnerIndex)
        assertEquals(700L, minutes.value)
    }

    @Test
    fun `a party of one has no winners`() {
        assertTrue(partyWinners(listOf(partySummary(minutes = 700))).isEmpty())
        assertTrue(partyWinners(emptyList()).isEmpty())
    }

    @Test
    fun `a category nobody entered is omitted`() {
        // Devotion is zero for both, so no DEVOTION win is reported.
        val entries = listOf(
            partySummary(minutes = 700, plays = 10, topArtistSharePct = 0),
            partySummary(minutes = 100, plays = 20, topArtistSharePct = 0),
        )
        val categories = partyWinners(entries).map { it.category }
        assertTrue(PartyCategory.DEVOTION !in categories)
        assertTrue(PartyCategory.MINUTES in categories)
    }
}
