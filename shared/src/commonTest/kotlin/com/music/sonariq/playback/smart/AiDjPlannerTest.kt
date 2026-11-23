package com.music.sonariq.playback.smart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The AI DJ contract and translator: a model answer only becomes a
 * directive when it obeys the wire rails, and a directive only rewrites
 * a local plan inside the shipped planner's own limits — never over a
 * gapless or blocked plan, and never with a style the pair in front of
 * it cannot support.
 */
class AiDjPlannerTest {

    /** A synthetic, fully analysed track, in the neighbouring suites' pattern. */
    private fun track(
        id: String,
        bpm: Double = 120.0,
        key: String = "C major",
        vocal: Double = 0.1,
        duration: Double = 200.0,
        mixInCandidates: List<MixCandidate> = emptyList(),
    ): TrackAnalysis {
        val beat = 60.0 / bpm
        val downbeats = generateSequence(0.5) { it + 4 * beat }.takeWhile { it < duration - 1 }.toList()
        val energy = (0 until (duration * 2).toInt()).map { EnergySample(it / 2.0, 1.0) }
        return TrackAnalysis(
            status = TrackAnalysis.STATUS_READY,
            trackId = id,
            duration = duration,
            bpm = bpm,
            beatInterval = beat,
            beatConfidence = 0.9,
            downbeats = downbeats,
            phraseBoundaries = downbeats.filterIndexed { index, _ -> index % 8 == 0 },
            firstBeat = 0.5,
            key = key,
            keyConfidence = 0.9,
            audibleStartTime = 0.5,
            contentEndTime = duration - 2,
            mixInTime = downbeats[4],
            mixInCandidates = mixInCandidates,
            energyCurve = energy,
            vocalProbability = vocal,
        )
    }

    /** A local plan to restyle, ending at [transitionEnd] of a 200 s track. */
    private fun basePlan(
        style: TransitionStyle = TransitionStyle.EQUAL_POWER,
        transitionEnd: Double = 190.0,
        fadeSeconds: Double = 6.0,
        incomingPlaybackRate: Double = 1.0,
        outgoingPlaybackRate: Double = 1.0,
        phaseLock: Boolean = false,
        beatSeconds: Double = 0.5,
        blocked: Boolean = false,
    ): TransitionPlan = TransitionPlan(
        markerVisible = true,
        blocked = blocked,
        transitionStart = transitionEnd - fadeSeconds,
        transitionEnd = transitionEnd,
        fadeSeconds = fadeSeconds,
        transitionStyle = style,
        incomingPlaybackRate = incomingPlaybackRate,
        outgoingPlaybackRate = outgoingPlaybackRate,
        beatSeconds = beatSeconds,
        bassSwapFraction = 0.7,
    )

    private fun apply(
        base: TransitionPlan,
        directive: AiDjDirective,
        outgoing: TrackAnalysis = track("out"),
        incoming: TrackAnalysis = track("in"),
        durationSeconds: Double = 200.0,
    ): AiDjApplication = applyAiDirective(
        base = base,
        directive = directive,
        outgoing = outgoing,
        incoming = incoming,
        currentTime = 10.0,
        durationSeconds = durationSeconds,
    )

    private fun directive(style: AiDjStyle, durationMs: Long = 8_000, tempoAdjustPct: Double? = null) =
        AiDjDirective(style = style, durationMs = durationMs, tempoAdjustPct = tempoAdjustPct)

    // ------------------------------------------------------------------
    // Parser
    // ------------------------------------------------------------------

    @Test
    fun parserAcceptsOneValidAnswerPerStyle() {
        val cases = mapOf(
            AiDjStyle.BLEND to """{"style":"blend","durationMs":8000}""",
            AiDjStyle.BEATMATCH_BLEND to """{"style":"beatmatch_blend","durationMs":8000,"tempoAdjustPct":5}""",
            AiDjStyle.CUT to """{"style":"cut","durationMs":0}""",
            AiDjStyle.ECHO_OUT to """{"style":"echo_out","durationMs":6000}""",
            AiDjStyle.FILTER_SWEEP to """{"style":"filter_sweep","durationMs":6000}""",
            AiDjStyle.BASS_SWAP to """{"style":"bass_swap","durationMs":8000}""",
            AiDjStyle.DROP_SWAP to """{"style":"drop_swap","durationMs":0}""",
        )
        assertEquals(AiDjStyle.entries.toSet(), cases.keys, "one valid case per style")
        for ((style, payload) in cases) {
            val parsed = AiDjContract.parseResponse(payload)
            assertEquals(style, parsed?.style, "payload: $payload")
        }
        val beatmatch = AiDjContract.parseResponse(cases.getValue(AiDjStyle.BEATMATCH_BLEND))
        assertEquals(8_000L, beatmatch?.durationMs)
        assertEquals(5.0, beatmatch?.tempoAdjustPct)
    }

