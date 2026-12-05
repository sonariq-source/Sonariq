package com.music.sonariq.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.music.sonariq.data.DebugLog as Log
import com.music.sonariq.data.lyrics.AutoOffsetSource
import com.music.sonariq.data.lyrics.LyricsAutoOffset
import com.music.sonariq.data.lyrics.LyricsRepository
import com.music.sonariq.data.lyrics.VocalSyncMeasurer
import com.music.sonariq.data.lyrics.lyricsLinesFingerprint
import com.music.sonariq.data.settings.AppSettings
import com.music.sonariq.playback.smart.TrackAnalysis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Whether a vocal measurement may be stored over [existing] for lines
 * fingerprinted [fingerprint]: always, except over an AI record for
 * the *same* lines.
 *
 * The AI measurement was made from transcribed words and outranks the
 * envelope correlation, so a vocal verdict never displaces it. Any
 * other record — a vocal one, or an AI one measured against different
 * lines that no longer apply — may be replaced: the current lines are
 * what is being measured, and a later AI measurement for them will in
 * turn replace this one, because the AI path writes unconditionally.
 * Pure, so the precedence is testable without a device.
 */
internal fun vocalStoreAllowed(existing: LyricsAutoOffset?, fingerprint: String): Boolean =
    existing == null ||
        existing.fingerprint != fingerprint ||
        existing.source != AutoOffsetSource.AI

/**
 * On-device vocal-sync measurement: the key-free counterpart of the
 * auto offset [AiWordSync] records from its transcription attempts.
 *
 * Where [AiWordSync] needs the build-time transcription key — and is
 * dormant in a build without one — this job needs nothing but the
 * track's own analysis, which the Automix analyzer already computes
 * and stores for transitions: its Phase 1 DSP pass leaves a
 * vocal-activity curve over the whole track
 * ([TrackAnalysis.vocalEnvelope]). When a track has settled,
 * not-yet-word-synced lyrics and a completed analysis, a job here
 * correlates the two with [VocalSyncMeasurer] and stores the verdict
 * through the same [AppSettings.lyricsAutoOffsets] records the AI
 * path writes, tagged [AutoOffsetSource.VOCAL] (see
 * [vocalStoreAllowed] for how the two measurements share one slot).
 *
 * Nothing is decoded or fetched by this job. The analysis is the
 * analyzer's: the job reads it through the bridge the playback service
 * installs ([installAnalysisBridge]) and, where none exists yet, asks
 * through the same bridge for the analyzer's ordinary pass — the one
 * that fetches the track's canonical rendition itself, under its own
 * rules. A stream therefore reaches the measurer only as analysis the
 * app was already willing to compute, and a background offer still
 * honours the Wi-Fi-only setting, exactly as [AiWordSync]'s does.
 *
 * A job that cannot measure — no analysis ever lands, the gates in
 * [VocalSyncMeasurer] refuse the evidence, the track is an
 * instrumental — writes nothing and is remembered for an hour, so a
 * track that cannot be helped is not re-polled on every play. A job
 * that measures writes the record, and the record itself is the
 * memory: those lines are never measured again, and different lines
 * (a provider upgrade) retire the record by fingerprint and are
 * offered fresh.
 */
object VocalSync {

    private const val TAG = "Sonariq"

    /** How long a track+lines pair that could not be measured rests before another offer polls again. */
    private const val FAILURE_COOLDOWN_MS = 60L * 60 * 1000

    /** How often a job re-reads the analysis while waiting for one to land. */
    private const val ANALYSIS_POLL_MS = 3_000L

    /** How many polls a job waits for an analysis before giving up this time. */
    private const val ANALYSIS_POLLS = 40

    /** Background jobs in flight at once; the player's own offer is never turned away by it. */
    private const val MAX_BACKGROUND_JOBS = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Video ids with a job running, so a track is only ever measured once at a time. */
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** (videoId, fingerprint) to when a job last failed to measure it; see [FAILURE_COOLDOWN_MS]. */
    private val failedAt = ConcurrentHashMap<String, Long>()

