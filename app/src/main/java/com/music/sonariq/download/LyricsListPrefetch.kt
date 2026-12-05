package com.music.sonariq.download

import com.music.sonariq.data.DebugLog as Log
import com.music.sonariq.data.lyrics.LyricsRepository
import com.music.sonariq.data.lyrics.PrefetchCandidate
import com.music.sonariq.data.lyrics.planListPrefetch
import com.music.sonariq.data.model.Song
import com.music.sonariq.data.model.durationMillis
import com.music.sonariq.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Warms the lyrics cache for tracks that are merely on screen — a Home
 * shelf, a built moment station, a playlist or album page — so playing one
 * of them later opens the lyrics panel with the words already there.
 *
 * Everything goes through [LyricsRepository.lyrics], so the disk cache is
 * the only state this fills, tracks already cached or remembered as
 * genuine misses are never re-asked, and a race the player (or another
 * prefetch) already started for a track is joined rather than duplicated.
 * Runs as a child of the caller's scope: leaving the screen cancels
 * whatever has not started, while anything already racing finishes inside
 * the repository and still lands in the cache.
 *
 * Silent and best-effort, on the same terms as the queue prefetch: the
 * lyrics prefetch setting gates it, two lookups run at a time, and a
 * failure simply leaves that track to fetch at play time as before.
 */
object LyricsListPrefetch {

    private const val TAG = "Sonariq"
    private const val ITEM_TIMEOUT_MS = 60_000L

    suspend fun prefetch(songs: List<Song>) {
        if (!AppSettings.lyricsPrefetch.value || !AppSettings.syncedLyrics.value) return
        // Deferrable background work: while music is playing or the
        // listener is actively using the app, the foreground owns the
        // device and this pass stands aside. Callers re-offer the same
        // lists on the next screen visit or home load, so a deferred pass
        // loses nothing but its timing.
        if (
            com.music.sonariq.data.settings.shouldDeferBackgroundWork(
                isPlaying = com.music.sonariq.playback.PlaybackActivity.isPlaying,
                userInteracting = com.music.sonariq.playback.PlaybackActivity.userInteracting(),
            )
        ) {
            Log.d(TAG, "lyrics list prefetch deferred: foreground active")
            return
        }
        val sources = AppSettings.lyricsSources.value
        if (sources.isEmpty()) return
        val candidates = songs
            .filter { it.localUri == null && it.videoId.isNotBlank() }
            .map { song ->
                PrefetchCandidate(
                    videoId = song.videoId,
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMillis(),
                    album = song.albumName,
                )
            }
        if (candidates.isEmpty()) return
        // The cache and miss checks are suspend and the planner's probe is
        // not, so they happen up front, as in the queue prefetch.
        val uncached = candidates.filter { candidate ->
            !LyricsRepository.hasFinalLyrics(candidate.videoId, null) &&
                !LyricsRepository.isKnownMiss(candidate.videoId)
        }
        val plan = planListPrefetch(uncached) { false }
        if (plan.isEmpty()) return
        val order = AppSettings.lyricsSourceOrder.value
        val prioritize = AppSettings.prioritizeSyllableSync.value
        val semaphore = Semaphore(2)
        coroutineScope {
            plan.forEach { candidate ->
                launch {
                    semaphore.withPermit {
                        try {
                            val result = withTimeoutOrNull(ITEM_TIMEOUT_MS) {
                                LyricsRepository.lyrics(
                                    videoId = candidate.videoId,
                                    title = candidate.title,
                                    artist = candidate.artist,
                                    durationMs = candidate.durationMs,
                                    album = candidate.album,
                                    sources = sources,
                                    order = order,
                                    prioritizeSyllableSync = prioritize,
                                )
                            }
                            // A line-only result is offered for AI word
                            // sync, as a background job: fire-and-forget,
                            // with the dedupe and Wi-Fi-only gates inside
                            // AiWordSync deciding whether it runs. The job
                            // outlives this prefetch's scope on purpose —
                            // leaving the screen should not cancel a
                            // measurement already under way.
                            if (result != null && result.isAiWordSyncCandidate()) {
                                AiWordSync.maybeAlign(
                                    videoId = candidate.videoId,
                                    title = candidate.title,
                                    artist = candidate.artist,
                                    durationMs = candidate.durationMs,
                                    immediate = false,
                                )
                                VocalSync.maybeMeasure(
                                    videoId = candidate.videoId,
                                    title = candidate.title,
                                    artist = candidate.artist,
                                    durationMs = candidate.durationMs,
                                    immediate = false,
                                )
                            }
                            // A settled nothing — every provider missed,
                            // or answered with a placeholder — is offered
                            // for AI transcription instead: word-synced
                            // lines built from a hearing of the track's
                            // own audio, stored below every provider
                            // result. The job re-checks the cache before
                            // spending anything, so a prefetch timeout on
                            // a race that later lands is harmless.
                            if (result == null) {
                                AiWordSync.maybeTranscribe(
                                    videoId = candidate.videoId,
                                    title = candidate.title,
                                    artist = candidate.artist,
                                    durationMs = candidate.durationMs,
                                    immediate = false,
                                )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Log.d(TAG, "list lyrics prefetch skipped for ${candidate.videoId}: ${e.message}")
                        }
                    }
                }
            }
        }
    }
}
