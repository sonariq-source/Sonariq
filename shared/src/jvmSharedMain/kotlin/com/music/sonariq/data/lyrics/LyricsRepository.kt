package com.music.sonariq.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Where the player gets its lyrics.
 *
 * Sources tried in [order] — the user's own priority list in Settings,
 * defaulting to [LyricsSource.offered]; a [hidden][LyricsSource.hidden] one is
 * never asked, whatever the saved settings say:
 *
 *  - [LrcRed] — Apple Music TTML filed by ISRC, and the catalogue
 *    [BiniLyrics] itself answers from.
 *  - [BetterLyrics], [PaxSenix] and [BiniLyrics] — Apple Music TTML,
 *    per-syllable, from three independent hosts so one having a bad day
 *    doesn't cost the timing.
 *  - [LyricsPlus] — the YouLy+ backend; finest timing of the lot, flakiest hosting.
 *  - [SimpMusicLyrics] — keyed on the video id, so it can't fetch the wrong edit.
 *  - [Unison] — contributed rather than licensed; thin, and occasionally the
 *    only place a track exists.
 *  - [LrcLib], [Musixmatch], [KuGou] — between them almost always up, and
 *    [KuGou] carries a lot that the others don't.
 *
 * Every enabled source is asked *at the same time*, but their answers are
 * taken in [order]: the loop awaits them one at a time in that sequence, so a
 * lower-priority source finishing first never preempts one still pending
 * ahead of it. Asked one after another instead, a miss on each source would
 * cost its own round trip before the next was even tried, and a track with no
 * lyrics anywhere would spend the best part of a minute finding that out with
 * eight of them. Run together, a miss costs whatever the slowest one needed
 * to still be waited on took.
 *
 * Answers are ranked by [LyricsLookupPolicy.tierOf]: a tier-0 answer (a TTML
 * source, word-synced, with syllables) wins outright, lesser real word sync
 * (tiers 1–3) is held as the best so far while better tiers are hunted, and
 * a merely line-timed answer (tier 5) is taken only as a fallback from the
 * highest-priority source that had it — better a whole line lighting up in
 * sync than the right animation on lyrics that don't exist.
 *
 * Within a tier, an answer whose timings cannot belong to this track — a
 * different edit's, whose sung span overshoots the track's duration or
 * ends long before it — is demoted below a fitting answer of the same
 * tier (see [LyricsLookupPolicy.assessFit]). The check only re-ranks: an
 * answer it condemns is still delivered when nothing better exists, and
 * it never crosses tiers.
 *
 * ### Matching on the recording
 *
 * Everything above matches a *name*, and a name is ambiguous in a way that
 * matters: a single and its album cut share a title, an artist and very nearly
 * a length, and routinely differ in the words. An ISRC names one recording and
 * settles it. Two sources accept one — [BiniLyrics] and [LyricsPlus] — and
 * [BiniLyrics] is also the one that hands them out, reporting the ISRC of
 * whatever its own search matched.
 *
 * So the recording is settled *before* anybody is asked for words: one small
 * search against [BiniLyrics], whose answer is a name every other source can
 * use. It costs a round trip at the head of the lookup, which is why it is
 * capped at [IDENTIFY_TIMEOUT_MS] and why its result is kept against the video
 * id — a track asked about twice pays for this once. A downloaded or local file
 * can skip it entirely: its own tags name the recording, which is what the
 * [isrc] parameter is for.
 *
 * Only run when the user has [LyricsSource.BINI_LYRICS] enabled. It is a
 * request to a third party like any other, and a source somebody has turned off
 * is a source this app does not contact — not even for something it would only
 * use to help the sources they left on.
 *
 * Winners are kept on disk keyed by video id (ISRC as the fallback), gzipped
 * beside the translation cache under [CACHE_DIRECTORY], so a track asked about
 * twice pays the providers once. A final cache hit settles a lookup outright;
 * a provisional one only seeds it, and the providers are raced again for real
 * word sync. Reads never invent lyrics — estimated word timings left over in
 * an old entry are stripped, not trusted. Where [cacheDir] is null, everything
 * stays in memory.
 */
object LyricsRepository {

    /** Lyrics, which source they turned out to come from, and how precisely they are timed. */
    data class Result(
        val source: LyricsSource,
        val lines: List<LyricLine>,
        val timing: LyricTiming = lines.lyricTiming(),
    )