    private val _measuring = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Video ids a job is measuring right now — waiting on analysis or
     * correlating. The lyrics sheet reads this for its "Measuring…"
     * state; it is a statement about work in flight, never a promise
     * that a measurement will land.
     */
    val measuring: StateFlow<Set<String>> = _measuring

    @Volatile
    private var appContext: Context? = null

    /** Reads a track's analysis as the analyzer knows it; installed by the playback service. */
    @Volatile
    private var analysisProvider: ((String) -> TrackAnalysis?)? = null

    /** Asks the analyzer for a track's ordinary pass; installed beside [analysisProvider]. */
    @Volatile
    private var analysisRequester: ((String, Long) -> Unit)? = null

    /**
     * Hands the object its context, once, from the Application — the
     * same pattern as [AiWordSync.init], and for the same reason: the
     * triggers have no context of their own to pass, and the gates
     * below need one for the network check. No-op jobs until this has
     * run: every [maybeMeasure] before [init] returns without starting
     * anything.
     */
    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /**
     * Installs the bridge to the playback service's analyzer, once,
     * from the service's own creation. Until it is installed a job can
     * still run — it simply never sees an analysis, waits out its
     * polls, and records a failure like any other dead end.
     */
    fun installAnalysisBridge(
        provider: (String) -> TrackAnalysis?,
        requester: (String, Long) -> Unit,
    ) {
        analysisProvider = provider
        analysisRequester = requester
    }

    /**
     * Offers [videoId] for vocal-sync measurement; returns immediately
     * either way.
     *
     * [immediate] is the player's offer for the track on screen, which
     * runs whatever the connection. Background offers (the warm-up
     * worker, the list prefetch) pass false and are held to the
     * Wi-Fi-only setting while [AppSettings.aiWifiOnly] is on, checked
     * at offer time — the same rule [AiWordSync.maybeAlign] lives by.
     */
    fun maybeMeasure(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        isrc: String? = null,
        immediate: Boolean,
    ) {
        if (videoId.isBlank()) return
        if (videoId in inFlight) return
        val context = appContext ?: return
        if (!immediate && AppSettings.aiWifiOnly.value && !isUnmetered(context)) return
        if (!immediate && inFlight.size >= MAX_BACKGROUND_JOBS) return
        // The gate read the set; this add is the arbiter, as in AiWordSync.
        if (!inFlight.add(videoId)) return
        scope.launch {
            try {
                runMeasure(videoId, title, artist, durationMs, isrc)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A failed measurement is a non-event: the track keeps
                // its unshifted sync and a later offer may try again.
                Log.d(TAG, "Vocal sync skipped for $videoId: ${e.message}")
            } finally {
                inFlight.remove(videoId)
                _measuring.update { it - videoId }
            }
        }
    }

