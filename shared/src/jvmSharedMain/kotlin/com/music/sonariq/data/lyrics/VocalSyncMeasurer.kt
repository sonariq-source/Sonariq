package com.music.sonariq.data.lyrics

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Measures one constant by which a track's lyric stamps sit off its own
 * audio, on-device and without any key: the envelope correlation behind
 * the vocal auto offset.
 *
 * The AI measurement ([AiLyricAligner.measureUniformOffset]) reads the
 * offset off transcribed words — the sharpest evidence there is — but
 * it needs the build-time transcription key, and a build without one
 * (a fork, a beta) can never run it. This measurer works from what the
 * track analysis already computed for Automix: the Phase 1 DSP
 * vocal-activity curve over the whole track
 * ([com.music.sonariq.playback.smart.TrackAnalysis.vocalEnvelope]).
 * No audio is decoded here, nothing is fetched, and no timing is
 * created per word — the output is one constant for the whole file,
 * stored through the same [LyricsAutoOffset] record as the AI verdict,
 * tagged [AutoOffsetSource.VOCAL] so the sharper measurement wins
 * wherever both exist.
 *
 * ## How
 *
 * Two envelopes on one 50 ms grid:
 *
 *  - *Expected*, from the lyrics: a cell is sung where a word span (or,
 *    for line-only lyrics, the line's span) covers it, silent in the
 *    gaps and interludes between.
 *  - *Actual*, from the analysis: the vocal-activity curve resampled
 *    onto the same grid.
 *
 * The shift the lyrics need is the one that best aligns the two, found
 * by normalised cross-correlation over ±[MAX_SHIFT_MS]. The sign is
 * the offset pipeline's own (see [LyricsAutoOffset]): the returned
 * offset is positive when the singing is heard *later* than the stamps
 * claim, so adding it to the resolved offset — which delays display by
 * that much — lands the words on the vocal. A word stamped at 10 s and
 * sung at 10.8 s measures +800 here, exactly as the AI measurement's
 * heard-minus-stamp delta does.
 *
 * ## Honesty gates
 *
 * A correlation always has a best shift; most of this file is deciding
 * whether the best shift means anything. The verdict is
 * [Verdict.NOT_MEASURED] — and nothing is applied — unless all of:
 *
 *  - the lyrics carry enough singing to correlate (at least
 *    [MIN_LEAD_LINES] sung lines and [MIN_SUNG_MS] of sung span);
 *  - the audio curve carries real vocal evidence: enough samples, a
 *    plausible share of them vocal-active (an instrumental's flat,
 *    near-silent curve fails here, as does a curve that claims singing
 *    everywhere), and enough variance to have a shape at all;
 *  - the best correlation clears [MIN_PEAK_CORRELATION] and beats the
 *    best *other* peak — outside a ±[SECOND_PEAK_EXCLUSION_MS] window
 *    around it — by [MIN_PEAK_MARGIN]. A song whose envelope repeats
 *    (the same chorus, the same phrase) offers several shifts that fit
 *    almost equally; where none of them wins clearly, no single shift
 *    is honest.
 *
 * The precision claim is bounded by the evidence: the analysis curve
 * holds at most a few hundred samples over a whole track, so on real
 * music this is a few-hundred-milliseconds instrument, not a
 * sample-accurate one. The search refines its peak by parabolic
 * interpolation and reports to 10 ms, but a verdict is only ever as
 * good as the envelope it read — which is why the AI measurement,
 * where a build can run it, still outranks this one.
 */
object VocalSyncMeasurer {

    /** What [measure] concluded about one set of lines. */
    enum class Verdict {
        /** A shift was measured and passed every gate; apply [Measurement.offsetMs]. */
        MEASURED,

        /** The evidence was too thin or too ambiguous; apply nothing. */
        NOT_MEASURED,
    }

    /** The report of one [measure] run. */
    data class Measurement(
        val verdict: Verdict,
        /** The measured offset in milliseconds; meaningful only for [Verdict.MEASURED]. */
        val offsetMs: Int,
        /** The winning normalised correlation, 0..1 in practice; 0 when never computed. */
        val peakCorrelation: Double,
        /** The winner's margin over the best other peak; 0 when never computed. */
        val peakMargin: Double,
    )

    /** The grid both envelopes are built on. */
    const val STEP_MS = 50

    /** How far either way a uniform offset is looked for. */
    const val MAX_SHIFT_MS = 3_000

    /** Fewest sung lead lines worth correlating. Fewer is an anecdote. */
    const val MIN_LEAD_LINES = 6

    /** Least total sung span worth correlating. */
    const val MIN_SUNG_MS = 15_000

    /** Fewest analysis samples that count as a curve at all. */
    const val MIN_CURVE_SAMPLES = 20

    /** A curve value at or above this counts as vocal-active for the shape gates. */
    const val VOCAL_ACTIVE = 0.5

    /** The least share of the track that may read as singing. Below it: an instrumental. */
    const val MIN_ACTIVE_FRACTION = 0.03

    /** The most of the track that may read as singing. Above it the curve has no shape. */
    const val MAX_ACTIVE_FRACTION = 0.92

    /** Least envelope variance (standard deviation) that counts as a shape. */
    const val MIN_ENVELOPE_STD = 0.04

    /** The least winning correlation that means anything. */
    const val MIN_PEAK_CORRELATION = 0.30

    /** The least the winner must beat the best other peak by. */
    const val MIN_PEAK_MARGIN = 0.04

    /**
     * Peaks this close to the winner are the same peak, not rivals. The
     * envelopes are smoothed shapes on a coarse curve, so one true
     * alignment is a broad hill a second or more wide; only a peak
     * beyond that hill can be a genuinely different alignment.
     */
    const val SECOND_PEAK_EXCLUSION_MS = 1_000

    /** A line with no stated end and no successor is sung for this long, for envelope purposes. */
    private const val FALLBACK_LINE_SPAN_MS = 2_000L

    /** Longest track the grid is built for; a longer input is measured over its head. */
    private const val MAX_GRID_MS = 20 * 60_000L

    private val NOT_MEASURED = Measurement(Verdict.NOT_MEASURED, 0, 0.0, 0.0)

    /**
     * Measures [lines] against the vocal curve ([curveValues] sampled
     * at [curveTimesMs], the analysis energy curve's times). All times
     * in milliseconds; [durationMs] is the track's own duration where
     * known, and is otherwise derived from the lines and the curve.
     */
    fun measure(
        lines: List<LyricLine>,
        curveTimesMs: List<Long>,
        curveValues: List<Double>,
        durationMs: Long,
    ): Measurement {
        // -- The lyric side: enough singing to have a shape. -----------
        val spans = sungSpans(lines)
        val leadLines = spans.leadLineCount
        if (leadLines < MIN_LEAD_LINES) return NOT_MEASURED

        val lastLineEnd = spans.spans.maxOfOrNull { it.endMs } ?: 0L
        val lastCurveTime = curveTimesMs.maxOrNull() ?: 0L
        val horizon = maxOf(durationMs, lastLineEnd, lastCurveTime)
            .coerceIn(1L, MAX_GRID_MS)
        val cells = (horizon / STEP_MS).toInt() + 1

        val lyric = FloatArray(cells)
        var sungCells = 0
        for (span in spans.spans) {
            val from = (span.startMs / STEP_MS).toInt().coerceIn(0, cells - 1)
            val to = ((span.endMs + STEP_MS - 1) / STEP_MS).toInt().coerceIn(from, cells)
            for (cell in from until to) {
                if (lyric[cell] == 0f) sungCells++
                lyric[cell] = 1f
            }
        }
        if (sungCells * STEP_MS < MIN_SUNG_MS) return NOT_MEASURED

        // -- The audio side: a real vocal curve, with a shape. ---------
        if (curveValues.size < MIN_CURVE_SAMPLES ||
            curveValues.size != curveTimesMs.size
        ) {
            return NOT_MEASURED
        }
        val audio = resample(curveTimesMs, curveValues, cells)
        var activeCells = 0
        var sum = 0.0
        var sumSq = 0.0
        for (value in audio) {
            if (value >= VOCAL_ACTIVE) activeCells++
            sum += value
            sumSq += value * value
        }
        val mean = sum / cells
        val std = sqrt((sumSq / cells - mean * mean).coerceAtLeast(0.0))
        val activeFraction = activeCells.toDouble() / cells
        if (activeFraction < MIN_ACTIVE_FRACTION ||
            activeFraction > MAX_ACTIVE_FRACTION ||
            std < MIN_ENVELOPE_STD
        ) {
            return NOT_MEASURED
        }

        // -- Correlate. -------------------------------------------------
        smooth(lyric)
        smooth(audio)
        val maxShiftCells = MAX_SHIFT_MS / STEP_MS
        val correlations = DoubleArray(2 * maxShiftCells + 1)
        for (shiftCells in -maxShiftCells..maxShiftCells) {
            correlations[shiftCells + maxShiftCells] =
                correlation(lyric, audio, shiftCells)
        }
        var bestIndex = 0
        for (index in correlations.indices) {
            if (correlations[index] > correlations[bestIndex]) bestIndex = index
        }
        val peak = correlations[bestIndex]
        val exclusionCells = SECOND_PEAK_EXCLUSION_MS / STEP_MS
        var second = Double.NEGATIVE_INFINITY
        for (index in correlations.indices) {
            if (abs(index - bestIndex) > exclusionCells) {
                second = maxOf(second, correlations[index])
            }
        }
        val margin = if (second == Double.NEGATIVE_INFINITY) peak else peak - second
        if (peak < MIN_PEAK_CORRELATION || margin < MIN_PEAK_MARGIN) {
            return Measurement(Verdict.NOT_MEASURED, 0, peak, margin)
        }

        // Parabolic refinement around the winning cell: the peak of the
        // fitted parabola, in fractions of a cell, clamped to the cell.
        val refinedCells = if (bestIndex in 1 until correlations.lastIndex) {
            val left = correlations[bestIndex - 1]
            val right = correlations[bestIndex + 1]
            val denominator = left - 2 * peak + right
            val delta = if (denominator < -1e-9) {
                (0.5 * (left - right) / denominator).coerceIn(-1.0, 1.0)
            } else {
                0.0
            }
            (bestIndex - maxShiftCells) + delta
        } else {
            (bestIndex - maxShiftCells).toDouble()
        }
        val offsetMs = (refinedCells * STEP_MS / 10.0).roundToInt() * 10
        return Measurement(
            verdict = Verdict.MEASURED,
            offsetMs = offsetMs.coerceIn(-MAX_SHIFT_MS, MAX_SHIFT_MS),
            peakCorrelation = peak,
            peakMargin = margin,
        )
    }

    /** One sung stretch of the track, for the expected envelope. */
    private data class Span(val startMs: Long, val endMs: Long)

    private class SungSpans(val spans: List<Span>, val leadLineCount: Int)

    /**
     * The stretches the lyrics claim are sung: word spans where the
     * lines carry words (their own measured or provided timings say
     * where the singing actually sits inside the line), the line's own
     * span otherwise — its stated end, or the next sung line's start,
     * or [FALLBACK_LINE_SPAN_MS] for a last line that states neither.
     * Background lines count as singing too; they are part of what is
     * heard. Blank lines are not singing, whatever their stamps say.
     */
    private fun sungSpans(lines: List<LyricLine>): SungSpans {
        val flat = ArrayList<LyricLine>()
        fun add(line: LyricLine) {
            flat += line
            line.background?.let { add(it) }
        }
        lines.forEach { add(it) }
        val sung = flat.filter { it.text.isNotBlank() }
        // The next lead line's start is a line's fallback end. Lead
        // lines only: a background line answers at the same moment as
        // its lead, so asking the flattened list would end the lead's
        // span where it begins.
        val leadStarts = lines.filter { it.text.isNotBlank() }.map { it.timeMs }.sorted()
        val spans = ArrayList<Span>(sung.size)
        for (line in sung) {
            val words = line.words.filter { it.endMs > it.startMs }
            if (words.isNotEmpty()) {
                for (word in words) spans += Span(word.startMs, word.endMs)
            } else {
                val end = line.sungUntilMs
                    ?: leadStarts.firstOrNull { it > line.timeMs }
                    ?: (line.timeMs + FALLBACK_LINE_SPAN_MS)
                if (end > line.timeMs) spans += Span(line.timeMs, end)
            }
        }
        return SungSpans(spans, lines.count { it.text.isNotBlank() })
    }

    /**
     * The curve, linearly interpolated onto the grid. Outside the
     * curve's own range the edge value holds: the analysis covers the
     * track, so an edge is a boundary condition, not missing data.
     */
    private fun resample(
        timesMs: List<Long>,
        values: List<Double>,
        cells: Int,
    ): FloatArray {
        val out = FloatArray(cells)
        var cursor = 0
        for (cell in 0 until cells) {
            val t = cell.toLong() * STEP_MS
            while (cursor + 1 < timesMs.size && timesMs[cursor + 1] <= t) cursor++
            val t0 = timesMs[cursor]
            val v0 = values[cursor]
            out[cell] = if (cursor + 1 >= timesMs.size || t <= t0) {
                v0.toFloat()
            } else {
                val t1 = timesMs[cursor + 1]
                val v1 = values[cursor + 1]
                val fraction = if (t1 > t0) (t - t0).toDouble() / (t1 - t0) else 0.0
                (v0 + (v1 - v0) * fraction).toFloat()
            }
        }
        return out
    }

    /** A short box blur, in place: the audio envelope is smeared by its own frames; the lyric one meets it halfway. */
    private fun smooth(values: FloatArray) {
        val radius = 3
        val copy = values.copyOf()
        for (index in values.indices) {
            var total = 0f
            var count = 0
            for (other in maxOf(0, index - radius)..minOf(values.lastIndex, index + radius)) {
                total += copy[other]
                count++
            }
            values[index] = total / count
        }
    }

    /**
     * Normalised cross-correlation of [lyric] against [audio] delayed
     * by [shiftCells]: the Pearson coefficient over the cells where the
     * delayed audio still overlaps the lyrics. Positive shift = the
     * audio's singing sits later than the stamps — see the class doc
     * for why that is the offset's own sign.
     */
    private fun correlation(lyric: FloatArray, audio: FloatArray, shiftCells: Int): Double {
        val cells = lyric.size
        val from = maxOf(0, -shiftCells)
        val to = minOf(cells, cells - shiftCells)
        val n = to - from
        if (n < cells / 2) return 0.0
        var sumL = 0.0
        var sumA = 0.0
        var sumLL = 0.0
        var sumAA = 0.0
        var sumLA = 0.0
        for (cell in from until to) {
            val l = lyric[cell].toDouble()
            val a = audio[cell + shiftCells].toDouble()
            sumL += l
            sumA += a
            sumLL += l * l
            sumAA += a * a
            sumLA += l * a
        }
        val numerator = n * sumLA - sumL * sumA
        val spreadL = n * sumLL - sumL * sumL
        val spreadA = n * sumAA - sumA * sumA
        if (spreadL <= 1e-9 || spreadA <= 1e-9) return 0.0
        return numerator / sqrt(spreadL * spreadA)
    }
}
