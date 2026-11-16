package com.music.sonariq.data.season

import com.music.sonariq.data.model.Song
import com.music.sonariq.data.stats.ListeningStats
import com.music.sonariq.data.stats.TrackStats
import java.time.LocalDate

/**
 * The two seasonal playlists that are generated from the listener's own
 * history rather than fetched: the Cozy Winter Mix and December Throwbacks.
 *
 * They resolve through the same detail-page door as the smart playlists —
 * a `season:` browse id — but live here with the rest of the season, because
 * both only exist while the winter theme is in force. The selections
 * themselves are pure functions over [TrackStats], so a test can pin what
 * "cozy" and "throwback" mean without a device or a database; an empty
 * history yields an empty list, and the shelves and pages hide on empty
 * rather than inventing contents.
 */
object SeasonalPlaylists {

    const val COZY_ID = "season:cozy-winter"
    const val THROWBACKS_ID = "season:december-throwbacks"

    fun isSeasonal(browseId: String): Boolean = browseId == COZY_ID || browseId == THROWBACKS_ID

    suspend fun loadSongs(browseId: String, today: LocalDate = LocalDate.now()): List<Song> =
        when (browseId) {
            COZY_ID -> cozySelection(ListeningStats.allTracks(), today.dayOfYear)
                .map { it.toSong() }
            THROWBACKS_ID -> throwbackSelection(
                ListeningStats.tracksForMonth(WinterSeason.lastDecember(today)),
            ).map { it.toSong() }
            else -> emptyList()
        }

    /**
     * The cozy read of a listening history: tracks the listener reaches for
     * in the evening and after dark, weighted by how often they come back.
     *
     * The evening share comes from the recorded hour pattern (hours 17–23
     * and 0–4 count as the quiet hours); a track with no pattern yet scores
     * on a neutral share, so new favourites are not shut out, only unproven.
     * One-play tracks are left out — a mix is built from habits, not
     * accidents. The finished list is rotated by the day of the year, which
     * is what makes it a *daily* mix: same taste, a different doorway in,
     * changing with the calendar rather than with a shuffle nobody asked for.
     */
    fun cozySelection(
        tracks: List<TrackStats>,
        dayOfYear: Int,
        limit: Int = 30,
    ): List<TrackStats> {
        val scored = tracks
            .filter { it.plays >= 2 }
            .map { track -> track to cozyScore(track) }
            .sortedWith(
                compareByDescending<Pair<TrackStats, Double>> { it.second }
                    .thenByDescending { it.first.plays }
                    .thenBy { it.first.title.lowercase() },
            )
            .map { it.first }
        if (scored.size <= 1) return scored.take(limit)
        val rotation = dayOfYear % scored.size
        val rotated = scored.drop(rotation) + scored.take(rotation)
        return rotated.take(limit)
    }

    /** Evening-weighted pull of one track — see [cozySelection]. */
    fun cozyScore(track: TrackStats): Double {
        val pattern = track.hourPlays
        val total = pattern.sum()
        val eveningShare = if (total <= 0 || pattern.size != 24) {
            NEUTRAL_EVENING_SHARE
        } else {
            val evening = (17..23).sumOf { pattern[it] } + (0..4).sumOf { pattern[it] }
            evening.toDouble() / total.toDouble()
        }
        return track.plays * (0.45 + eveningShare)
    }

    /** Last December, most played first. Empty in, empty out. */
    fun throwbackSelection(tracks: List<TrackStats>, limit: Int = 30): List<TrackStats> =
        tracks
            .filter { it.plays > 0 }
            .sortedWith(
                compareByDescending<TrackStats> { it.plays }
                    .thenByDescending { it.ms }
                    .thenBy { it.title.lowercase() },
            )
            .take(limit)

    /** The evening share assumed for a track whose pattern is not recorded yet. */
    private const val NEUTRAL_EVENING_SHARE = 0.35
}