    @Test
    fun parserRefusesUnknownStyleAndMalformedJson() {
        assertNull(AiDjContract.parseResponse("""{"style":"fade_gap","durationMs":8000}"""))
        assertNull(AiDjContract.parseResponse("""{"style":"blend","durationMs":"""))
        assertNull(AiDjContract.parseResponse("no json at all"))
        assertNull(AiDjContract.parseResponse(""))
        assertNull(AiDjContract.parseResponse("""{"durationMs":8000}"""))
    }

    @Test
    fun parserToleratesProseAndCodeFencesAroundTheJson() {
        val fenced = """
            Here is my choice:
            ```json
            {"style":"blend","durationMs":9000,"reason":"calm pair"}
            ```
        """.trimIndent()
        val parsed = AiDjContract.parseResponse(fenced)
        assertEquals(AiDjStyle.BLEND, parsed?.style)
        assertEquals(9_000L, parsed?.durationMs)
        assertEquals("calm pair", parsed?.reason)
    }

    @Test
    fun parserRequiresDurationOnlyForOverlapStyles() {
        assertNull(AiDjContract.parseResponse("""{"style":"blend"}"""))
        val cut = AiDjContract.parseResponse("""{"style":"cut"}""")
        assertEquals(AiDjStyle.CUT, cut?.style)
        assertEquals(0L, cut?.durationMs)
        val dropSwap = AiDjContract.parseResponse("""{"style":"drop_swap"}""")
        assertEquals(0L, dropSwap?.durationMs)
    }

    @Test
    fun parserRefusesOutOfRangeNumbers() {
        assertNull(AiDjContract.parseResponse("""{"style":"blend","durationMs":30001}"""))
        assertNull(AiDjContract.parseResponse("""{"style":"blend","durationMs":-1}"""))
        assertNull(AiDjContract.parseResponse("""{"style":"blend","durationMs":8000,"tempoAdjustPct":11}"""))
        assertNull(AiDjContract.parseResponse("""{"style":"blend","durationMs":8000,"tempoAdjustPct":-1}"""))
        // The rails themselves are in range.
        assertEquals(
            30_000L,
            AiDjContract.parseResponse("""{"style":"blend","durationMs":30000,"tempoAdjustPct":10}""")?.durationMs,
        )
    }

    // ------------------------------------------------------------------
    // Pair key
    // ------------------------------------------------------------------

    @Test
    fun pairKeyIsOrderedAndPairSpecific() {
        assertEquals(AiDjContract.pairKey("a", "b"), AiDjContract.pairKey("a", "b"))
        assertNotEquals(AiDjContract.pairKey("a", "b"), AiDjContract.pairKey("b", "a"))
        assertNotEquals(AiDjContract.pairKey("a", "b"), AiDjContract.pairKey("a", "c"))
        assertNotEquals(AiDjContract.pairKey("ab", "c"), AiDjContract.pairKey("a", "bc"))
    }

    // ------------------------------------------------------------------
    // Translator
    // ------------------------------------------------------------------

    @Test
    fun blendClampsAnOverLongRequestAndZeroesTheRates() {
        val base = basePlan(
            style = TransitionStyle.DJ_BLEND,
            incomingPlaybackRate = 1.08,
            outgoingPlaybackRate = 1.04,
        )
        val result = apply(base, directive(AiDjStyle.BLEND, durationMs = 60_000))
        assertEquals(AiDjStyle.BLEND, result.appliedStyle)
        assertEquals(12.0, result.plan.fadeSeconds, 1e-9)
        assertEquals(TransitionStyle.EQUAL_POWER, result.plan.transitionStyle)
        assertEquals(1.0, result.plan.incomingPlaybackRate)
        assertEquals(1.0, result.plan.outgoingPlaybackRate)
        assertEquals(base.transitionEnd - 12.0, result.plan.transitionStart, 1e-9)
    }

