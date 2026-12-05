package com.music.sonariq.playback.smart

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.round
import kotlin.math.roundToLong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The AI DJ layer for AutoMix: an off-device model picks a transition
 * style for a pair of tracks, and this file is everything about that
 * decision that can be decided — and tested — without the model.
 *
 * The split is deliberate. The model is good at taste (which gesture
 * suits this pair of songs?) and bad at rails (it will happily ask for
 * a ninety-second fade, or a beat-match between tracks whose grids were
 * never trusted). So the model only ever produces an [AiDjDirective] —
 * a style, a duration, an optional tempo nudge — and [applyAiDirective]
 * translates that directive onto the local planner's [TransitionPlan],
 * clamped to the same limits the shipped planner already obeys. The
 * local plan stays authoritative: a directive can restyle a transition,
 * it can never unblock one, turn a gapless album handoff into a mix, or
 * exceed the fade and tempo rails the renderer was built for. When the
 * model is unreachable, times out, or answers nonsense, the caller
 * simply keeps the local plan, so playback never waits on the network
 * and never gets worse than the planner alone would have made it.
 */

/**
 * The transition styles the AI may choose between, by wire name.
 *
 * There is deliberately no fade_gap style: the overlap engine renders a
 * transition as two decks playing across one shared window, and it has
 * no phase in which neither deck is audible. A silent gap would need a
 * different renderer, not a new name here — and offering the model a
 * style nothing can execute would only produce directives the
 * translator has to refuse.
 */
enum class AiDjStyle(val wireName: String) {
    /** A plain equal-power blend; on a calm pair, the long ambient form of it. */
    BLEND("blend"),

    /** A tempo-matched blend on a shared beat grid. */
    BEATMATCH_BLEND("beatmatch_blend"),

    /** A near-instant handoff: the outgoing track stops, the incoming one starts. */
    CUT("cut"),

    /** The outgoing track trails away through a beat-synced echo over a filter ride. */
    ECHO_OUT("echo_out"),

    /** A filter sweep hands over between tracks whose tempi are too far apart to blend flat. */
    FILTER_SWEEP("filter_sweep"),

    /** A beat blend whose low end swaps from the outgoing to the incoming track mid-overlap. */
    BASS_SWAP("bass_swap"),

    /** A hard handoff cued straight onto the incoming track's drop. */
    DROP_SWAP("drop_swap"),
    ;

    companion object {
        /** The style for a wire name, or null when the name names nothing executable. */
        fun fromWireName(name: String?): AiDjStyle? =
            entries.firstOrNull { it.wireName == name }
    }
}

/**
 * One AI decision for one pair of tracks.
 *
 * [durationMs] is the overlap the model asked for, before the
 * translator's clamps; [tempoAdjustPct] is a speed-up ceiling in
 * percent, never a slow-down, mirroring the planner's own rule that
 * tempo only ever moves up (see [MAX_SPEED_UP]). [reason] is the
 * model's own one-line justification, carried for logging and display
 * only — nothing executes it.
 */
data class AiDjDirective(
    val style: AiDjStyle,
    val durationMs: Long,
    val tempoAdjustPct: Double? = null,
    val reason: String = "",
)

/**
 * The wire contract between the app and the model: how a pair of tracks
 * is identified, and how a model answer becomes an [AiDjDirective].
 *
 * Parsing is strict about everything that would change what the
 * listener hears (an unknown style, an out-of-range duration, a tempo
 * request past the speed-up rail all refuse the whole answer) and
 * lenient about everything else (prose around the JSON, unknown keys,
 * an over-long reason), because a model that mostly cooperates should
 * not lose a good decision to formatting — and a model that does not
 * cooperate at all must never get a partial decision through.
 */
object AiDjContract {

    /** The longest overlap a directive may ask for; the translator clamps further per style. */
    const val MAX_DURATION_MS = 30_000L

    /** Styles whose execution is an overlap, so a duration is part of the decision itself. */
    private val DURATION_REQUIRED = setOf(
        AiDjStyle.BLEND,
        AiDjStyle.BEATMATCH_BLEND,
        AiDjStyle.ECHO_OUT,
        AiDjStyle.FILTER_SWEEP,
        AiDjStyle.BASS_SWAP,
    )

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * A stable key for one ordered pair of tracks, so a decision can be
     * cached per pair and reused across planner ticks. Order matters:
     * a transition from A into B is a different decision from B into A,
     * so the ids are joined with a separator that keeps the boundary
     * unambiguous rather than concatenated.
     */
    fun pairKey(currentId: String, nextId: String): String =
        "$currentId\u0001$nextId"

