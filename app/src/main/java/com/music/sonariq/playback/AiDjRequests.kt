package com.music.sonariq.playback

import android.os.SystemClock
import android.util.Log
import com.music.sonariq.BuildConfig
import com.music.sonariq.data.aifix.AiChatClient
import com.music.sonariq.data.aifix.AiChatMessage
import com.music.sonariq.data.aifix.AiChatResult
import com.music.sonariq.playback.smart.AiDjContract
import com.music.sonariq.playback.smart.AiDjDirective
import com.music.sonariq.playback.smart.AiDjPrompt
import com.music.sonariq.playback.smart.TrackAnalysis
import com.music.sonariq.playback.smart.TransitionTrackInfo
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Asks the AI service for one transition decision per pair of tracks,
 * ahead of the moment the decision could be used, and holds the answers
 * until the crossfade controller comes looking for them.
 *
 * The contract that makes this safe to run from a planner tick is that
 * playback never waits on it. A plan is only ever *read* by the
 * controller, through [cached], before a transition arms; [ensure] only
 * ever *starts* a request and returns at once. If the service is slow,
 * unreachable, or answers nonsense, there is simply nothing cached when
 * the controller reads, and the pair keeps the local planner's plan —
 * a late answer is simply never used for that pair, though it stays
 * cached in case the same ordered pair comes round again.
 *
 * Failures are remembered briefly rather than retried on every tick:
 * the controller calls [ensure] several times a second for the pair at
 * the head of the queue, and a service that has just failed would
 * otherwise be asked again on each of those ticks for the whole track.
 * The cooldown gives a struggling service room while still letting a
 * later track — minutes on, against a recovered service — ask again.
 */
class AiDjRequests(
    private val chatClient: AiChatClient = AiChatClient(),
) {

    /** Decisions already made, by pair key. Small on purpose: see [ensure]. */
    private val cache = ConcurrentHashMap<String, AiDjDirective>()

    /** Pair keys with a request currently on the wire, so a tick never asks twice for one pair. */
    private val inFlight: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Pair key to the elapsed-realtime moment its last request failed. */
    private val failures = ConcurrentHashMap<String, Long>()

    /** The decision already made for [pairKey], or null when there is none to read. */
    fun cached(pairKey: String): AiDjDirective? = cache[pairKey]

    /**
     * Starts a request for this pair unless one is already answered,
     * already in flight, or recently failed. Returns immediately either
     * way; the answer, if one comes, lands in [cached] for a later tick
     * to read.
     */
    fun ensure(
        scope: CoroutineScope,
        pairKey: String,
        outgoing: TrackAnalysis,
        incoming: TrackAnalysis,
        outgoingInfo: TransitionTrackInfo,
        incomingInfo: TransitionTrackInfo,
    ) {
        if (cache.containsKey(pairKey)) return
        val failedAt = failures[pairKey]
        if (failedAt != null &&
            SystemClock.elapsedRealtime() - failedAt < FAILURE_COOLDOWN_MS
        ) {
            return
        }
        if (!inFlight.add(pairKey)) return
        try {
            launchRequest(scope, pairKey, outgoing, incoming, outgoingInfo, incomingInfo)
        } catch (e: Exception) {
            inFlight.remove(pairKey)
            recordFailure(pairKey)
        }
    }

    private fun launchRequest(
        scope: CoroutineScope,
        pairKey: String,
        outgoing: TrackAnalysis,
        incoming: TrackAnalysis,
        outgoingInfo: TransitionTrackInfo,
        incomingInfo: TransitionTrackInfo,
    ) {
        scope.launch {
            try {
                val result = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                    chatClient.chat(
                        BuildConfig.GROQ_API_KEY,
                        listOf(
                            AiChatMessage("system", AiDjPrompt.systemPrompt()),
                            AiChatMessage(
                                "user",
                                AiDjPrompt.pairSummary(
                                    outgoing,
                                    incoming,
                                    outgoingInfo,
                                    incomingInfo,
                                ),
                            ),
                        ),
                    )
                }
                when (result) {
                    is AiChatResult.Ok -> {
                        val directive = AiDjContract.parseResponse(result.content)
                        if (directive != null) {
                            // Plans are cheap to re-ask and pairs rarely
                            // repeat, so a full cache is cleared rather
                            // than evicted entry by entry.
                            if (cache.size > MAX_CACHED_PAIRS) cache.clear()
                            cache[pairKey] = directive
                            failures.remove(pairKey)
                            Log.d(TAG, "aiDj style=${directive.style.wireName}")
                        } else {
                            recordFailure(pairKey)
                        }
                    }
                    else -> recordFailure(pairKey)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                recordFailure(pairKey)
            } finally {
                inFlight.remove(pairKey)
            }
        }
    }

    private fun recordFailure(pairKey: String) {
        failures[pairKey] = SystemClock.elapsedRealtime()
    }

    private companion object {
        const val TAG = "SonariqAiDj"

        /** How long one request may run before the pair is left to the local plan. */
        const val REQUEST_TIMEOUT_MS = 20_000L

        /** How long a failed pair is left alone before it may be asked about again. */
        const val FAILURE_COOLDOWN_MS = 60_000L

        /** Past this many cached decisions the cache is cleared whole; see [ensure]. */
        const val MAX_CACHED_PAIRS = 40
    }
}