    /**
     * [sources] is the user's pick from Settings; anything not in it is not
     * contacted at all. An empty set means no lyrics, which is the same answer
     * as switching the feature off. [order] is tried first-to-last; a source
     * missing from it (an upgrade that added one after the order was last
     * saved) falls in after everything named, in [LyricsSource]'s own order.
     *
     * [prioritizeSyllableSync] decides what happens once *something* has come
     * back: off, the highest-priority source's own answer is taken as-is,
     * word-synced or not — priority is priority, and second-guessing it with
     * more network calls after it has already answered is not what "first"
     * was supposed to mean. On, a merely line-synced answer is kept only as a
     * fallback, and the search keeps going through the rest of [order] for a
     * word-synced one, taking the top-priority source that has one.
     */
    suspend fun lyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        sources: Set<LyricsSource> = LyricsSource.entries.toSet(),
        order: List<LyricsSource> = LyricsSource.entries,
        prioritizeSyllableSync: Boolean = false,
        isrc: String? = null,
        /** Called from the provider job itself, including for lazily-started providers. */
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        /**
         * Reports a completed provider attempt. A null result is a genuine miss;
         * a cancelled race loser is deliberately not reported as one.
         */
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        /** Lets callers turn a cancelled race loser back into "not fetched". */
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
        /**
         * Player lookups only: how long to wait for the whole race before
         * surfacing the best already-matched result through
         * [onDeadlineResult]. Null (the default, used by every background
         * prefetch) keeps the original run-to-completion behaviour.
         */
        deadlineMs: Long? = null,
        /**
         * Called at most once, when [deadlineMs] passes with a matched
         * result already in hand. The lookup keeps racing afterwards (unless
         * the deadline result was tier 0, which settles it): the returned
         * value is the final winner, which may be an upgrade
         * ([LyricsLookupPolicy.isUpgrade]) over the deadline result. Only
         * results that passed the race's own matching are ever reported here.
         */
        onDeadlineResult: ((Result) -> Unit)? = null,
    ): Result? {
        // A remembered genuine miss answers at once — no race, no wait —
        // until its TTL runs out. Checked before any shared work is joined
        // or started, so a missed track costs nothing to reopen. The one
        // exception is a cache entry that has landed since the miss was
        // recorded — an AI transcription stored while a timed-out
        // background race was still running, say: an entry retires the
        // miss, as a cache write does, so what was stored is never hidden
        // behind the record of the lookup that failed to find it.
        if (isKnownMiss(videoId, isrc)) {
            if (readCache(videoId, isrc) == null) return null
            withContext(Dispatchers.IO) { forgetMiss(videoId, isrc) }
        }
        // One race per track: a prefetch already running for this track is
        // the player's lookup too, rather than a second set of requests
        // racing the first. Callers' source callbacks are fanned out, so a
        // joining caller still hears every provider attempt.
        val key = inFlightKey(videoId, sources, order, prioritizeSyllableSync, isrc)
        val callbacks = SourceCallbacks(onSourceStarted, onSourceResult, onSourceCancelled)
        val entry = inFlight.computeIfAbsent(key) { createdKey ->
            val created = InFlightLookup()
            created.listeners += callbacks
            if (onDeadlineResult != null) created.deadlineListeners += onDeadlineResult
            created.deferred = lookupScope.async {
                try {
                    raceLyrics(
                        videoId = videoId,
                        title = title,
                        artist = artist,
                        durationMs = durationMs,
                        album = album,
                        sources = sources,
                        order = order,
                        prioritizeSyllableSync = prioritizeSyllableSync,
                        isrc = isrc,
                        emitStarted = created::emitStarted,
                        emitResult = created::emitResult,
                        emitCancelled = created::emitCancelled,
                        deadlineAtNanos = created::deadlineAtNanos,
                        emitDeadline = created::emitDeadline,
                    )
                } finally {
                    inFlight.remove(createdKey, created)
                }
            }
            created
        }
        if (callbacks !in entry.listeners) entry.listeners += callbacks
        // The deadline belongs to the shared lookup, not to whoever started
        // it: a player joining a background race still gets its deadline,
        // and the earliest deadline any caller asked for is the one used.
        if (deadlineMs != null) {
            val current = entry.requestedDeadlineMs
            if (current == null || deadlineMs < current) {
                entry.requestedDeadlineMs = deadlineMs
            }
        }
        if (onDeadlineResult != null) {
            // Joined after the deadline already fired: hand over what it
            // surfaced rather than leaving this caller waiting in silence.
            entry.addDeadlineListener(onDeadlineResult)?.let { onDeadlineResult(it) }
        }
        return entry.deferred.await()
    }

    /**
     * The provider race itself, run once per track in [lookupScope] and
     * shared by every concurrent caller — see [lyrics]. Previously this was
     * the whole of [lyrics]; the matching, ordering and winner rules are
     * unchanged.
     */
    private suspend fun raceLyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        sources: Set<LyricsSource>,
        order: List<LyricsSource>,
        prioritizeSyllableSync: Boolean,
        isrc: String?,
        emitStarted: (LyricsSource) -> Unit,
        emitResult: (LyricsSource, Result?) -> Unit,
        emitCancelled: (LyricsSource) -> Unit,
        /** The shared lookup's deadline as an absolute nanoTime, or null. */
        deadlineAtNanos: () -> Long?,
        emitDeadline: (Result) -> Unit,
    ): Result? = coroutineScope {
        val sequence = (order + LyricsSource.offered)
            .distinct()
            .filter { it in sources && !it.hidden }

        // Every source but [SimpMusicLyrics] is asked for a name, and
        // YouTube's is not the name anyone catalogued. Cleaned once, here,
        // rather than by whichever source thought to do it for itself.
        val searchTitle = title.forLyricsSearch()
        val searchArtist = artist.artistForLyricsSearch()

        // Settled before anyone is asked for words, so every source that can
        // name the recording does. What the caller knows beats what we worked
        // out last time, and both beat asking again.
        val known = isrc?.takeIf { it.isNotBlank() } ?: isrcs[videoId]
        // Already asked about this one: the disk cache answers before any
        // provider is even started, so a repeat lookup costs no round trips
        // — but only a final entry (real word sync, tiers 0–3 of
        // [LyricsLookupPolicy.tierOf]) settles the lookup outright. A
        // provisional entry (line sync, plain, or stripped estimated words)
        // is kept as the seed: it seeds the fallback below, so the player
        // can surface it through the deadline path, while the race keeps
        // hunting for a final result to replace it with.
        var provisionalSeed: Result? = null
        readCache(videoId, known, expectedTitle = title, expectedArtist = artist)?.let { cached ->
            // A final entry settles the lookup outright — unless its
            // timings cannot belong to this track (a different edit's,
            // settled by an earlier lookup), in which case it only seeds
            // the race like a provisional entry: shown if nothing better
            // turns up, replaced by anything that fits.
            if (LyricsLookupPolicy.isFinal(cached) &&
                LyricsLookupPolicy.fitsTrack(cached, durationMs)
            ) {
                return@coroutineScope cached
            }
            // A provisional seed can still carry word timings (an AI
            // measurement is tier 4), and the seed's return paths hand it
            // up exactly as read — so it passes the same delivery
            // judgement here: timings this duration proves belong to a
            // different recording are stripped (for non-TTML and AI
            // timings — a TTML source's are verified by source) before
            // the seed can be surfaced, cached copy or not. See
            // [LyricsValidation].
            provisionalSeed = with(LyricsValidation) {
                cached.withoutUnfitWordTimings(durationMs)
            }
        }
        val hit = if (known == null) {
            identify(videoId, searchTitle, searchArtist, durationMs, album, sequence)
        } else {
            null
        }
        val recording = known ?: hit?.isrc?.takeIf { it.isNotBlank() }
        val documents = SharedDocuments(this)

        // Genius is a plain text web scraper. To preserve bandwidth and avoid rate-limiting,
        // it starts lazily and is only contacted if all higher-priority synced sources miss.
        val racing: List<Pair<LyricsSource, Deferred<Result?>>> = sequence.map { source ->
            val startMode = if (source == LyricsSource.GENIUS) kotlinx.coroutines.CoroutineStart.LAZY else kotlinx.coroutines.CoroutineStart.DEFAULT
            source to async(Dispatchers.IO, start = startMode) {
                emitStarted(source)
                try {
                    val found = fetch(
                        source,
                        videoId,
                        searchTitle,
                        searchArtist,
                        durationMs,
                        album,
                        recording,
                        hit,
                        documents::get,
                    )?.let { result(source, it, durationMs) }
                    emitResult(source, found)
                    found
                } catch (cancelled: CancellationException) {
                    emitCancelled(source)
                    throw cancelled
                } catch (_: Exception) {
                    emitResult(source, null)
                    null
                }
            }
        }

        try {
            // The tier-5 fallback: the provisional seed where there is one,
            // otherwise the first merely line-synced (or plain, or stripped)
            // answer the race turns up. Kept so the panel is never empty
            // while the hunt for real word sync goes on.
            var lineSynced: Result? = provisionalSeed
            // The best final answer so far. Tier 0 returns the moment it
            // lands — unless its timings cannot belong to this track, in
            // which case it is held here like any other final result
            // while a fitting same-tier rival is hunted.
            var bestFinal: Result? = null
            // Writes a winner through to the disk cache before handing it up,
            // so the next lookup for this track skips the providers entirely.
            // Estimated word timings are stripped first and the timing is
            // recomputed from what is left: if the winner has real word sync
            // it stays word-synced; if it is line-synced it stays line-synced.
            // Fake word timings are worse than honest lines.
            suspend fun deliver(result: Result): Result {
                val lines = result.lines.withoutEstimatedWords()
                val stripped = result.copy(lines = lines, timing = lines.lyricTiming())
                // The last word on what may be shown as word sync: word
                // timings this track's own duration proves belong to a
                // different recording are rejected here, at delivery —
                // except a TTML source's, which are verified by source
                // and play raw (see [LyricsValidation]) —
                // the result is handed up (and cached) as the honest
                // line sync underneath its text instead. Fit still never
                // blocks a result; it is the timings it condemns that do
                // not survive, not the words. See [LyricsValidation].
                val timed = with(LyricsValidation) {
                    stripped.withoutUnfitWordTimings(durationMs)
                }
                writeCache(videoId, recording, timed, title, artist)
                return timed
            }
            // The player's deadline, counted from the shared lookup's
            // start and read through [deadlineAtNanos] on every pass: a
            // caller can join an already-running background race and bring
            // its deadline with it. When the deadline passes, the best
            // result that has *already* matched is surfaced through
            // [emitDeadline] instead of the panel waiting on the slowest
            // straggler; the race then keeps going, and only an upgrade
            // ([LyricsLookupPolicy.isUpgrade]) over what was surfaced can
            // replace it — the upgrade path below. Pure background lookups
            // never have a deadline requested, so for them the waits below are the
            // original unbounded ones, in short slices so a deadline
            // requested mid-wait is still honoured.
            var deadlineResult: Result? = null
            var deadlineFired = false
            // Only ever peeks at jobs that have already finished — awaiting
            // one here would start the lazy plain-text source early and
            // would wait on exactly the stragglers the deadline exists to
            // skip. What it picks goes through the race's own winner rules
            // ([LyricsLookupPolicy.pickDeadlineWinner]), so the deadline can
            // only surface a result the full race would itself have taken.
            suspend fun fireDeadline() {
                if (deadlineFired) return
                deadlineFired = true
                val completed = racing.map { (_, job) ->
                    if (job.isCompleted && job.getCompletionExceptionOrNull() == null) {
                        runCatching { job.await() }.getOrNull()
                    } else {
                        null
                    }
                }
                val best = LyricsLookupPolicy.pickDeadlineWinner(
                    completedInOrder = completed,
                    prioritizeSyllableSync = prioritizeSyllableSync,
                    fallback = lineSynced,
                    durationMs = durationMs,
                ) ?: return
                // Surfacing the provisional seed itself writes nothing: the
                // seed is already the cache entry, and returning it later
                // must not refresh it — only a genuinely better race result
                // is delivered (and so written) over it.
                val delivered = if (best === provisionalSeed) best else deliver(best)
                deadlineResult = delivered
                emitDeadline(delivered)
                // A tier-0 deadline result (a TTML source, word-synced,
                // with syllables) is the best this race can ever produce;
                // the caller's return value is already decided. Any other
                // tier leaves the race running for an upgrade.
                if (LyricsLookupPolicy.tierOf(delivered) == 0) {
                    throw DeadlineSettled(delivered)
                }
            }
            try {
                for ((source, job) in racing) {
                    // Once a final result is in hand, a source that cannot
                    // return word timings can never upgrade it, so there is
                    // nothing to wait on: skip awaiting it (its job, already
                    // started, is cancelled with the other losers below).
                    // The race keeps hunting only while word-capable sources
                    // remain unresolved.
                    if (bestFinal != null && !source.wordSynced) {
                        continue
                    }
                    // If we already found a line-synced or better result, skip Genius completely.
                    // Genius is started lazily, so skipping it here is also
                    // what keeps it from ever being started once a final
                    // result (or any result at all) exists.
                    if ((lineSynced != null || deadlineResult != null || bestFinal != null) &&
                        source == LyricsSource.GENIUS
                    ) {
                        continue
                    }

                    // Awaits [job], honouring the shared lookup's deadline
                    // whenever one has been requested by any caller.
                    suspend fun awaitJob(): Result? {
                        while (true) {
                            if (deadlineFired) {
                                // Past the deadline: keep collecting, but
                                // only an upgrade over what was surfaced is
                                // acted on.
                                return runCatching { job.await() }.getOrNull()
                            }
                            val deadlineAt = deadlineAtNanos()
                            if (deadlineAt == null) {
                                withTimeoutOrNull(DEADLINE_POLL_MS) {
                                    runCatching { job.await() }.getOrNull()
                                }
                                if (job.isCompleted) {
                                    return runCatching { job.await() }.getOrNull()
                                }
                                // Still running and still no deadline: wait
                                // another slice.
                                continue
                            }
                            val remainingMs = (deadlineAt - System.nanoTime()) / NANOS_PER_MS
                            if (remainingMs <= 0L) {
                                fireDeadline()
                                return runCatching { job.await() }.getOrNull()
                            }
                            val raced = withTimeoutOrNull(remainingMs) {
                                runCatching { job.await() }.getOrNull()
                            }
                            if (raced == null && !job.isCompleted) {
                                // The wait timed out on a job still running:
                                // that is the deadline, not a miss.
                                fireDeadline()
                                return runCatching { job.await() }.getOrNull()
                            }
                            return raced
                        }
                    }
                    val found = awaitJob()
                    if (found == null) continue
                    val tier = LyricsLookupPolicy.tierOf(found)
                    if (tier == 0) {
                        // The best tier there is: nothing still racing can
                        // beat it, so the lookup is decided — unless its
                        // timings cannot belong to this track, in which
                        // case it is held like any other final result and
                        // the hunt goes on for a same-tier one that fits.
                        // A held tier 0 still wins at the end if no fitting
                        // rival lands: fit re-ranks, it never blocks.
                        if (LyricsLookupPolicy.fitsTrack(found, durationMs)) {
                            return@coroutineScope deliver(found)
                        }
                        if (LyricsLookupPolicy.isUpgradeWithFit(bestFinal, found, durationMs)) {
                            bestFinal = found
                        }
                        continue
                    }
                    if (tier <= 3) {
                        // A final result. Without syllable prioritization the
                        // first timed answer was always taken as-is, and a
                        // word-synced one was taken outright — keep that
                        // early return, for an answer whose timings can
                        // belong to this track. One that provably cannot is
                        // held like a prioritized answer instead, and the
                        // hunt goes on for a fitting one: fit re-ranks
                        // within the tier, it never blocks. Otherwise hold
                        // it as the best so far (an upgrade only when
                        // strictly better than the best held — by tier, by
                        // timing strength, or, within a tier, by fit — and,
                        // where the deadline already surfaced something,
                        // only when it upgrades that too) and keep hunting
                        // for a better tier while word-capable sources
                        // remain.
                        if (!prioritizeSyllableSync &&
                            LyricsLookupPolicy.fitsTrack(found, durationMs)
                        ) {
                            // Past the deadline, that early return is an
                            // upgrade claim over what was surfaced, so it is
                            // held to the same upgrade test as everything
                            // else; before it, it is unconditional, as ever.
                            val surfacedBefore = deadlineResult
                            if (surfacedBefore == null ||
                                LyricsLookupPolicy.isUpgradeWithFit(
                                    surfacedBefore,
                                    found,
                                    durationMs,
                                )
                            ) {
                                return@coroutineScope deliver(found)
                            }
                            continue
                        }
                        val surfaced = deadlineResult
                        if ((surfaced == null ||
                                LyricsLookupPolicy.isUpgradeWithFit(surfaced, found, durationMs)) &&
                            LyricsLookupPolicy.isUpgradeWithFit(bestFinal, found, durationMs)
                        ) {
                            bestFinal = found
                        }
                        continue
                    }
                    // Tier 5: fallback only, as ever — the first one is kept,
                    // except that one which upgrades the provisional seed (or,
                    // past the deadline, upgrades what was surfaced) replaces
                    // it, since the seed exists to be improved on. The early
                    // return, like the final tiers', now also asks that the
                    // answer's timings can belong to this track; and within
                    // the tier a fitting answer replaces a held one whose
                    // timings cannot, seed included — the seed exists to be
                    // improved on, and a cached misfit is the first thing
                    // the check exists to correct.
                    if (!prioritizeSyllableSync && deadlineResult == null &&
                        found.lines.any { it.timeMs > 0 } &&
                        LyricsLookupPolicy.fitsTrack(found, durationMs)
                    ) {
                        return@coroutineScope deliver(found)
                    }
                    when {
                        lineSynced == null -> lineSynced = found
                        lineSynced === provisionalSeed &&
                            LyricsLookupPolicy.isUpgradeWithFit(lineSynced, found, durationMs) ->
                            lineSynced = found
                        deadlineResult != null &&
                            LyricsLookupPolicy.isUpgradeWithFit(deadlineResult, found, durationMs) &&
                            LyricsLookupPolicy.isUpgradeWithFit(lineSynced, found, durationMs) ->
                            lineSynced = found
                        !LyricsLookupPolicy.fitsTrack(lineSynced, durationMs) &&
                            LyricsLookupPolicy.fitsTrack(found, durationMs) &&
                            LyricsLookupPolicy.tierOf(lineSynced) ==
                            LyricsLookupPolicy.tierOf(found) &&
                            LyricsLookupPolicy.timingRank(lineSynced.timing) ==
                            LyricsLookupPolicy.timingRank(found.timing) ->
                            lineSynced = found
                    }
                }
            } catch (settled: DeadlineSettled) {
                return@coroutineScope settled.result
            }
            bestFinal?.let { best ->
                val surfaced = deadlineResult
                // A held final result replaces what the deadline surfaced
                // only as an upgrade over it — by tier, by timing
                // strength, or, within a tier, by fit; anything else
                // leaves the surfaced (already delivered) result as the
                // answer.
                if (surfaced != null &&
                    !LyricsLookupPolicy.isUpgradeWithFit(surfaced, best, durationMs)
                ) {
                    return@coroutineScope surfaced
                }
                return@coroutineScope deliver(best)
            }
            deadlineResult?.let { surfaced ->
                // A tier-5 fallback that upgrades what was surfaced is the
                // one late result allowed to replace it; otherwise the
                // surfaced result stands. Where what was surfaced is the
                // seed itself, it is returned as-is — never re-delivered.
                val fallback = lineSynced
                if (fallback != null && fallback !== provisionalSeed &&
                    LyricsLookupPolicy.isUpgradeWithFit(surfaced, fallback, durationMs)
                ) {
                    return@coroutineScope deliver(fallback)
                }
                return@coroutineScope surfaced
            }
            lineSynced?.let { fallback ->
                // The provisional seed, unimproved on: hand it back exactly
                // as it was read, without rewriting its cache entry (no
                // stored-at refresh for a result the race did not better).
                if (fallback === provisionalSeed) return@coroutineScope fallback
                return@coroutineScope deliver(fallback)
            }
            // Every provider was asked and none matched: a genuine miss,
            // remembered so reopening this track answers promptly instead
            // of re-running the whole race. A provisional seed or any other
            // result above has already returned by now, so reaching here
            // means there was no result at all — a seed is never a miss.
            // An empty source set is a settings state, not a miss, and is
            // never remembered.
            if (sequence.isNotEmpty()) recordMiss(videoId, recording)
            null
        } finally {
            // Whoever lost the race is no longer worth waiting on, and
            // coroutineScope will not return while they are still running.
            racing.forEach { it.second.cancel() }
            documents.cancel()
        }
    }

    private suspend fun fetch(
        source: LyricsSource,
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        isrc: String?,
        /** What [identify] already found, where it ran; saves a second search. */
        hit: BiniLyrics.Hit?,
        /** Fetches a document once per lookup, however many sources want it. */
        get: suspend (String) -> String?,
    ): List<LyricLine>? {
        val found = when (source) {
            LyricsSource.LRC_RED -> LrcRed.lyrics(title, artist, durationMs, isrc, get)
            LyricsSource.BETTER_LYRICS -> BetterLyrics.lyrics(title, artist, durationMs, album)
            LyricsSource.BETTER_LYRICS_PORTATO -> BetterLyrics.portato(title, artist, durationMs, album)
            LyricsSource.LYRICS_PLUS -> LyricsPlus.lyrics(title, artist, durationMs, album, isrc)
            LyricsSource.BINI_LYRICS ->
                (hit?.let { BiniLyrics.lyricsFor(it, get) }
                    ?: BiniLyrics.lyrics(title, artist, durationMs, album, isrc, get))
                    ?.also { remember(videoId, it.isrc) }
                    ?.lines
            LyricsSource.UNISON -> Unison.lyrics(title, artist, durationMs, album)
            LyricsSource.SIMP_MUSIC -> SimpMusicLyrics.lyrics(videoId, durationMs)
            LyricsSource.YOUTUBE_TRANSCRIPT -> YouTubeTranscriptLyrics.lyrics(videoId)
            LyricsSource.YOUTUBE_MUSIC -> YouTubeMusicLyrics.lyrics(videoId)
            LyricsSource.LRCLIB -> LrcLib.lyrics(title, artist, durationMs)
            LyricsSource.MUSIXMATCH -> Musixmatch.lyrics(title, artist, durationMs)
            LyricsSource.PAXSENIX -> PaxSenix.lyrics(title, artist, durationMs, album)
            LyricsSource.PAXSENIX_SPOTIFY -> PaxSenix.spotifyLyrics(title, artist, durationMs)
            LyricsSource.PAXSENIX_MUSIXMATCH -> PaxSenix.musixmatchLyrics(title, artist, durationMs)
            LyricsSource.KUGOU -> KuGou.lyrics(title, artist, durationMs, album)
            LyricsSource.MEGALOBIZ -> Megalobiz.lyrics(title, artist)
            LyricsSource.GENIUS -> Genius.lyrics(title, artist)
            // Not a source anything is fetched from: the name a
            // transcription of the track's own audio carries. It is
            // hidden, so the race never schedules it; the branch exists
            // because the when is exhaustive, and answers as a miss if
            // it were ever reached.
            LyricsSource.AI_TRANSCRIPTION -> null
        }
        return found
    }

    /**
     * Whichever source won, its lines get the same last pass: the answering
     * vocal split off the lead so it can be drawn under it. Done here rather
     * than in each parser because most of them write it as a bracket and only
     * [TtmlLyrics] knows it structurally — [withBackgroundVocals] leaves that
     * one's own split alone.
     */
    internal fun result(
        source: LyricsSource,
        lines: List<LyricLine>,
        durationMs: Long,
    ): Result? {
        // The one funnel every provider's answer passes through, so the
        // timing rules are enforced here once rather than in each
        // parser: no negative stamps, no backwards or out-of-order
        // words, nothing starting past the track's end — a line whose
        // words break a rule they cannot be repaired under keeps its
        // text and loses the timings (see [withValidWordTimings]).
        val prepared = lines.withBackgroundVocals().withValidWordTimings(durationMs)
        // And the funnel's other judgement: a placeholder is not an
        // answer. A source that serves its "no words here" card — the
        // instrumental card, the not-found sentence, a timed file with
        // no text in it — has *missed*, whatever its payload is shaped
        // like, so the funnel answers null and the race moves on to
        // the sources still to answer, exactly as it does for an empty
        // response. Judged here, once, rather than in each provider:
        // every catalogue has its own card, and the next one invented
        // is caught by the same rule (see [PlaceholderLyrics]).
        if (PlaceholderLyrics.isPlaceholderOnly(prepared)) return null
        return Result(source, prepared, prepared.lyricTiming())
    }

    /**
     * Longest the lookup will wait to find out which recording this is.
     *
     * Short on purpose. Knowing the recording makes every match better, but not
     * knowing it only puts things back where they were a release ago, and a
     * lyrics panel sitting empty because one host is having a slow morning is a
     * worse failure than a fuzzy match.
     */
    private const val IDENTIFY_TIMEOUT_MS = 2_500L

    /**
     * The one request made before the race: which recording is this?
     *
     * Skipped entirely when the source that answers it is switched off, and
     * given up on rather than waited out — see [IDENTIFY_TIMEOUT_MS]. What it
     * finds is remembered, so a track pays for this once rather than once per
     * lookup, and the hit is handed back so [BiniLyrics] need not search twice.
     */
    private suspend fun identify(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        sequence: List<LyricsSource>,
    ): BiniLyrics.Hit? {
        if (LyricsSource.BINI_LYRICS !in sequence) return null
        val hit = withTimeoutOrNull(IDENTIFY_TIMEOUT_MS) {
            runCatching { BiniLyrics.identify(title, artist, durationMs, album) }.getOrNull()
        }
        if (hit == null) return null
        remember(videoId, hit.isrc)
        return hit
    }

    /** How many recordings to keep in hand; see [isrcs]. */
    private const val REMEMBERED = 100

    /**
     * The recording behind a video id, once something has worked it out.
     *
     * Bounded, least-recently-used, and in memory only. This is a shortcut,
     * not a store: losing it costs one fuzzy match, which is what every lookup
     * did before any of this, and keeping it on disk would mean keeping a
     * wrong answer on disk too.
     */
    private val isrcs: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(REMEMBERED, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>) = size > REMEMBERED
        },
    )

    private fun remember(videoId: String, isrc: String?) {
        if (isrc.isNullOrBlank() || videoId.isEmpty()) return
        isrcs.put(videoId, isrc)
    }

    // ---- Shared in-flight lookups -------------------------------------

    private const val NANOS_PER_MS = 1_000_000L

    /** Slice for waits that have no deadline yet; see the race loop. */
    private const val DEADLINE_POLL_MS = 250L

    /** Control flow for a deadline that surfaced a tier-0 winner. */
    private class DeadlineSettled(val result: Result) : Exception()

    /** One caller's provider-attempt callbacks, fanned out from a shared race. */
    private data class SourceCallbacks(
        val started: ((LyricsSource) -> Unit)?,
        val result: ((LyricsSource, Result?) -> Unit)?,
        val cancelled: ((LyricsSource) -> Unit)?,
    )

    /**
     * A race in flight, shared by every concurrent caller for the same
     * track. Runs in [lookupScope] rather than any caller's scope, so one
     * caller leaving (a track skip, a page closing) never cancels work
     * another caller is still waiting on — and the finisher writes the
     * disk cache either way, which is what the next lookup reads.
     */
    private class InFlightLookup {
        lateinit var deferred: Deferred<Result?>
        val listeners = Collections.synchronizedList(mutableListOf<SourceCallbacks>())
        val deadlineListeners =
            Collections.synchronizedList(mutableListOf<(Result) -> Unit>())

        /** When this lookup started, for deadline arithmetic. */
        val startedAtNanos: Long = System.nanoTime()

        /** The earliest deadline any caller has asked for, if any. */
        @Volatile
        var requestedDeadlineMs: Long? = null

        fun deadlineAtNanos(): Long? =
            requestedDeadlineMs?.takeIf { it > 0 }
                ?.let { startedAtNanos + it * NANOS_PER_MS }

        @Volatile
        var deadlineResult: Result? = null
            private set

        fun emitStarted(source: LyricsSource) =
            listeners.toList().forEach { it.started?.invoke(source) }

        fun emitResult(source: LyricsSource, result: Result?) =
            listeners.toList().forEach { it.result?.invoke(source, result) }

        fun emitCancelled(source: LyricsSource) =
            listeners.toList().forEach { it.cancelled?.invoke(source) }

        fun emitDeadline(result: Result) {
            val targets = synchronized(this) {
                deadlineResult = result
                deadlineListeners.toList()
            }
            targets.forEach { it(result) }
        }

        /**
         * Registers a deadline listener, handing back the deadline result
         * when it already fired — atomically, so a listener can never be
         * both registered for the firing and handed the result separately.
         */
        fun addDeadlineListener(listener: (Result) -> Unit): Result? =
            synchronized(this) {
                if (listener !in deadlineListeners) deadlineListeners += listener
                deadlineResult
            }
    }

    private val lookupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlight = ConcurrentHashMap<String, InFlightLookup>()

    /**
     * Identity of one shared lookup: the track, plus the settings that
     * decide its answer. Two callers asking with different source sets are
     * asking different questions and never share a race.
     */
    private fun inFlightKey(
        videoId: String,
        sources: Set<LyricsSource>,
        order: List<LyricsSource>,
        prioritizeSyllableSync: Boolean,
        isrc: String?,
    ): String = buildString {
        append(videoId)
        append('|')
        append(sources.map { it.name }.sorted().joinToString(","))
        append('|')
        append(order.joinToString(",") { it.name })
        append('|')
        append(if (prioritizeSyllableSync) '1' else '0')
        append('|')
        append(isrc.orEmpty())
    }

    // ---- Negative cache ------------------------------------------------

    /** When each track last missed everywhere, this session. Keyed like [cacheKey]. */
    private val sessionMisses = ConcurrentHashMap<String, Long>()

    /**
     * Whether this track is a remembered genuine miss — every enabled
     * provider was asked, none matched, and the miss is still within
     * [LyricsLookupPolicy.NEGATIVE_TTL_MS]. In memory for the session and
     * on disk beside the lyrics cache, so a miss survives a restart too.
     * Never throws; an unreadable entry is simply not a miss.
     */
    suspend fun isKnownMiss(videoId: String, isrc: String? = null): Boolean {
        val key = cacheKey(videoId, isrc) ?: return false
        val now = System.currentTimeMillis()
        sessionMisses[key]?.let { missedAt ->
            if (LyricsLookupPolicy.isNegativeFresh(missedAt, now)) return true
            sessionMisses.remove(key, missedAt)
        }
        return withContext(Dispatchers.IO) {
            diskMutex.withLock {
                val root = cacheDir ?: return@withLock false
                val file = File(File(root, CACHE_DIRECTORY), "$key.miss")
                if (!file.isFile) return@withLock false
                val missedAt = runCatching { file.readText().trim().toLong() }.getOrNull()
                if (missedAt == null ||
                    !LyricsLookupPolicy.isNegativeFresh(missedAt, System.currentTimeMillis())
                ) {
                    file.delete()
                    false
                } else {
                    sessionMisses[key] = missedAt
                    true
                }
            }
        }
    }

    /** Remembers a genuine miss, in memory and (where there is one) on disk. */
    private suspend fun recordMiss(videoId: String, isrc: String?) {
        val key = cacheKey(videoId, isrc) ?: return
        val now = System.currentTimeMillis()
        sessionMisses[key] = now
        withContext(Dispatchers.IO) {
            diskMutex.withLock {
                val root = cacheDir ?: return@withLock
                val directory = File(root, CACHE_DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) return@withLock
                runCatching {
                    File(directory, "$key.miss").writeText(now.toString())
                }
            }
        }
    }

    /** Forgets a remembered miss — a later lookup found lyrics after all. */
    private fun forgetMiss(videoId: String, isrc: String?) {
        val key = cacheKey(videoId, isrc) ?: return
        sessionMisses.remove(key)
        val root = cacheDir ?: return
        runCatching { File(File(root, CACHE_DIRECTORY), "$key.miss").delete() }
    }

    // ---- AI measurement exhaustion --------------------------------------

    /**
     * When this track last exhausted every AI measurement attempt offered
     * to it, in epoch milliseconds, or null when there is no such record.
     *
     * The record is a sidecar file beside the lyrics cache, keyed exactly
     * like the remembered misses (see [isKnownMiss]) and holding the
     * timestamp as plain text. It means one specific thing: every
     * transcription attempt this track was offered came back unable to
     * time the whole song. It is written only by the AI job after a full
     * attempt ladder, never by early bail-outs — no audio, no network —
     * which are transient and say nothing about the track. Background
     * triggers read it through [LyricsLookupPolicy.isAiRetryDue] so such
     * a track is re-offered at most once a day instead of on every play
     * or prefetch.
     *
     * Never throws; a missing cache directory, a missing file, an
     * unreadable file and an unparseable timestamp all read as no record,
     * which [LyricsLookupPolicy.isAiRetryDue] treats as due — a broken
     * record must never bar a track from measurement forever.
     */
    suspend fun aiAttemptExhaustedAtMs(videoId: String, isrc: String? = null): Long? {
        val key = cacheKey(videoId, isrc) ?: return null
        return withContext(Dispatchers.IO) {
            diskMutex.withLock {
                val root = cacheDir ?: return@withLock null
                val file = File(File(root, CACHE_DIRECTORY), "$key.aitried")
                if (!file.isFile) return@withLock null
                runCatching { file.readText().trim().toLong() }.getOrNull()
            }
        }
    }

    /**
     * Records that this track has just exhausted a full set of AI
     * measurement attempts — see [aiAttemptExhaustedAtMs] for what the
     * record means and who may write it. [nowMs] is the exhaustion time,
     * defaulting to now; callers pass it explicitly only in tests.
     *
     * Never throws and does nothing where there is no cache directory:
     * without a disk the record could not outlive the session anyway,
     * and an in-memory copy would only throttle retries this process
     * already dedupes by other means.
     */
    suspend fun noteAiAttemptExhausted(
        videoId: String,
        isrc: String? = null,
        nowMs: Long = System.currentTimeMillis(),
    ) {
        val key = cacheKey(videoId, isrc) ?: return
        withContext(Dispatchers.IO) {
            diskMutex.withLock {
                val root = cacheDir ?: return@withLock
                val directory = File(root, CACHE_DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) return@withLock
                runCatching {
                    File(directory, "$key.aitried").writeText(nowMs.toString())
                }
            }
        }
    }

    /**
     * Forgets an AI exhaustion record — a stored measurement retires it,
     * the same way a cache hit retires a remembered miss. Called only
     * from [storeAiResult] after its successful write, never from the
     * general cache write: an ordinary provisional lookup landing in the
     * cache says nothing about whether measurement can time the track,
     * so it must not reset the throttle.
     */
    private fun forgetAiAttempt(videoId: String, isrc: String?) {
        val key = cacheKey(videoId, isrc) ?: return
        val root = cacheDir ?: return
        runCatching { File(File(root, CACHE_DIRECTORY), "$key.aitried").delete() }
    }

    /**
     * Where fetched lyrics are kept between runs — the phone's cache directory,
     * the desktop's media cache. Null keeps them in memory only.
     */
    @Volatile
    var cacheDir: File? = null

    private val json = Json { ignoreUnknownKeys = true }
    private val diskMutex = Mutex()

    /**
     * Bump this and every file on disk quietly stops matching. Bumped to
     * 2 because entries written before the providers' identity
     * verification existed can hold a wrong song's lyrics under the
     * right key, and those entries must be re-looked-up rather than
     * served — the version mismatch makes them misses on their own, with
     * no manual cache clear for anyone to perform.
     */
    private const val CACHE_VERSION = 2
    private const val CACHE_DIRECTORY = "lyrics_v1"
    private const val MAX_CACHE_FILES = 2000

    @Serializable
    private data class CachedLyrics(
        val version: Int = CACHE_VERSION,
        val source: String,
        val timing: String,
        val lines: List<LyricLine>,
        /**
         * Whether this entry was only provisional (tiers 4–5) when written.
         * Defaulted so payloads written before the field existed — which
         * includes every v1 entry carrying estimated word timings — still
         * decode; they read back as provisional, which their stripped
         * contents are. [CACHE_VERSION] is deliberately not bumped.
         */
        val provisional: Boolean = true,
        /** When this entry was written, in epoch milliseconds; 0 if unknown. */
        val storedAtMs: Long = 0L,
        /**
         * Which version of the AI alignment produced this entry's
         * AI-measured word timings — [AiLyricAligner.ALIGNMENT_VERSION] at
         * the time it was written, or 0 for an entry that carries no
         * AI-measured timings at all.
         *
         * Defaulted to 0 so every payload written before the field existed
         * still decodes, and every such payload's AI-measured timings (all
         * of them measured by the alignment as it stood in the release
         * before this field) read as version 0 — older than any current
         * [AiLyricAligner.ALIGNMENT_VERSION], so [readCache] retires them
         * on the way out rather than letting them be shown again.
         * [CACHE_VERSION] is deliberately not bumped for this: the field
         * default is what makes the old entries readable at all, and
         * bumping the version would discard the honest line sync those
         * entries fall back to along with the timings being retired.
         */
        val aiAlignmentVersion: Int = 0,
        /**
         * The title and artist of the track this entry was fetched for,
         * as the request named them — the identity the entry claims, so
         * a later read holding the track's names can judge whether the
         * entry under this key is that track's at all (see [readCache]).
         * Defaulted so the shape stays decodable for entries written
         * before the fields existed; such entries claim nothing and are
         * judged by the version door alone.
         */
        val claimedTitle: String? = null,
        val claimedArtist: String? = null,
    )

    /**
     * Which cache file a lookup belongs to: the video id first, the ISRC
     * behind it as the fallback. The video id names the exact upload; an ISRC
     * names the recording, which is the same song on every upload. Pure, so
     * it is trivially testable.
     */
    fun cacheKey(videoId: String, isrc: String?): String? {
        val id = videoId.takeIf { it.isNotBlank() }
            ?: isrc?.takeIf { it.isNotBlank() } ?: return null
        val hex = MessageDigest.getInstance("SHA-256")
            .digest(id.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "lyrics:$hex"
    }

    /**
     * Whatever a previous lookup cached for this track, or null.
     *
     * A hit is read only after [cacheKey] matches, so a wrong song never
     * reads another's lyrics. The stored lines are sanitised on the way out,
     * in two passes: AI-measured word timings stamped by an alignment older
     * than the current [AiLyricAligner.ALIGNMENT_VERSION] are stripped first
     * by [withoutAiMeasuredWords], then estimated word timings are stripped
     * by [withoutEstimatedWords]. A stored placeholder — a source's "no
     * words here" card, cached before the ingestion funnel learned to
     * refuse them — is not read as lyrics at all: the read answers null,
     * as though the entry were not there (see [PlaceholderLyrics]). Where either pass changed anything the
     * timing is recomputed from the sanitised lines rather than trusted
     * from the file, so a legacy entry written while estimated timings
     * still circulated — or an entry carrying a superseded AI measurement —
     * comes back as the honest line sync it always was, never as word
     * sync, and the track is offered for re-measurement under the current
     * alignment. An entry stamped with the current alignment version, and
     * an entry nothing was stripped from, read back exactly as stored,
     * with the timing they were stored with. Nothing is invented. Never
     * throws.
     */
    suspend fun readCache(
        videoId: String,
        isrc: String?,
        expectedTitle: String? = null,
        expectedArtist: String? = null,
    ): Result? =
        withContext(Dispatchers.IO) {
            diskMutex.withLock {
                val root = cacheDir ?: return@withLock null
                val key = cacheKey(videoId, isrc) ?: return@withLock null
                val file = File(File(root, CACHE_DIRECTORY), "$key.json.gz")
                if (!file.isFile) return@withLock null
                runCatching {
                    val cached = GZIPInputStream(FileInputStream(file)).bufferedReader().use {
                        json.decodeFromString<CachedLyrics>(it.readText())
                    }
                    // Old format, or a source the enum no longer knows.
                    if (cached.version != CACHE_VERSION) return@runCatching null
                    file.setLastModified(System.currentTimeMillis())
                    // A measurement stamped by an older alignment than the
                    // current one is retired before anything else is made
                    // of these lines: stripped back to the line sync it was
                    // derived from, it is never shown again, and because
                    // what is left is only provisional the track is raced
                    // and offered for re-measurement as usual. Entries
                    // stamped current pass through untouched — the strip
                    // itself is a no-op on lines with no AI-measured words
                    // in them, nested background lines included.
                    val unmeasured = if (
                        cached.aiAlignmentVersion < AiLyricAligner.ALIGNMENT_VERSION
                    ) {
                        cached.lines.withoutAiMeasuredWords()
                    } else {
                        cached.lines
                    }
                    val lines = unmeasured.withoutEstimatedWords()
                        .withValidWordTimings()
                    // An entry that is a placeholder — a source's "no
                    // words here" card, cached by a build from before
                    // the funnel learned to refuse them — is not an
                    // entry: it reads as a miss, so the track is raced
                    // again (and, missing everywhere, offered to the AI
                    // transcription) instead of the card being served
                    // forever off the disk. The file itself is left
                    // alone; a later winner overwrites it through the
                    // ordinary write, and the miss it now causes is
                    // remembered the ordinary way. See [PlaceholderLyrics].
                    if (PlaceholderLyrics.isPlaceholderOnly(lines)) {
                        return@runCatching null
                    }
                    // The entry's own claimed identity, judged where the
                    // caller supplied the track's names: an entry stored
                    // for a different song than the one now asking — a
                    // wrong match written under this key before the
                    // providers learned to verify identity — reads as a
                    // miss, so the track is raced again rather than
                    // served another song's words. The file is left for
                    // the next winner to overwrite, like the placeholder
                    // door above. A claim with no expected name to judge
                    // it against, and an expected name with no claim,
                    // both pass: the check needs both sides.
                    val claimedTitle = cached.claimedTitle
                    if (claimedTitle != null && expectedTitle != null &&
                        !(RecordingMatch.namesMatch(expectedTitle, claimedTitle) &&
                            RecordingMatch.versionsCompatible(expectedTitle, claimedTitle))
                    ) {
                        return@runCatching null
                    }
                    val claimedArtist = cached.claimedArtist
                    if (claimedArtist != null && expectedArtist != null &&
                        !RecordingMatch.artistMatches(expectedArtist, claimedArtist)
                    ) {
                        return@runCatching null
                    }
                    Result(
                        source = LyricsSource.valueOf(cached.source),
                        lines = lines,
                        // Recomputed only where either strip changed the
                        // lines: a stored WORD_SYNCED_ESTIMATED — or a
                        // stored WORD_SYNCED_AI_MEASURED whose measurement
                        // was just retired — must not survive its words
                        // being taken out.
                        timing = if (lines != cached.lines) {
                            lines.lyricTiming()
                        } else {
                            LyricTiming.valueOf(cached.timing)
                        },
                    )
                }.getOrNull()
            }
        }

    /**
     * Whether the disk cache already holds a *final* entry for this track —
     * real word sync, tiers 0–3 of [LyricsLookupPolicy.tierOf]. A merely
     * provisional cached entry (line sync, plain, or stripped estimated
     * words) does not count: a lookup for it still has hunting to do.
     */
    suspend fun hasFinalLyrics(videoId: String, isrc: String? = null): Boolean =
        readCache(videoId, isrc)?.let { LyricsLookupPolicy.isFinal(it) } == true

    /**
     * Stores an AI-measured result — word timings [AiLyricAligner] measured
     * from the track's own audio — over whatever the cache holds for this
     * track, returning whether it was stored.
     *
     * The rules are [LyricsLookupPolicy]'s tiers, applied as a guard rather
     * than a ranking, because this path runs after the race is over and its
     * whole risk is overwriting something better:
     *
     *  - The incoming result is sanitised exactly as the race's deliver
     *    step sanitises a winner — estimated words stripped, timing
     *    recomputed — and
     *    only a result that still times as
     *    [LyricTiming.WORD_SYNCED_AI_MEASURED] afterwards is an AI result
     *    at all. Anything else is refused: this door is not a second way to
     *    write line sync into the cache.
     *  - A *final* cache entry (provider word sync, tiers 0–3) is never
     *    overwritten. Provider timings are the authority; AI timings exist
     *    only where no provider had any.
     *  - An entry that already carries AI-measured timings is left alone:
     *    a second measurement of the same track is the same answer at
     *    another day's prices, and refusing it keeps a background retry
     *    loop from re-measuring a track forever.
     *  - Otherwise the AI result (tier 4) is stored only where it is
     *    strictly better than what is cached — over a line-synced, plain
     *    or estimated entry (tier 5), or over nothing at all.
     *
     * What is stored stays provisional by construction: tier 4 is not
     * [LyricsLookupPolicy.isFinal], so [hasFinalLyrics] keeps answering
     * false for it and every later lookup keeps hunting for provider word
     * sync to replace it with.
     *
     * The check and the write are separate disk operations, each under the
     * cache's own mutex, as everywhere else in this file — nothing here
     * holds the lock across a read and a write. What serialises AI stores
     * for one track in practice is the caller's own in-flight dedupe; two
     * stores racing anyway can only write AI results over each other or
     * over a provisional entry, never over a final one that was already on
     * disk when each of them checked.
     */
    suspend fun storeAiResult(videoId: String, isrc: String?, result: Result): Boolean {
        val lines = result.lines.withoutEstimatedWords().withValidWordTimings()
        val timed = result.copy(lines = lines, timing = lines.lyricTiming())
        if (timed.timing != LyricTiming.WORD_SYNCED_AI_MEASURED) return false
        val existing = readCache(videoId, isrc)
        if (existing != null) {
            if (LyricsLookupPolicy.isFinal(existing)) return false
            if (existing.timing == LyricTiming.WORD_SYNCED_AI_MEASURED) return false
            // A transcription is the one AI entry a measurement *does*
            // replace, despite the shared tier: the measurement times a
            // provider's text, and a provider's text is the authority a
            // transcription was only ever standing in for. The refusal
            // below is by tier; this replacement is by kind.
            if (existing.timing != LyricTiming.WORD_SYNCED_AI_TRANSCRIBED &&
                LyricsLookupPolicy.tierOf(timed) >= LyricsLookupPolicy.tierOf(existing)
            ) {
                return false
            }
        }
        writeCache(videoId, isrc, timed)
        // A stored measurement retires the track's exhaustion record, the
        // same way a cache hit retires a remembered miss: the record
        // existed to throttle retries of a track measurement could not
        // time, and this track has now been timed. Done here rather than
        // in [writeCache], so ordinary provisional writes through the
        // race never reset that throttle.
        forgetAiAttempt(videoId, isrc)
        return true
    }

    /**
     * Stores an AI transcription — the words of the track's own audio,
     * heard and timed by the transcription service, standing in as the
     * lyric because no provider had one (see [TranscriptionLines]) —
     * returning whether it was stored.
     *
     * The twin of [storeAiResult], with the guards tightened to what a
     * transcription is: the last resort, below even a provider's
     * untimed text.
     *
     *  - The incoming result is sanitised as everywhere else, and only
     *    a result that still times as
     *    [LyricTiming.WORD_SYNCED_AI_TRANSCRIBED] afterwards is a
     *    transcription at all. Anything else is refused: this door is
     *    not a second way to write provider lyrics, or measurements,
     *    into the cache.
     *  - **Any** existing entry refuses it. A provider result of any
     *    tier — even plain text — is the authority a transcription
     *    stands in for, an AI-measured entry already carries a
     *    provider's words, and an existing transcription is the same
     *    answer this one would give. A transcription is stored only
     *    where the cache holds nothing at all: the track nobody had
     *    words for, which is the only track it exists for. The refusal
     *    also closes the race the caller's own cache check cannot: a
     *    provider result landing between the check and this store is
     *    never overwritten by the transcription that checked first.
     *
     * What is stored stays provisional by construction: tier 4 is not
     * [LyricsLookupPolicy.isFinal], so every later lookup races the
     * providers again, and a provider result, when one lands, replaces
     * the transcription through the race's ordinary delivery — the
     * store guards here are never asked to defend it.
     *
     * A successful store retires the track's AI exhaustion record, as
     * a stored measurement does in [storeAiResult]: the record existed
     * to throttle retries of a track the AI path could not help, and
     * this track has now been helped.
     */
    suspend fun storeAiTranscription(videoId: String, isrc: String?, result: Result): Boolean {
        val lines = result.lines.withoutEstimatedWords().withValidWordTimings()
        val timed = result.copy(lines = lines, timing = lines.lyricTiming())
        if (timed.timing != LyricTiming.WORD_SYNCED_AI_TRANSCRIBED) return false
        if (readCache(videoId, isrc) != null) return false
        writeCache(videoId, isrc, timed)
        forgetAiAttempt(videoId, isrc)
        return true
    }

    private suspend fun writeCache(
        videoId: String,
        isrc: String?,
        result: Result,
        title: String? = null,
        artist: String? = null,
    ) =
        withContext(Dispatchers.IO) {
            diskMutex.withLock {
                val root = cacheDir ?: return@withLock
                val key = cacheKey(videoId, isrc) ?: return@withLock
                val directory = File(root, CACHE_DIRECTORY)
                if (!directory.exists() && !directory.mkdirs()) return@withLock
                val destination = File(directory, "$key.json.gz")
                val temporary = File(directory, "$key.tmp")
                runCatching {
                    val payload = CachedLyrics(
                        source = result.source.name,
                        timing = result.timing.name,
                        lines = result.lines,
                        provisional = LyricsLookupPolicy.isProvisional(result),
                        storedAtMs = System.currentTimeMillis(),
                        // Stamp which alignment measured this entry, where
                        // it carries a measurement at all, so a later
                        // alignment version can tell its own work from a
                        // superseded one on read. A result timed any other
                        // way carries no measurement and is stamped 0.
                        aiAlignmentVersion = if (
                            result.timing == LyricTiming.WORD_SYNCED_AI_MEASURED
                        ) {
                            AiLyricAligner.ALIGNMENT_VERSION
                        } else {
                            0
                        },
                        // The names this entry was fetched under, stored
                        // as its claim so a later read can judge it (see
                        // [CachedLyrics.claimedTitle]). The AI store
                        // paths pass none: their words come from the
                        // track's own audio, so the identity is inherent
                        // and there is nothing to claim.
                        claimedTitle = title,
                        claimedArtist = artist,
                    )
                    GZIPOutputStream(FileOutputStream(temporary)).bufferedWriter().use {
                        it.write(json.encodeToString(payload))
                    }
                    if (!temporary.renameTo(destination)) {
                        temporary.copyTo(destination, overwrite = true)
                        temporary.delete()
                    }
                    // A hit retires any remembered miss for this track.
                    forgetMiss(videoId, isrc)
                    trimCache(directory)
                }.onFailure { temporary.delete() }
            }
        }

    private fun trimCache(directory: File) {
        val files = directory.listFiles { file -> file.extension == "gz" || file.extension == "miss" }
            ?.sortedBy(File::lastModified)
            .orEmpty()
        if (files.size > MAX_CACHE_FILES) files.take(files.size - MAX_CACHE_FILES).forEach(File::delete)
    }

    /**
     * Documents fetched during one lookup, by URL, so two sources after the
     * same file make one request between them. That is the ordinary case, not
     * an edge: [BiniLyrics]' search answers with an [LrcRed] URL, and [LrcRed],
     * handed the ISRC that search found, asks for exactly that URL too.
     *
     * Each download runs in the lookup's own scope rather than the asking
     * source's, so the source that started it losing the race doesn't take
     * the other one's copy down with it; [cancel] ends whatever is left.
     */
    private class SharedDocuments(private val scope: CoroutineScope) {
        private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()

        suspend fun get(url: String): String? =
            inFlight.computeIfAbsent(url) { scope.async(Dispatchers.IO) { lyricsGet(url) } }.await()

        fun cancel() = inFlight.values.forEach { it.cancel() }
    }
}