    @Test
    fun blendOnAnAmbientBaseKeepsTheAmbientShapeAndCeiling() {
        val base = basePlan(style = TransitionStyle.AMBIENT)
        val result = apply(base, directive(AiDjStyle.BLEND, durationMs = 30_000))
        assertEquals(AiDjStyle.BLEND, result.appliedStyle)
        assertEquals(TransitionStyle.AMBIENT, result.plan.transitionStyle)
        assertEquals(16.0, result.plan.fadeSeconds, 1e-9)
    }

    @Test
    fun beatmatchBlendRefusesABaseWithNoBeatEvidence() {
        val base = basePlan(style = TransitionStyle.EQUAL_POWER)
        val result = apply(base, directive(AiDjStyle.BEATMATCH_BLEND))
        assertNull(result.appliedStyle)
        assertEquals(base, result.plan)
    }

    @Test
    fun beatmatchBlendCapsBothRatesAtTheDirectiveTempo() {
        val base = basePlan(
            style = TransitionStyle.DJ_BLEND,
            incomingPlaybackRate = 1.10,
            outgoingPlaybackRate = 1.08,
        )
        val result = apply(base, directive(AiDjStyle.BEATMATCH_BLEND, tempoAdjustPct = 5.0))
        assertEquals(AiDjStyle.BEATMATCH_BLEND, result.appliedStyle)
        assertEquals(TransitionStyle.DJ_BLEND, result.plan.transitionStyle)
        assertEquals(1.05, result.plan.incomingPlaybackRate, 1e-9)
        assertEquals(1.05, result.plan.outgoingPlaybackRate, 1e-9)
        // The 8 s request is already a whole number of 0.5 s beats.
        assertEquals(8.0, result.plan.fadeSeconds, 1e-9)
    }

    @Test
    fun cutIsANearInstantHandoff() {
        val base = basePlan(style = TransitionStyle.DJ_BLEND, incomingPlaybackRate = 1.06)
        val result = apply(base, directive(AiDjStyle.CUT, durationMs = 0))
        assertEquals(AiDjStyle.CUT, result.appliedStyle)
        assertEquals(0.15, result.plan.fadeSeconds, 1e-9)
        assertEquals(TransitionStyle.EQUAL_POWER, result.plan.transitionStyle)
        assertEquals(1.0, result.plan.incomingPlaybackRate)
    }

    @Test
    fun echoOutNeedsTailRoomAndThenEchoesOnTheBeat() {
        val base = basePlan()
        val cramped = apply(base, directive(AiDjStyle.ECHO_OUT), durationSeconds = 191.0)
        assertNull(cramped.appliedStyle)
        assertEquals(base, cramped.plan)

        val roomy = apply(base, directive(AiDjStyle.ECHO_OUT))
        assertEquals(AiDjStyle.ECHO_OUT, roomy.appliedStyle)
        assertEquals(TransitionStyle.DJ_FILTER, roomy.plan.transitionStyle)
        assertEquals(FilterTransitionVariant.ECHO_RIDE, roomy.plan.filterVariant)
        assertEquals(0.5, roomy.plan.echoSeconds, 1e-9, "one beat of the outgoing grid")
    }

    @Test
    fun filterSweepSetsTheSweepVariantAtFullTravel() {
        val result = apply(basePlan(), directive(AiDjStyle.FILTER_SWEEP))
        assertEquals(AiDjStyle.FILTER_SWEEP, result.appliedStyle)
        assertEquals(TransitionStyle.DJ_FILTER, result.plan.transitionStyle)
        assertEquals(FilterTransitionVariant.SWEEP, result.plan.filterVariant)
        assertEquals(1.0, result.plan.filterSweep, 1e-9)
    }