    /** The job itself. Every early return is a quiet, retryable dead end. */
    private suspend fun runMeasure(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        isrc: String?,
    ) {
        // The lines to measure: the cache first, and only where the
        // cache has nothing, the ordinary lookup with the user's own
        // sources — the same discipline as AiWordSync.runAlign, so a
        // job never asks for lyrics in a way the listener switched off.
        val sources = AppSettings.lyricsSources.value
        if (sources.isEmpty()) return
        val cached = LyricsRepository.readCache(videoId, isrc)
        val result = cached ?: LyricsRepository.lyrics(
            videoId = videoId,
            title = title,
            artist = artist,
            durationMs = durationMs,
            sources = sources,
            order = AppSettings.lyricsSourceOrder.value,
            prioritizeSyllableSync = AppSettings.prioritizeSyllableSync.value,
            isrc = isrc,
        ) ?: return
        // The same population the AI measurement serves: lines with
        // words worth shifting that nobody has word-timed yet. A
        // provider's word timings are verified truth and retire auto
        // offsets by design; an AI result already carries its own
        // measurement. What is left — honest line sync — is exactly
        // what a uniform offset can still fix.
        if (!result.isAiWordSyncCandidate()) return

        val fingerprint = lyricsLinesFingerprint(result.lines)
        // Already measured for these exact lines, by either measurer:
        // the record is the memory, and there is nothing to redo.
        val existing = AppSettings.lyricsAutoOffsets.value[videoId]
        if (existing != null &&
            existing.version == LyricsAutoOffset.CURRENT_VERSION &&
            existing.fingerprint == fingerprint
        ) {
            return
        }
        val failureKey = "$videoId:$fingerprint"
        val lastFailure = failedAt[failureKey]
        if (lastFailure != null &&
            System.currentTimeMillis() - lastFailure < FAILURE_COOLDOWN_MS
        ) {
            return
        }

        _measuring.update { it + videoId }
        val analysis = awaitAnalysis(videoId, durationMs)
        val measurement = analysis?.let {
            VocalSyncMeasurer.measure(
                lines = result.lines,
                curveTimesMs = it.energyCurve.map { sample -> (sample.time * 1000).toLong() },
                curveValues = it.vocalEnvelope,
                durationMs = if (durationMs > 0) durationMs else (it.duration * 1000).toLong(),
            )
        }
        if (measurement == null ||
            measurement.verdict != VocalSyncMeasurer.Verdict.MEASURED
        ) {
            // No analysis, or evidence the measurer would not sign:
            // nothing is stored, and the pair rests for a while.
            failedAt[failureKey] = System.currentTimeMillis()
            if (measurement != null) {
                Log.d(
                    TAG,
                    "Vocal sync not measured for $videoId: " +
                        "peak=${measurement.peakCorrelation} margin=${measurement.peakMargin}",
                )
            }
            return
        }
        // Re-read at the write: an AI record for these lines may have
        // landed while this job polled, and it wins (see
        // [vocalStoreAllowed]).
        val atStore = AppSettings.lyricsAutoOffsets.value[videoId]
        if (!vocalStoreAllowed(atStore, fingerprint)) return
        AppSettings.setLyricsAutoOffset(
            videoId,
            LyricsAutoOffset(
                offsetMs = measurement.offsetMs,
                fingerprint = fingerprint,
                source = AutoOffsetSource.VOCAL,
            ),
        )
        Log.d(
            TAG,
            "Vocal sync measured $videoId: ${measurement.offsetMs} ms " +
                "(peak=${measurement.peakCorrelation}, margin=${measurement.peakMargin})",
        )
    }

    /**
     * The track's completed analysis, or null after [ANALYSIS_POLLS]
     * polls. Asks for the analyzer's ordinary pass once, up front —
     * through the bridge, so the fetch, when one is needed, is the
     * analyzer's own canonical-rendition fetch and not a second
     * download path — then waits: an analysis takes seconds, and a
     * stored one restored from disk takes a tick.
     */
    private suspend fun awaitAnalysis(
        videoId: String,
        durationMs: Long,
    ): TrackAnalysis? {
        val provider = analysisProvider ?: return null
        provider(videoId)?.takeIf { it.isMeasurable() }?.let { return it }
        runCatching { analysisRequester?.invoke(videoId, durationMs) }
        repeat(ANALYSIS_POLLS) {
            delay(ANALYSIS_POLL_MS)
            provider(videoId)?.takeIf { it.isMeasurable() }?.let { return it }
        }
        return null
    }

    /**
     * Whether this analysis can be measured against: a real result
     * (not the analyzer's ready-but-empty write-off) carrying a
     * whole-track vocal envelope that lines up with its energy curve.
     */
    private fun TrackAnalysis.isMeasurable(): Boolean =
        isUsable &&
            vocalEnvelope.isNotEmpty() &&
            vocalEnvelope.size == energyCurve.size

    /** Whether the active network is unmetered — [AiWordSync]'s own check, kept in step. */
    private fun isUnmetered(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}
