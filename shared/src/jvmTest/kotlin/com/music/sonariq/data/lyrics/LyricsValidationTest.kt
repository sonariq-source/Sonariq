package com.music.sonariq.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * [LyricsValidation]: the classification of a lyrics result, and the one
 * rejection it drives — word timings a track's own duration proves
 * belong to a different recording are stripped before they can be
 * shown, while the song's text stays, honestly line-timed.
 *
 * The track in most of these is three minutes long; the spans are
 * chosen against [LyricsLookupPolicy]'s fit tolerances (10s of
 * overshoot, 60s of trailing silence), not near their edges.
 */
class LyricsValidationTest {

    private val durationMs = 180_000L

    private fun word(text: String, startMs: Long, endMs: Long) =
        LyricWord(startMs = startMs, endMs = endMs, text = text)

    /** A word-timed song sung from 10s to [lastEndMs], in two lines. */
    private fun wordSong(
        lastEndMs: Long,
        aiMeasured: Boolean = false,
        estimated: Boolean = false,
        transcribed: Boolean = false,
    ): List<LyricLine> = listOf(
        LyricLine(
            timeMs = 10_000,
            text = "first line here",
            words = listOf(
                word("first", 10_000, 10_800),
                word("line", 10_900, 11_500),
                word("here", 11_600, 12_400),
            ),
            wordsAiMeasured = aiMeasured,
            wordsEstimated = estimated,
            wordsAiTranscribed = transcribed,
        ),
        LyricLine(
            timeMs = 170_000,
            text = "final line",
            words = listOf(
                word("final", 170_000, 171_000),
                word("line", 171_100, lastEndMs),
            ),
            wordsAiMeasured = aiMeasured,
            wordsEstimated = estimated,
            wordsAiTranscribed = transcribed,
        ),
    )

    private fun resultOf(lines: List<LyricLine>): LyricsRepository.Result =
        resultOf(lines, LyricsSource.LRCLIB)

    private fun resultOf(
        lines: List<LyricLine>,
        source: LyricsSource,
    ): LyricsRepository.Result =
        LyricsRepository.Result(source, lines, lines.lyricTiming())

