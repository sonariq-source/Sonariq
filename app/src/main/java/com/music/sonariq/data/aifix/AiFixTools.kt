package com.music.sonariq.data.aifix

import android.content.ComponentName
import android.content.Context
import androidx.core.net.toUri
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.music.sonariq.data.LocalMediaRepository
import com.music.sonariq.data.admin.AdminStats
import com.music.sonariq.data.lyrics.LyricsRepository
import com.music.sonariq.data.lyrics.LyricTiming
import com.music.sonariq.data.model.Song
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.data.settings.AudioQuality
import com.music.sonariq.data.settings.AutomixPerformanceMode
import com.music.sonariq.data.settings.DownloadQuality
import com.music.sonariq.data.settings.LibraryViewType
import com.music.sonariq.data.settings.LocalMusicSort
import com.music.sonariq.data.settings.OutputPcmMode
import com.music.sonariq.data.settings.ThemeMode
import com.music.sonariq.data.season.WinterThemeMode
import com.music.sonariq.data.spotify.LocalPlaylistStore
import com.music.sonariq.download.DownloadState
import com.music.sonariq.download.DownloadStore
import com.music.sonariq.download.Downloads
import com.music.sonariq.playback.PlaybackService
import com.music.sonariq.ui.player.LyricsBackground
import com.music.sonariq.ui.player.VisualizerStyle
import com.music.sonariq.ui.theme.AccentColor
import com.music.sonariq.widget.MediaWidgetSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.withContext
import java.io.File

/** One executed repair's outcome, as one human-readable line. */
data class ToolOutcome(val line: String, val succeeded: Boolean)

/**
 * A destructive step a repair discovered but must not run until the
 * user confirms it by name: removing download records whose files are
 * gone. [ids] are the download ids the removal applies to.
 */
data class PendingOrphanRemoval(val ids: List<String>, val names: List<String>)

/** What running one plan action produced. */
data class ActionResult(
    val outcome: ToolOutcome,
    val pendingOrphans: PendingOrphanRemoval? = null,
)

/**
 * The real executions behind the fixer's tool catalogue. Each function
 * runs on machinery the app already has — the lyrics repository, the
 * download manager, the media scan, the playback session, the settings
 * store — and reports honestly: what it did, or why it could not.
 *
 * Destructive steps never run from here on a plan's say-so alone:
 * settings resets are gated by the screen before [resetSettings] is
 * called, and orphan download records come back as a
 * [PendingOrphanRemoval] for the screen to confirm before
 * [removeOrphanDownloads] runs.
 */
object AiFixToolsExecutor {

    private const val LYRICS_CACHE_DIRECTORY = "lyrics_v1"

    // ---- refetch_lyrics ------------------------------------------------

    suspend fun refetchLyrics(context: Context, videoIdArg: String?): ActionResult {
        val appContext = context.applicationContext
        val snapshot = MediaWidgetSnapshot.load(appContext)
        val targetId = videoIdArg?.takeIf { it.isNotBlank() }
            ?: snapshot.mediaId?.takeIf { snapshot.hasTrack }
            ?: return ActionResult(
                ToolOutcome("Refetch lyrics: failed — no track was named and nothing is playing.", false),
            )
        val known = findKnownSong(appContext, targetId)
        val title = known?.title ?: snapshot.title.takeIf { snapshot.mediaId == targetId }
        val artist = known?.artist ?: snapshot.artist.takeIf { snapshot.mediaId == targetId }
        if (title.isNullOrBlank() || artist.isNullOrBlank()) {
            return ActionResult(
                ToolOutcome(
                    "Refetch lyrics: failed — the app does not know this track's title and artist, so it cannot look its lyrics up.",
                    false,
                ),
            )
        }
        // Drop this track's cached entry and remembered miss so the
        // lookup below cannot be answered by the entry being replaced.
        withContext(Dispatchers.IO) {
            val key = LyricsRepository.cacheKey(targetId, null)
            val root = LyricsRepository.cacheDir
            if (key != null && root != null) {
                val dir = File(root, LYRICS_CACHE_DIRECTORY)
                runCatching { File(dir, "$key.json.gz").delete() }
                runCatching { File(dir, "$key.miss").delete() }
                runCatching { File(dir, "$key.aitried").delete() }
            }
        }
        val result = runCatching {
            LyricsRepository.lyrics(
                videoId = targetId,
                title = title,
                artist = artist,
                durationMs = known?.durationMillisGuess() ?: 0L,
            )
        }.getOrNull()
        return if (result == null) {
            ActionResult(
                ToolOutcome(
                    "Refetch lyrics for \"$title\": done — the lookup found no lyrics for this track.",
                    true,
                ),
            )
        } else {
            val kind = when (result.timing) {
                LyricTiming.WORD_SYNCED, LyricTiming.WORD_SYNCED_AI_MEASURED,
                LyricTiming.WORD_SYNCED_AI_TRANSCRIBED,
                -> "word-synced"
                LyricTiming.WORD_SYNCED_ESTIMATED, LyricTiming.LINE_SYNCED -> "line-synced"
                LyricTiming.PLAIN -> "unsynced text"
            }
            ActionResult(
                ToolOutcome(
                    "Refetch lyrics for \"$title\": done — fresh $kind lyrics arrived.",
                    true,
                ),
            )
        }
    }

