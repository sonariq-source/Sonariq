package com.music.sonariq.data.aifix

import android.content.Context
import android.os.Build
import com.music.sonariq.BuildConfig
import com.music.sonariq.data.CrashRecorder
import com.music.sonariq.data.LocalMediaRepository
import com.music.sonariq.data.admin.AdminStats
import com.music.sonariq.data.lyrics.LyricsRepository
import com.music.sonariq.data.lyrics.LyricTiming
import com.music.sonariq.download.DownloadState
import com.music.sonariq.download.Downloads
import com.music.sonariq.widget.MediaWidgetSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A byte count in human units, for the fixer screen's status card. */
internal fun formatBytesForDisplay(bytes: Long): String {
    val value = bytes.coerceAtLeast(0L)
    return when {
        value < 1_024L -> "$value B"
        value < 1_024L * 1_024L -> "${value / 1_024} KB"
        value < 1_024L * 1_024L * 1_024L -> "${value / (1_024 * 1_024)} MB"
        else -> "${value / (1_024 * 1_024 * 1_024)} GB"
    }
}

/**
 * Builds a real [DiagnosticsInput] from the app's live state, for the AI
 * fixer screen and the prompt it sends.
 *
 * Every value comes from a store the app already keeps: the crash
 * recorder's files, the download manager's flows, a fresh local-media
 * scan, the playback snapshot the service publishes for the widgets,
 * and the lyrics disk cache read through the repository itself. Where a
 * fact cannot be known it is reported as unknown rather than guessed —
 * the snapshot renderer downstream turns absent values into explicit
 * "none"/"unknown" wording.
 */
object AiFixDiagnostics {

    suspend fun gather(context: Context): DiagnosticsInput {
        val appContext = context.applicationContext

        val crashDir = File(appContext.filesDir, "crashlog")
        val crashFiles = withContext(Dispatchers.IO) {
            crashDir.listFiles { f -> f.name.endsWith(".log") }.orEmpty()
        }
        val latestCrash = runCatching { CrashRecorder.latest(appContext) }.getOrNull()
        val latestHeadline = latestCrash?.let { entry ->
            val firstTrace = entry.traceLines.firstOrNull { it.isNotBlank() }
                ?.trim()?.take(120)
            listOfNotNull(entry.exceptionType.substringAfterLast('.'), firstTrace)
                .joinToString(": ")
                .takeIf { it.isNotBlank() }
        }

        val active = Downloads.active.value
        val queued = active.values.count { it is DownloadState.Queued }
        val running = active.values.count { it is DownloadState.Running }
        val failedIds = active.filterValues { it is DownloadState.Failed }.keys
        val stuckNames = failedIds.map { id ->
            // Failed entries are not in saved metadata (they never
            // finished), so the honest name available is the id itself
            // unless a collection or metadata record knows it.
            id
        }
        val complete = Downloads.saved.value.size

        val localSongs = runCatching { LocalMediaRepository.getLocalMusic(appContext) }
            .getOrDefault(emptyList())
        val albumCount = localSongs.mapNotNull { it.albumName?.takeIf { name -> name.isNotBlank() } }
            .distinct().size

        val snapshot = MediaWidgetSnapshot.load(appContext)
        val currentId = snapshot.mediaId?.takeIf { snapshot.hasTrack }
        val lyricsState = if (currentId == null) {
            "unknown (nothing is playing)"
        } else {
            lyricsStateFor(appContext, currentId, snapshot.title, snapshot.artist)
        }
        val playerState = when {
            currentId == null -> "idle (nothing playing)"
            snapshot.isPlaying -> "playing"
            else -> "paused"
        }

        val storage = AdminStats.deviceStorage(appContext)

        return DiagnosticsInput(
            appVersion = BuildConfig.VERSION_NAME,
            deviceModel = Build.MODEL ?: "unknown",
            androidVersion = Build.VERSION.RELEASE ?: "unknown",
            crashCount = crashFiles.size,
            latestCrashHeadline = latestHeadline,
            downloadsQueued = queued,
            downloadsRunning = running,
            downloadsFailed = failedIds.size,
            downloadsComplete = complete,
            stuckDownloadNames = stuckNames,
            libraryTrackCount = localSongs.size,
            libraryAlbumCount = albumCount,
            currentTrackId = currentId,
            currentTrackTitle = snapshot.title.takeIf { currentId != null && it.isNotBlank() },
            currentTrackArtist = snapshot.artist.takeIf { currentId != null && it.isNotBlank() },
            currentLyricsState = lyricsState,
            playerState = playerState,
            freeStorageBytes = storage.freeBytes,
            totalStorageBytes = storage.totalBytes,
        )
    }

    /**
     * What the app honestly knows about one track's lyrics: the cached
     * entry read through the repository (which already refuses
     * placeholder-only and wrong-identity entries), a remembered miss,
     * or unknown when neither exists.
     */
    suspend fun lyricsStateFor(
        context: Context,
        videoId: String,
        title: String?,
        artist: String?,
    ): String {
        val cached = runCatching {
            LyricsRepository.readCache(
                videoId,
                null,
                expectedTitle = title?.takeIf { it.isNotBlank() },
                expectedArtist = artist?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()
        if (cached != null) {
            return when (cached.timing) {
                LyricTiming.WORD_SYNCED -> "word-synced lyrics are cached for this track"
                LyricTiming.WORD_SYNCED_AI_MEASURED ->
                    "word-synced lyrics measured from the track's audio are cached"
                LyricTiming.WORD_SYNCED_AI_TRANSCRIBED ->
                    "lyrics transcribed from the track's audio are cached"
                LyricTiming.WORD_SYNCED_ESTIMATED, LyricTiming.LINE_SYNCED ->
                    "line-synced lyrics only are cached for this track"
                LyricTiming.PLAIN -> "unsynced lyrics text only is cached for this track"
            }
        }
        val knownMiss = runCatching { LyricsRepository.isKnownMiss(videoId) }.getOrDefault(false)
        return if (knownMiss) {
            "no lyrics were found for this track on the last lookup"
        } else {
            "unknown (no cached lyrics entry for this track)"
        }
    }
}