    @Test
    fun correctWordSyncedLyricsAreVerified() {
        val result = resultOf(wordSong(lastEndMs = 175_000))
        assertEquals(
            LyricsVerdict.VERIFIED_WORD_SYNC,
            LyricsValidation.classify(result, durationMs),
        )
        // And a verified result is never altered by the rejection pass.
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(durationMs))
        }
    }

    @Test
    fun wordTimingsFromALongerRecordingAreUnverifiedAndStripped() {
        // The span runs 20s past the end of the track being played:
        // these timings were measured against a longer edit.
        val result = resultOf(wordSong(lastEndMs = 200_000))
        assertEquals(
            LyricsVerdict.UNVERIFIED,
            LyricsValidation.classify(result, durationMs),
        )
        val judged = with(LyricsValidation) {
            result.withoutUnfitWordTimings(durationMs)
        }
        // The words of the song stay; the other recording's timings go.
        assertEquals(listOf("first line here", "final line"), judged.lines.map { it.text })
        assertTrue(judged.lines.all { it.words.isEmpty() })
        assertEquals(LyricTiming.LINE_SYNCED, judged.timing)
    }

    @Test
    fun ttmlWordTimingsAreVerifiedBySourceDespiteOvershootingSpan() {
        // The same longer-recording span that condemns an LRCLIB result
        // above: from a TTML source the document has passed the
        // pipeline's identity gates, so its timings are that recording's
        // own and play raw — verified by source, fit notwithstanding.
        val result = resultOf(wordSong(lastEndMs = 200_000), LyricsSource.BETTER_LYRICS)
        assertEquals(LyricTiming.WORD_SYNCED, result.timing)
        assertEquals(
            LyricsVerdict.VERIFIED_WORD_SYNC,
            LyricsValidation.classify(result, durationMs),
        )
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(durationMs))
        }
        assertTrue(result.lines.all { it.words.isNotEmpty() })
    }

    @Test
    fun ttmlWordTimingsAreVerifiedBySourceDespiteShortSpan() {
        // The shorter-recording shape: the singing ends at 100s of a
        // 180s track, far past the trailing-silence tolerance. A second
        // TTML source, so the trust is in the format, not one provider.
        val lines = listOf(
            LyricLine(
                timeMs = 10_000,
                text = "first line here",
                words = listOf(
                    word("first", 10_000, 10_800),
                    word("line", 10_900, 11_500),
                    word("here", 11_600, 12_400),
                ),
            ),
            LyricLine(
                timeMs = 90_000,
                text = "final line",
                words = listOf(
                    word("final", 90_000, 91_000),
                    word("line", 91_100, 100_000),
                ),
            ),
        )
        val result = resultOf(lines, LyricsSource.LRC_RED)
        assertEquals(LyricTiming.WORD_SYNCED, result.timing)
        assertEquals(
            LyricsVerdict.VERIFIED_WORD_SYNC,
            LyricsValidation.classify(result, durationMs),
        )
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(durationMs))
        }
        assertTrue(result.lines.all { it.words.isNotEmpty() })
    }

    @Test
    fun nonTtmlWordTimingsFromALongerRecordingAreStillStripped() {
        // Kugou is word-synced but not a TTML source: the fit verdict
        // still condemns its timings, exactly as for LRCLIB.
        val result = resultOf(wordSong(lastEndMs = 200_000), LyricsSource.KUGOU)
        assertEquals(
            LyricsVerdict.UNVERIFIED,
            LyricsValidation.classify(result, durationMs),
        )
        val judged = with(LyricsValidation) {
            result.withoutUnfitWordTimings(durationMs)
        }
        assertTrue(judged.lines.all { it.words.isEmpty() })
        assertEquals(LyricTiming.LINE_SYNCED, judged.timing)
    }

    @Test
    fun aTtmlPlaceholderOnlyResultIsStillNoLyrics() {
        // Source trust never rescues a placeholder: the check runs
        // before any timing or source question is asked.
        val result = resultOf(
            listOf(LyricLine(timeMs = 0, text = "纯音乐，请欣赏")),
            LyricsSource.BETTER_LYRICS,
        )
        assertEquals(
            LyricsVerdict.NO_LYRICS,
            LyricsValidation.classify(result, durationMs),
        )
    }

    @Test
    fun aiMeasuredTimingsThatFitAreAiMeasured() {
        val result = resultOf(wordSong(lastEndMs = 175_000, aiMeasured = true))
        assertEquals(LyricTiming.WORD_SYNCED_AI_MEASURED, result.timing)
        assertEquals(
            LyricsVerdict.AI_MEASURED,
            LyricsValidation.classify(result, durationMs),
        )
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(durationMs))
        }
    }

    @Test
    fun aiMeasuredTimingsThatCannotFitAreUnverified() {
        // The aligner measured against *an* audio; if that audio was a
        // different edit, the fit verdict is what catches it.
        val result = resultOf(wordSong(lastEndMs = 240_000, aiMeasured = true))
        assertEquals(
            LyricsVerdict.UNVERIFIED,
            LyricsValidation.classify(result, durationMs),
        )
        val judged = with(LyricsValidation) {
            result.withoutUnfitWordTimings(durationMs)
        }
        assertTrue(judged.lines.all { it.words.isEmpty() })
    }

    @Test
    fun estimatedTimingsAreNeverVerified() {
        val result = resultOf(wordSong(lastEndMs = 175_000, estimated = true))
        assertEquals(LyricTiming.WORD_SYNCED_ESTIMATED, result.timing)
        assertEquals(
            LyricsVerdict.UNVERIFIED,
            LyricsValidation.classify(result, durationMs),
        )
    }

    @Test
    fun lineSyncedLyricsClassifyAsLineSynced() {
        val lines = listOf(
            LyricLine(timeMs = 10_000, text = "first line here"),
            LyricLine(timeMs = 170_000, text = "final line", sungUntilMs = 175_000),
        )
        val result = resultOf(lines)
        assertEquals(LyricTiming.LINE_SYNCED, result.timing)
        assertEquals(
            LyricsVerdict.LINE_SYNCED,
            LyricsValidation.classify(result, durationMs),
        )
    }

    @Test
    fun lineTimingsFromAShorterRecordingAreUnverifiedButKept() {
        // The stated end leaves 80s of track after the singing stops:
        // a shorter edit's stamps. The verdict is unverified — and the
        // rejection pass leaves the result alone, because it rejects
        // word timings, not text.
        val lines = listOf(
            LyricLine(timeMs = 10_000, text = "first line here"),
            LyricLine(timeMs = 90_000, text = "final line", sungUntilMs = 100_000),
        )
        val result = resultOf(lines)
        assertEquals(
            LyricsVerdict.UNVERIFIED,
            LyricsValidation.classify(result, durationMs),
        )
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(durationMs))
        }
    }

    @Test
    fun plainTextIsAVerifiedProviderResult() {
        val lines = listOf(
            LyricLine(timeMs = 0, text = "first line here"),
            LyricLine(timeMs = 0, text = "final line"),
        )
        val result = resultOf(lines)
        assertEquals(LyricTiming.PLAIN, result.timing)
        assertEquals(
            LyricsVerdict.VERIFIED_PROVIDER,
            LyricsValidation.classify(result, durationMs),
        )
    }

    @Test
    fun noResultIsNoLyrics() {
        assertEquals(
            LyricsVerdict.NO_LYRICS,
            LyricsValidation.classify(null, durationMs),
        )
    }

    @Test
    fun aPlaceholderOnlyResultIsNoLyrics() {
        // The instrumental card a source answers with when it has no
        // words for a track: one marker line and nothing else. Whatever
        // its timestamp or timing class says, it is a miss, judged
        // before any timing question is asked.
        val result = resultOf(
            listOf(LyricLine(timeMs = 0, text = "纯音乐，请欣赏")),
        )
        assertEquals(
            LyricsVerdict.NO_LYRICS,
            LyricsValidation.classify(result, durationMs),
        )
    }

    @Test
    fun transcribedTimingsThatFitAreAiTranscribed() {
        val result = resultOf(wordSong(lastEndMs = 175_000, transcribed = true))
        assertEquals(LyricTiming.WORD_SYNCED_AI_TRANSCRIBED, result.timing)
        assertEquals(
            LyricsVerdict.AI_TRANSCRIBED,
            LyricsValidation.classify(result, durationMs),
        )
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(durationMs))
        }
    }

    @Test
    fun transcribedTimingsThatCannotFitAreUnverifiedAndStripped() {
        // A hearing of a longer edit, judged by the playing track's own
        // length like every other word timing — and stripped, since its
        // words would otherwise be shown as timed to this recording.
        val result = resultOf(wordSong(lastEndMs = 240_000, transcribed = true))
        assertEquals(
            LyricsVerdict.UNVERIFIED,
            LyricsValidation.classify(result, durationMs),
        )
        val judged = with(LyricsValidation) {
            result.withoutUnfitWordTimings(durationMs)
        }
        assertTrue(judged.lines.all { it.words.isEmpty() })
        assertEquals(LyricTiming.LINE_SYNCED, judged.timing)
    }

    @Test
    fun anUnknownDurationCondemnsNothing() {
        // Without the track's length there is no evidence either way:
        // the same span that fails at 180s is unjudged at 0, and the
        // rejection pass leaves the result exactly as it was.
        val result = resultOf(wordSong(lastEndMs = 200_000))
        assertEquals(
            LyricsVerdict.VERIFIED_WORD_SYNC,
            LyricsValidation.classify(result, 0L),
        )
        with(LyricsValidation) {
            assertSame(result, result.withoutUnfitWordTimings(0L))
        }
    }
}