    /**
     * Parses a model answer into a directive, or null when the answer
     * cannot be trusted as one. Never throws: any malformed input is
     * just a missed decision, and the caller falls back to the local
     * plan.
     */
    fun parseResponse(content: String): AiDjDirective? {
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            val obj = json.parseToJsonElement(content.substring(start, end + 1)).jsonObject

            val style = AiDjStyle.fromWireName(obj["style"]?.jsonPrimitive?.contentOrNull)
                ?: return null

            val durationElement = obj["durationMs"]
            val durationMs: Long = if (durationElement != null) {
                val value = durationElement.jsonPrimitive.doubleOrNull ?: return null
                if (!value.isFinite() || value < 0.0 || value > MAX_DURATION_MS) return null
                value.roundToLong()
            } else if (style in DURATION_REQUIRED) {
                return null
            } else {
                // A cut or a drop swap is a moment, not an overlap: no
                // duration was asked for because none is needed.
                0L
            }

            val tempoElement = obj["tempoAdjustPct"]
            val tempoAdjustPct: Double? = if (tempoElement != null) {
                val value = tempoElement.jsonPrimitive.doubleOrNull ?: return null
                // Speed-up only, and never past the planner's own rail:
                // a directive that asks for more is not clamped but
                // refused, because it shows the answer was not made
                // against the contract it was given.
                if (!value.isFinite() || value < 0.0 || value > MAX_SPEED_UP * 100) return null
                value
            } else {
                null
            }

            val reason = obj["reason"]?.jsonPrimitive?.contentOrNull?.take(120) ?: ""
            AiDjDirective(
                style = style,
                durationMs = durationMs,
                tempoAdjustPct = tempoAdjustPct,
                reason = reason,
            )
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * What the model is told, and what it is told about a pair.
 *
 * The prompt carries the decision guidance a working DJ would apply —
 * beat-match what is close and compatible, filter or echo what is not,
 * cut into a drop rather than blending up to it — because the model's
 * judgement is the whole point of asking it; the contract above, not
 * the prompt, is what enforces the rails. [pairSummary] carries only
 * measured facts from the two analyses, in the same terms the local
 * policy uses, so the model and the planner are judging the same pair.
 */
object AiDjPrompt {

    /** The standing instructions for every pair decision. */
    fun systemPrompt(): String = """
        You are a DJ choosing ONE transition style for a pair of songs: the outgoing song that is
        playing now and the incoming song that follows it. Judge the pair from the facts you are
        given about their tempo, key, energy and vocals, and answer with ONLY a JSON object of
        the form {"style": ..., "durationMs": ..., "tempoAdjustPct": ..., "reason": "..."}.
        No prose, no explanation outside the JSON. "reason" is one short line saying why the
        style fits this pair. "tempoAdjustPct" is optional; include it only for a beatmatch,
        as a speed-up percentage between 0 and 10.

        The styles you may choose:
        - "blend": a plain, smooth crossfade between the two songs. Fits almost any pair and is
          the safe default when nothing more ambitious is supported by the facts.
        - "beatmatch_blend": the two songs overlap on a shared beat grid, tempo-matched. Fits
          when the tempi are close and the keys are compatible.
        - "cut": a near-instant handoff from the outgoing song to the incoming one. Fits a sharp
          change of mood or tempo, or a join where any overlap would clash.
        - "echo_out": the outgoing song trails away through a beat-synced echo as it leaves.
          Fits an outgoing song with room to trail, especially where a long blend would clash.
        - "filter_sweep": a filter sweep hands over from one song to the next. Fits tempi too
          far apart to blend flat, or clashing keys that should not sit on a shared grid.
        - "bass_swap": a beat blend whose low end swaps from the outgoing to the incoming song
          partway through the overlap. Fits matched tempi where the incoming song's low end is
          the moment that should land.
        - "drop_swap": a hard handoff cued straight onto the incoming song's drop. Fits when the
          incoming song has a drop worth arriving on.

        How to decide:
        - Close BPM and a compatible key: choose "beatmatch_blend" with a longer duration.
        - A large BPM gap or clashing keys: choose "filter_sweep", "echo_out" or "cut" instead
          of a beatmatch.
        - A big energy rise into the incoming track, especially if it has a drop: choose
          "drop_swap" or "cut".
        - Both tracks calm and low-energy: choose "blend" with a long duration.
        - Heavy vocals on both sides at the join: choose a shorter "cut" or "echo_out" rather
          than a long blend, so the two voices do not sing over each other.
        - For blended styles, "durationMs" should be between 2000 and 12000.
    """.trimIndent()

    /** A number with at most one decimal place, and no trailing ".0". */
    private fun fmt(value: Double): String {
        if (!value.isFinite()) return "unknown"
        val rounded = round(value * 10) / 10
        return if (rounded == rounded.roundToLong().toDouble()) {
            rounded.roundToLong().toString()
        } else {
            rounded.toString()
        }
    }

    /** Mean energy of the samples inside [from]..[until]; 0 when there is no curve there. */
    private fun meanEnergyIn(curve: List<EnergySample>, from: Double, until: Double): Double {
        var sum = 0.0
        var count = 0
        for (sample in curve) {
            if (sample.time.isFinite() && sample.energy.isFinite() &&
                sample.time >= from && sample.time <= until
            ) {
                sum += sample.energy
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    /**
     * The facts about one pair, as compact labelled lines: identity and
     * duration, tempo (with the incoming tempo folded into the outgoing
     * octave, the way the policy compares them), trusted keys and their
     * compatibility, beat confidence, the policy tier, the energy at the
     * join, the vocal evidence, the incoming entry points the analyzer
     * found, and where the outgoing track can end.
     */
    fun pairSummary(
        outgoing: TrackAnalysis,
        incoming: TrackAnalysis,
        outgoingInfo: TransitionTrackInfo,
        incomingInfo: TransitionTrackInfo,
    ): String {
        val outgoingDuration = outgoing.duration.orZero().takeIf { it > 0 }
            ?: (outgoingInfo.durationMs / 1000.0)
        val incomingDuration = incoming.duration.orZero().takeIf { it > 0 }
            ?: (incomingInfo.durationMs / 1000.0)

        val alignedIncomingBpm = alignTempoOctave(outgoing.bpm.orZero(), incoming.bpm.orZero())
        val bpmGapPct = if (outgoing.bpm.orZero() > 0) {
            abs(alignedIncomingBpm - outgoing.bpm) / outgoing.bpm * 100
        } else {
            0.0
        }

        val outgoingKey = trustedKeyOf(outgoing)
        val incomingKey = trustedKeyOf(incoming)
        val keyLine = if (outgoingKey != null && incomingKey != null) {
            val score = camelotScore(outgoingKey, incomingKey)
            "Keys: $outgoingKey / $incomingKey" +
                " (compatibility score ${score?.let { fmt(it) } ?: "unknown"}" +
                ", compatible: ${if (camelotCompatible(outgoingKey, incomingKey)) "yes" else "no"}" +
                ", clash: ${if (keyClashBetween(outgoing, incoming)) "yes" else "no"})"
        } else {
            "Keys: ${outgoingKey ?: "unknown"} / ${incomingKey ?: "unknown"}"
        }

        val verdict = assessTransitionTier(outgoing, incoming, advanced = true)

        val rankedIn = rankMixInCandidates(incoming)
        val candidateTypes = rankedIn.map { it.type }.distinct()
        val bestDrop = rankedIn.firstOrNull { it.type == "main_drop" || it.type == "intro_drop" }
        val mixOutAnchor = resolveMixOutAnchor(outgoing)

        return buildString {
            appendLine("Outgoing: ${outgoingInfo.title.ifBlank { "unknown" }} - ${outgoingInfo.artist.ifBlank { "unknown" }}")
            appendLine("Incoming: ${incomingInfo.title.ifBlank { "unknown" }} - ${incomingInfo.artist.ifBlank { "unknown" }}")
            appendLine("Durations: outgoing ${fmt(outgoingDuration)}s, incoming ${fmt(incomingDuration)}s")
            appendLine(
                "BPM: outgoing ${fmt(outgoing.bpm.orZero())}, incoming ${fmt(incoming.bpm.orZero())}" +
                    " (octave-aligned ${fmt(alignedIncomingBpm)}, gap ${fmt(bpmGapPct)}%)",
            )
            appendLine(keyLine)
            appendLine(
                "Beat confidence: outgoing ${fmt(outgoing.beatConfidence.orZero())}" +
                    ", incoming ${fmt(incoming.beatConfidence.orZero())}",
            )
            appendLine(
                "Policy tier: ${verdict.tier}" +
                    if (verdict.reasons.isEmpty()) "" else " (${verdict.reasons.joinToString(", ")})",
            )
            appendLine(
                "Energy at the join: outgoing last 15s ${fmt(meanEnergyIn(outgoing.energyCurve, outgoingDuration - 15.0, outgoingDuration))}" +
                    ", incoming first 15s ${fmt(meanEnergyIn(incoming.energyCurve, 0.0, 15.0))}",
            )
            appendLine(
                "Vocal probability: outgoing ${fmt(outgoing.vocalProbability.orZero())}" +
                    ", incoming ${fmt(incoming.vocalProbability.orZero())}",
            )
            val outgoingVocal = vocalActivityBetween(outgoing, outgoingDuration - 12.0, outgoingDuration)
            val incomingVocal = vocalActivityBetween(incoming, 0.0, 12.0)
            if (outgoingVocal != null || incomingVocal != null) {
                appendLine(
                    "Vocal activity at the join: outgoing last 12s ${outgoingVocal?.let { fmt(it) } ?: "unknown"}" +
                        ", incoming first 12s ${incomingVocal?.let { fmt(it) } ?: "unknown"}",
                )
            }
            appendLine(
                "Incoming mix-in candidates: " +
                    if (candidateTypes.isEmpty()) "none" else candidateTypes.joinToString(", "),
            )
            if (bestDrop != null) {
                appendLine("Incoming drop: ${bestDrop.type} at ${fmt(bestDrop.time)}s")
            }
            appendLine("Outgoing mix-out anchor: ${mixOutAnchor.type} at ${fmt(mixOutAnchor.time)}s")
        }.trimEnd()
    }
}

/** The outcome of translating a directive: the plan to use, and the style that was applied, if any. */
data class AiDjApplication(
    val plan: TransitionPlan,
    val appliedStyle: AiDjStyle?,
)

/**
 * Rewrites [base] — the local planner's plan for this pair — according
 * to [directive], and reports which style was applied.
 *
 * A null [AiDjApplication.appliedStyle] with the base plan returned
 * unchanged is a refusal, and refusals are routing decisions, not
 * errors: the pair keeps the transition the local planner chose. Two
 * refusals are absolute — a blocked plan stays blocked, and a gapless
 * album handoff stays gapless, whatever the model asked for — because
 * those are facts about what the listener is playing, not judgements
 * about how to mix it. The rest refuse per style, where the pair cannot
 * support the gesture: a beat-match needs a beat-capable base plan, an
 * echo needs tail room in the outgoing file, a drop swap needs a drop.
 *
 * Everything applied stays inside the shipped rails: fades clamp to
 * the planner's own 12 s overlap ceiling (16 s for the ambient shape,
 * whose whole point is length), tempo only ever moves up and only as
 * far as the directive's capped percentage, and the plan's reason,
 * vocal overlap and policy reasons are the local planner's and are
 * never rewritten here.
 */
fun applyAiDirective(
    base: TransitionPlan,
    directive: AiDjDirective,
    outgoing: TrackAnalysis,
    incoming: TrackAnalysis,
    currentTime: Double,
    durationSeconds: Double,
): AiDjApplication {
    if (base.blocked || base.transitionStyle == TransitionStyle.GAPLESS) {
        return AiDjApplication(base, null)
    }

    /**
     * [base] re-timed around a new fade length: the transition still
     * ends where the local planner ended it, and starts [fade] earlier.
     */
    fun withFade(fade: Double): TransitionPlan {
        val start = max(0.0, base.transitionEnd - fade)
        return base.copy(
            fadeSeconds = fade,
            transitionStart = start,
            shouldStart = currentTime >= start,
            markerVisible = base.markerVisible,
        )
    }

    val requestedSeconds = directive.durationMs / 1000.0

    return when (directive.style) {
        AiDjStyle.BLEND -> {
            // The ambient shape is the one base style a blend must not
            // shorten into an ordinary crossfade: it earned its length
            // from a calm join, so it keeps the ambient ceiling and name.
            val ceiling = if (base.transitionStyle == TransitionStyle.AMBIENT) 16.0 else 12.0
            val plan = withFade(clamp(requestedSeconds, 1.0, ceiling)).copy(
                transitionStyle = if (base.transitionStyle == TransitionStyle.AMBIENT) {
                    TransitionStyle.AMBIENT
                } else {
                    TransitionStyle.EQUAL_POWER
                },
                incomingPlaybackRate = 1.0,
                outgoingPlaybackRate = 1.0,
                bassSwap = false,
                filterSweep = 0.0,
                echoSeconds = 0.0,
            )
            AiDjApplication(plan, directive.style)
        }

        AiDjStyle.BEATMATCH_BLEND -> {
            // A directive cannot manufacture a beat grid: the base plan
            // must already carry beat evidence (a tempo move, a phase
            // lock, or the blend style itself) before a beat-match may
            // restyle it.
            val beatCapable = base.incomingPlaybackRate != 1.0 ||
                base.outgoingPlaybackRate != 1.0 ||
                base.phaseLock ||
                base.transitionStyle == TransitionStyle.DJ_BLEND
            if (!beatCapable) return AiDjApplication(base, null)

            var fade = clamp(requestedSeconds, 2.0, 12.0)
            if (base.beatSeconds > 0) {
                // A beat-matched overlap is counted in beats, like the
                // planner counts it: snap to whole beats, never fewer
                // than two, never past the ceiling.
                val beats = max(2.0, round(fade / base.beatSeconds))
                var snapped = beats * base.beatSeconds
                if (snapped > 12.0) {
                    snapped = floor(12.0 / base.beatSeconds) * base.beatSeconds
                }
                if (snapped >= 2 * base.beatSeconds) fade = snapped
            }
            var plan = withFade(fade).copy(transitionStyle = TransitionStyle.DJ_BLEND)
            val pct = directive.tempoAdjustPct
            if (pct != null) {
                val cap = 1.0 + pct / 100
                plan = plan.copy(
                    incomingPlaybackRate = plan.incomingPlaybackRate.coerceIn(1.0, cap),
                    outgoingPlaybackRate = plan.outgoingPlaybackRate.coerceIn(1.0, cap),
                )
            }
            AiDjApplication(plan, directive.style)
        }

        AiDjStyle.CUT -> {
            val plan = withFade(0.15).copy(
                transitionStyle = TransitionStyle.EQUAL_POWER,
                incomingPlaybackRate = 1.0,
                outgoingPlaybackRate = 1.0,
                bassSwap = false,
                filterSweep = 0.0,
                echoSeconds = 0.0,
            )
            AiDjApplication(plan, directive.style)
        }

        AiDjStyle.ECHO_OUT -> {
            val beat = when {
                base.beatSeconds > 0 -> base.beatSeconds
                outgoing.bpm.orZero() in MIN_BPM..MAX_BPM -> 60.0 / outgoing.bpm
                else -> return AiDjApplication(base, null)
            }
            // The echo tail is generated from the outgoing player's own
            // audio after the transition ends; without room for the
            // whole tail plus slack, the last repeats would be cut off
            // by the end of the file, so the gesture is refused whole.
            if (durationSeconds - base.transitionEnd < echoTailSeconds(beat) + 0.5) {
                return AiDjApplication(base, null)
            }
            val plan = withFade(clamp(requestedSeconds, max(2.0, 2 * beat), 12.0)).copy(
                transitionStyle = TransitionStyle.DJ_FILTER,
                filterVariant = FilterTransitionVariant.ECHO_RIDE,
                echoSeconds = beat,
            )
            AiDjApplication(plan, directive.style)
        }

        AiDjStyle.FILTER_SWEEP -> {
            val plan = withFade(clamp(requestedSeconds, 2.0, 12.0)).copy(
                transitionStyle = TransitionStyle.DJ_FILTER,
                filterVariant = FilterTransitionVariant.SWEEP,
                filterSweep = 1.0,
                bassSwap = false,
            )
            AiDjApplication(plan, directive.style)
        }

        AiDjStyle.BASS_SWAP -> {
            // The swap point itself is the local planner's measurement
            // of this pair's low end; the directive chooses the gesture,
            // not the fraction.
            val plan = withFade(clamp(requestedSeconds, 2.0, 12.0)).copy(
                transitionStyle = TransitionStyle.DJ_BLEND,
                bassSwap = true,
                bassSwapFraction = base.bassSwapFraction,
            )
            AiDjApplication(plan, directive.style)
        }

        AiDjStyle.DROP_SWAP -> {
            val drop = rankMixInCandidates(incoming)
                .firstOrNull { it.type == "main_drop" || it.type == "intro_drop" }
                ?: return AiDjApplication(base, null)
            // Landing on a drop with almost none of the song left after
            // it would hand the listener a fragment, not an arrival.
            if (incoming.duration.orZero() - drop.time < 5.0) {
                return AiDjApplication(base, null)
            }
            val plan = withFade(0.15).copy(
                transitionStyle = TransitionStyle.EQUAL_POWER,
                incomingPlaybackRate = 1.0,
                outgoingPlaybackRate = 1.0,
                bassSwap = false,
                filterSweep = 0.0,
                echoSeconds = 0.0,
                incomingCueTime = drop.time,
                incomingHandoffTime = drop.time,
            )
            AiDjApplication(plan, directive.style)
        }
    }
}