    @Test
    fun bassSwapTurnsAnEqualPowerBaseIntoABlendWithTheSwap() {
        val base = basePlan(style = TransitionStyle.EQUAL_POWER)
        val result = apply(base, directive(AiDjStyle.BASS_SWAP))
        assertEquals(AiDjStyle.BASS_SWAP, result.appliedStyle)
        assertEquals(TransitionStyle.DJ_BLEND, result.plan.transitionStyle)
        assertTrue(result.plan.bassSwap)
        assertEquals(base.bassSwapFraction, result.plan.bassSwapFraction, 1e-9)
    }

    @Test
    fun dropSwapCuesStraightOntoTheDropAndRefusesWithoutOne() {
        val withDrop = track(
            "in",
            mixInCandidates = listOf(MixCandidate(42.0, 0.9, "main_drop")),
        )
        val result = apply(basePlan(), directive(AiDjStyle.DROP_SWAP, durationMs = 0), incoming = withDrop)
        assertEquals(AiDjStyle.DROP_SWAP, result.appliedStyle)
        assertEquals(42.0, result.plan.incomingCueTime, 1e-9)
        assertEquals(42.0, result.plan.incomingHandoffTime, 1e-9)
        assertEquals(0.15, result.plan.fadeSeconds, 1e-9)

        val without = apply(basePlan(), directive(AiDjStyle.DROP_SWAP, durationMs = 0))
        assertNull(without.appliedStyle)
    }

    @Test
    fun gaplessAndBlockedBasesRefuseEveryStyle() {
        val incomingWithDrop = track(
            "in",
            mixInCandidates = listOf(MixCandidate(42.0, 0.9, "main_drop")),
        )
        for (style in AiDjStyle.entries) {
            val gapless = apply(
                basePlan(style = TransitionStyle.GAPLESS, incomingPlaybackRate = 1.05),
                directive(style),
                incoming = incomingWithDrop,
            )
            assertNull(gapless.appliedStyle, "gapless must refuse $style")
            val blockedPlan = apply(
                basePlan(blocked = true, incomingPlaybackRate = 1.05),
                directive(style),
                incoming = incomingWithDrop,
            )
            assertNull(blockedPlan.appliedStyle, "a blocked plan must refuse $style")
        }
    }

    // ------------------------------------------------------------------
    // Palette completeness: every style the model may pick can execute.
    // ------------------------------------------------------------------

    @Test
    fun everyStyleHasAnExecutorPath() {
        val incomingWithDrop = track(
            "in",
            mixInCandidates = listOf(MixCandidate(42.0, 0.9, "main_drop")),
        )
        for (style in AiDjStyle.entries) {
            val base = when (style) {
                // A beat-match needs a beat-capable base to restyle.
                AiDjStyle.BEATMATCH_BLEND ->
                    basePlan(style = TransitionStyle.DJ_BLEND, incomingPlaybackRate = 1.05)
                else -> basePlan()
            }
            val result = apply(base, directive(style), incoming = incomingWithDrop)
            assertEquals(style, result.appliedStyle, "$style has no executor path")
        }
    }

    // ------------------------------------------------------------------
    // Prompt summary: only real facts, in the policy's own terms.
    // ------------------------------------------------------------------

    @Test
    fun pairSummaryReportsTheMeasuredFacts() {
        val outgoing = track("out", bpm = 120.0, key = "C major")
        val incoming = track(
            "in",
            bpm = 126.0,
            key = "G major",
            mixInCandidates = listOf(MixCandidate(42.0, 0.9, "main_drop")),
        )
        val summary = AiDjPrompt.pairSummary(
            outgoing = outgoing,
            incoming = incoming,
            outgoingInfo = TransitionTrackInfo("out", 200_000, title = "First Song", artist = "Artist One"),
            incomingInfo = TransitionTrackInfo("in", 200_000, title = "Second Song", artist = "Artist Two"),
        )
        assertTrue(summary.contains("First Song"), summary)
        assertTrue(summary.contains("Second Song"), summary)
        assertTrue(summary.contains("120"), summary)
        assertTrue(summary.contains("126"), summary)
        assertTrue(summary.contains("C major"), summary)
        assertTrue(summary.contains("main_drop"), summary)
        assertTrue(AiDjPrompt.systemPrompt().contains("beatmatch_blend"))
        assertTrue(AiDjPrompt.systemPrompt().contains("drop_swap"))
    }
}
