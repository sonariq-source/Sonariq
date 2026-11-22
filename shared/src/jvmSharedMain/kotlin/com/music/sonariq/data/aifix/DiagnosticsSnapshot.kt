package com.music.sonariq.data.aifix

import kotlin.math.roundToLong

/**
 * Everything the fixer is allowed to know about the app's current state,
 * gathered by the app from its own stores and handed over as plain
 * values.
 *
 * The snapshot is deliberately facts, not handles: counts, states, and
 * names — never file paths, never tokens, never the contents of the
 * user's library beyond the one track playing now. It is the whole of
 * what leaves the device when the user asks the AI service for a
 * diagnosis, so what is not in here cannot leak through the fixer.
 */
data class DiagnosticsInput(
    /** The app's version name, as the user would read it in Settings. */
    val appVersion: String,
    /** The device model, as the system reports it. */
    val deviceModel: String,
    /** The platform version, as the system reports it. */
    val androidVersion: String,
    /** How many crashes the app's own recorder has on file. */
    val crashCount: Int,
    /** A one-line summary of the most recent crash, or null when there is none. */
    val latestCrashHeadline: String?,
    /** Downloads waiting to start. */
    val downloadsQueued: Int,
    /** Downloads in flight right now. */
    val downloadsRunning: Int,
    /** Downloads that ended in failure. */
    val downloadsFailed: Int,
    /** Downloads finished and on disk. */
    val downloadsComplete: Int,
    /** Names of downloads that look stuck, worst first; empty when none do. */
    val stuckDownloadNames: List<String>,
    /** Tracks in the library. */
    val libraryTrackCount: Int,
    /** Albums in the library. */
    val libraryAlbumCount: Int,
    /** The playing track's id, or null when nothing is playing. */
    val currentTrackId: String?,
    /** The playing track's title, or null when nothing is playing. */
    val currentTrackTitle: String?,
    /** The playing track's artist, or null when nothing is playing. */
    val currentTrackArtist: String?,
    /**
     * Where the playing track's lyrics stand, in the app's own words —
     * for example that synced lyrics are shown, that only unsynced text
     * was found, or that no provider had any.
     */
    val currentLyricsState: String,
    /** The player's state, in the app's own words (playing, paused, stopped, error). */
    val playerState: String,
    /** Free space on the app's storage volume, in bytes. */
    val freeStorageBytes: Long,
    /** Total space on the app's storage volume, in bytes. */
    val totalStorageBytes: Long,
)

/**
 * Renders a [DiagnosticsInput] as the compact text block the fixer
 * prompt embeds: one fact per line, plainly labelled, in a stable order.
 *
 * Compact and factual on purpose — this text is read by a model asked
 * to reason over it, and by nothing else. Storage is rendered in human
 * units because "812 MB free" is a fact a diagnosis can use and a raw
 * byte count is not. Absent values render as explicit "none"/"unknown"
 * wording rather than being omitted: a missing line could mean either
 * "nothing" or "not measured", and a diagnosis built on the wrong one
 * wastes the user's time. Rendering never throws, whatever the input
 * holds — a diagnostics builder that crashes would be a poor joke.
 */
object DiagnosticsSnapshot {

    fun render(input: DiagnosticsInput): String {
        val lines = ArrayList<String>()
        lines += "App version: ${input.appVersion}"
        lines += "Device: ${input.deviceModel}"
        lines += "System version: ${input.androidVersion}"
        lines += "Crashes recorded: ${input.crashCount}"
        lines += "Latest crash: ${input.latestCrashHeadline?.takeIf { it.isNotBlank() } ?: "none"}"
        lines += "Downloads: ${input.downloadsQueued} queued, ${input.downloadsRunning} running, " +
            "${input.downloadsFailed} failed, ${input.downloadsComplete} complete"
        lines += if (input.stuckDownloadNames.isEmpty()) {
            "Stuck downloads: none"
        } else {
            "Stuck downloads: ${input.stuckDownloadNames.joinToString(", ")}"
        }
        lines += "Library: ${input.libraryTrackCount} tracks, ${input.libraryAlbumCount} albums"
        lines += if (input.currentTrackId == null) {
            "Now playing: none"
        } else {
            val title = input.currentTrackTitle?.takeIf { it.isNotBlank() } ?: "unknown title"
            val artist = input.currentTrackArtist?.takeIf { it.isNotBlank() } ?: "unknown artist"
            "Now playing: \"$title\" by $artist (track id: ${input.currentTrackId})"
        }
        lines += "Lyrics state: ${input.currentLyricsState}"
        lines += "Player state: ${input.playerState}"
        lines += "Storage: ${formatBytes(input.freeStorageBytes)} free of " +
            "${formatBytes(input.totalStorageBytes)} total"
        return lines.joinToString("\n")
    }

    /**
     * A byte count in the largest unit that keeps it readable: whole
     * bytes under a kilobyte, one decimal place above that. Negative
     * counts (a volume that misreports) render as zero rather than as
     * nonsense.
     */
    internal fun formatBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0L)
        return when {
            value < 1_024L -> "$value B"
            value < 1_024L * 1_024L -> "${oneDecimal(value / 1_024.0)} KB"
            value < 1_024L * 1_024L * 1_024L -> "${oneDecimal(value / (1_024.0 * 1_024))} MB"
            else -> "${oneDecimal(value / (1_024.0 * 1_024 * 1_024))} GB"
        }
    }

    /** One decimal place, with a trailing ".0" dropped for whole values. */
    private fun oneDecimal(value: Double): String {
        val rounded = (value * 10).roundToLong() / 10.0
        return if (rounded == rounded.toLong().toDouble()) {
            rounded.toLong().toString()
        } else {
            rounded.toString()
        }
    }
}