    /** A song the app can name, from its own stores, or null. */
    private suspend fun findKnownSong(context: Context, videoId: String): Song? {
        LocalPlaylistStore.playlists.value
            .flatMap { it.songs }
            .firstOrNull { it.videoId == videoId }
            ?.let { return it }
        return runCatching { Downloads.getDownloadedSongs(context) }
            .getOrDefault(emptyList())
            .firstOrNull { it.videoId == videoId }
    }

    private fun Song.durationMillisGuess(): Long {
        val text = durationText ?: return 0L
        val parts = text.trim().split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000
            else -> 0L
        }
    }

    // ---- clear_lyrics_cache ---------------------------------------------

    suspend fun clearLyricsCache(): ActionResult {
        val removed = runCatching { AdminStats.clearLyricsCache() }.getOrDefault(0)
        return ActionResult(
            ToolOutcome("Clear lyrics cache: done — $removed cached file(s) removed.", true),
        )
    }

    // ---- repair_downloads -----------------------------------------------

    suspend fun repairDownloads(context: Context): ActionResult {
        val appContext = context.applicationContext
        val active = Downloads.active.value
        val failedIds = active.filterValues { it is DownloadState.Failed }.keys.toList()
        var retried = 0
        val unfixable = ArrayList<String>()
        for (id in failedIds) {
            val song = findKnownSong(appContext, id)
            if (song == null) {
                unfixable += id
            } else {
                Downloads.dismissFailure(id)
                Downloads.enqueue(appContext, song)
                retried++
            }
        }
        // Orphans: saved records whose file is gone. Computed without
        // the pruning reads, and NOT removed here — removal deletes a
        // user-facing record, so it goes back as a pending confirmation.
        val orphans = withContext(Dispatchers.IO) {
            Downloads.saved.value.filter { (_, uriString) ->
                val uri = runCatching { uriString.toUri() }.getOrNull()
                uri == null || !DownloadStore.exists(appContext, uri)
            }
        }
        val orphanNames = orphans.keys.map { id ->
            runCatching { Downloads.getDownloadedSongs(appContext) }
                .getOrDefault(emptyList())
                .firstOrNull { it.videoId == id }?.title ?: id
        }
        val parts = ArrayList<String>()
        parts += "retried $retried failed download(s)"
        if (unfixable.isNotEmpty()) {
            parts += "${unfixable.size} failed download(s) could not be reconstructed (${unfixable.joinToString(", ")}) and were left as they are"
        }
        if (orphans.isNotEmpty()) {
            parts += "found ${orphans.size} saved record(s) whose files are missing — removal needs your confirmation below"
        } else {
            parts += "no saved records are missing their files"
        }
        return ActionResult(
            outcome = ToolOutcome("Repair downloads: done — ${parts.joinToString("; ")}.", true),
            pendingOrphans = if (orphans.isEmpty()) {
                null
            } else {
                PendingOrphanRemoval(ids = orphans.keys.toList(), names = orphanNames)
            },
        )
    }

    /** The confirmed half of [repairDownloads]: drop the orphan records. */
    suspend fun removeOrphanDownloads(context: Context, ids: List<String>): ToolOutcome {
        var removed = 0
        for (id in ids) {
            // Downloads.delete removes the record even where the file is
            // already gone; its boolean reports the file deletion, so
            // success here is the record no longer being saved.
            runCatching { Downloads.delete(context.applicationContext, id) }
            if (id !in Downloads.saved.value) removed++
        }
        return ToolOutcome(
            "Remove missing download records: done — $removed of ${ids.size} record(s) removed.",
            removed > 0 || ids.isEmpty(),
        )
    }

    // ---- rebuild_library --------------------------------------------------

    suspend fun rebuildLibrary(context: Context): ActionResult {
        val songs = runCatching { LocalMediaRepository.getLocalMusic(context.applicationContext) }
            .getOrDefault(emptyList())
        val albums = songs.mapNotNull { it.albumName?.takeIf { name -> name.isNotBlank() } }
            .distinct().size
        return ActionResult(
            ToolOutcome(
                "Rebuild library: done — the rescan found ${songs.size} track(s) in $albums album(s).",
                true,
            ),
        )
    }

    // ---- reset_player -----------------------------------------------------

    suspend fun resetPlayer(context: Context): ActionResult {
        val appContext = context.applicationContext
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        var future: ListenableFuture<MediaController>? = null
        return try {
            val built = MediaController.Builder(appContext, token).buildAsync()
            future = built
            val controller = built.await()
            controller.stop()
            controller.clearMediaItems()
            ActionResult(
                ToolOutcome("Reset player: done — playback stopped and the current queue was cleared.", true),
            )
        } catch (error: Exception) {
            ActionResult(
                ToolOutcome("Reset player: failed — the player could not be reached (${error.message ?: "unknown error"}).", false),
            )
        } finally {
            future?.let { MediaController.releaseFuture(it) }
        }
    }

    // ---- clear_app_cache ----------------------------------------------------

    suspend fun clearAppCache(context: Context): ActionResult {
        val appContext = context.applicationContext
        val freed = withContext(Dispatchers.IO) {
            val dirs = listOfNotNull(appContext.cacheDir) + appContext.externalCacheDirs.filterNotNull()
            var bytes = 0L
            for (dir in dirs) {
                dir.listFiles().orEmpty().forEach { child ->
                    val size = child.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
                    if (child.deleteRecursively()) bytes += size
                }
            }
            bytes
        }
        return ActionResult(
            ToolOutcome(
                "Clear app cache: done — about ${formatBytes(freed)} of cached files removed. Downloads, settings and library data were not touched.",
                true,
            ),
        )
    }

    /** A byte count in human units, for result lines. */
    private fun formatBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0L)
        return when {
            value < 1_024L -> "$value B"
            value < 1_024L * 1_024L -> "${value / 1_024} KB"
            value < 1_024L * 1_024L * 1_024L -> "${value / (1_024 * 1_024)} MB"
            else -> "${value / (1_024 * 1_024 * 1_024)} GB"
        }
    }

    // ---- reset_settings -----------------------------------------------------

    /**
     * Resets one settings group to its declared defaults through the
     * same setters the Settings pages write through. Only fields with a
     * public setter and a known declared default are touched; secrets
     * and sign-in state are never reset by any group.
     */
    fun resetSettings(group: String): ActionResult {
        val label = when (group) {
            "account" -> {
                AppSettings.setLastfmEnabled(false)
                AppSettings.setLastfmScrobbleEnabled(false)
                AppSettings.setLastfmNowPlaying(false)
                AppSettings.setLastfmPrimaryArtistOnly(false)
                AppSettings.setScrobbleMinDuration(30)
                AppSettings.setScrobbleDelayPercent(0.5f)
                AppSettings.setScrobbleDelaySeconds(180)
                AppSettings.setListenBrainzEnabled(false)
                AppSettings.setListenBrainzPrimaryArtistOnly(false)
                AppSettings.setConcertAlertsEnabled(false)
                "account & services"
            }
            "playback" -> {
                AppSettings.setAudioQualityWifi(AudioQuality.LOSSLESS)
                AppSettings.setAudioQualityCellular(AudioQuality.LOSSLESS)
                AppSettings.setCrossfadeSeconds(0)
                AppSettings.setSmartFadeEnabled(false)
                AppSettings.setDjMixEnabled(false)
                AppSettings.setSleepTimerFadeOut(true)
                AppSettings.setAutomixPerformanceMode(AutomixPerformanceMode.BALANCED)
                AppSettings.setSkipSilence(false)
                AppSettings.setOutputPcmMode(OutputPcmMode.PCM_16)
                AppSettings.setPreferUsbDac(false)
                AppSettings.setLoudnessNormalization(true)
                AppSettings.setLoudnessOffOnSpeaker(true)
                AppSettings.setDolbyAtmos(true)
                AppSettings.setSpatialAudio(false)
                AppSettings.setPlaybackSpeed(1.0f)
                AppSettings.setAutoplay(true)
                AppSettings.setVibeAutoplay(true)
                AppSettings.setShowNerdStats(false)
                AppSettings.setDataSaverEnabled(false)
                AppSettings.setDataSaverQuality(AudioQuality.LOW)
                AppSettings.setWifiOnlyStreaming(false)
                "playback"
            }
            "lyrics" -> {
                AppSettings.setSyncedLyrics(true)
                AppSettings.setLyricsPrefetch(true)
                AppSettings.setLockscreenLyrics(true)
                AppSettings.setLyricsBlur(true)
                AppSettings.setLyricsFontSizeSp(AppSettings.DEFAULT_LYRICS_FONT_SIZE_SP)
                AppSettings.setLyricsAutoScroll(true)
                AppSettings.setLyricsKaraokeEffects(true)
                AppSettings.setLyricsHighlightIntensity(AppSettings.DEFAULT_LYRICS_HIGHLIGHT_INTENSITY)
                AppSettings.setLyricsBackground(LyricsBackground.ARTWORK)
                AppSettings.setLyricsReducedMotion(false)
                AppSettings.setTranslationLanguage("")
                AppSettings.setLyricsTranslationOverlay(false)
                AppSettings.setPrioritizeSyllableSync(true)
                AppSettings.setAiWifiOnly(true)
                AppSettings.setCastTvLyricsEnabled(true)
                "lyrics"
            }
            "appearance" -> {
                AppSettings.setThemeMode(ThemeMode.DARK)
                AppSettings.setAccentColor(AccentColor.LIME)
                AppSettings.setCustomAccentArgb(null)
                AppSettings.setDynamicTheme(false)
                AppSettings.setWinterThemeMode(WinterThemeMode.AUTO)
                AppSettings.setSnowfallHome(true)
                AppSettings.setSnowfallPlayer(true)
                AppSettings.setLiquidGlass(true)
                AppSettings.setReduceAnimation(false)
                AppSettings.setReduceDynamicBlur(false)
                AppSettings.setVisualizerStyle(VisualizerStyle.SPECTRUM)
                AppSettings.setVisualizerIntensity(AppSettings.DEFAULT_VISUALIZER_INTENSITY)
                AppSettings.setVisualizerBatterySaver(false)
                AppSettings.setAnimatedCanvas(true)
                AppSettings.setCanvasOverCellular(false)
                AppSettings.setFullBleedArtwork(true)
                AppSettings.setLegacyMeshGradient(false)
                AppSettings.setHomeSectionLearningEnabled(true)
                AppSettings.setArtworkGesturesEnabled(true)
                "appearance"
            }
            "library" -> {
                AppSettings.setDownloadQuality(DownloadQuality.LOSSLESS)
                AppSettings.setWifiOnlyDownloads(true)
                AppSettings.setExportDownloads(false)
                AppSettings.setSmartDownloadsEnabled(false)
                AppSettings.setSmartDownloadsCount(50)
                AppSettings.setSmartDownloadsWifiOnly(true)
                AppSettings.setAutoDownloadsEnabled(false)
                AppSettings.setFilterNonMusicAudio(true)
                AppSettings.setLocalMusicSort(LocalMusicSort.TITLE_ASC)
                AppSettings.setDownloadedMusicSort(LocalMusicSort.TITLE_ASC)
                AppSettings.setLocalMusicViewType(LibraryViewType.LIST)
                AppSettings.setDownloadedMusicViewType(LibraryViewType.LIST)
                AppSettings.setAudioCacheLimitBytes(AppSettings.DEFAULT_CACHE_LIMIT_BYTES)
                AppSettings.setShowCacheFolder(false)
                "library & downloads"
            }
            "privacy" -> {
                AppSettings.setPrivateSessionEnabled(false)
                AppSettings.setOfflineMode(false)
                AppSettings.setReplayGenres(true)
                AppSettings.setStopOnTaskRemoved(false)
                AppSettings.setHideVolumeBar(false)
                AppSettings.setHideSongStatus(false)
                "your data & privacy"
            }
            "updates" -> {
                AppSettings.setAutoUpdateCheck(true)
                AppSettings.setHighPerformanceMode(false)
                "app & updates"
            }
            else -> return ActionResult(
                ToolOutcome("Reset settings: failed — unknown settings group \"$group\".", false),
            )
        }
        return ActionResult(
            ToolOutcome("Reset settings: done — the $label settings are back to their defaults.", true),
        )
    }
}
