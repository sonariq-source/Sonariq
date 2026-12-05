package com.music.sonariq.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

/**
 * [VocalSyncMeasurer] against synthetic envelopes: lyric lines whose
 * sung spans are known exactly, and a vocal curve built from those
 * same spans delayed by a known amount. The measurer must recover the
 * delay — in the offset pipeline's sign, so a positive delay (singing
 * heard later than the stamps) must come back positive.
 *
 * Two grids stand in for the two ends of the real evidence: the
 * analysis curve's own ~1 s sampling, where recovery within a couple
 * of hundred milliseconds is what the data can honestly offer, and a
 * fine 100 ms sampling, where the same algorithm must land within a
 * few tens.
 */
class VocalSyncMeasurerTest {

    private val durationMs = 240_000L

    /**
     * A song-shaped set of lines: a 16 s intro, then 24 lines of varying
     * length and gaps in blocks of six with varying interludes. Real songs
     * are irregular — a perfectly regular grid would give every line edge
     * the same phase against the analysis grid and the sampling error
     * would never average out, which no real track does.
     */
    private fun songLines(): List<LyricLine> {
        val random = kotlin.random.Random(42)
        val lines = mutableListOf<LyricLine>()
        var cursor = 16_000L
        var n = 0
        while (lines.size < 24) {
            val length = 3_600L + random.nextLong(0, 900)
            lines += LyricLine(cursor, "line ${n++}", sungUntilMs = cursor + length)
            cursor += length
            cursor += if (lines.size % 6 == 0) {
                9_000L + random.nextLong(0, 5_000)
            } else {
                800L + random.nextLong(0, 900)
            }
        }
        return lines
    }

    /** The same song with word timings inside each line: four words per line. */
    private fun wordLines(): List<LyricLine> =
        songLines().map { line ->
            val words = (0 until 4).map { index ->
                val start = line.timeMs + index * 1_000L
                LyricWord(startMs = start, endMs = start + 900, text = "w$index")
            }
            line.copy(words = words)
        }

    /**
     * A vocal curve sampled every [stepMs], modelled on the real analyzer:
     * each sample is the vocal coverage of a 370 ms window CENTRED on the
     * sample time (the native frames are center-stamped), mapped into the
     * probability range with a slow wobble so no stretch is perfectly flat.
     * Point-sampling a binary in/out value instead would quantize every
     * edge to the grid and invent up to half a step of error the real
     * instrument does not have.
     */
    private fun audioCurve(
        spans: List<Pair<Long, Long>>,
        delayMs: Long,
        stepMs: Long = 1_000,
    ): Pair<List<Long>, List<Double>> {
        val halfWindow = 185L
        val times = (0L..durationMs step stepMs).toList()
        val values = times.map { t ->
            var covered = 0L
            for ((start, end) in spans) {
                val overlap = minOf(t + halfWindow, end + delayMs) - maxOf(t - halfWindow, start + delayMs)
                if (overlap > 0) covered += overlap
            }
            val fraction = (covered.toDouble() / (2 * halfWindow)).coerceIn(0.0, 1.0)
            0.06 + 0.82 * fraction + 0.05 * sin(t / 7_000.0) * fraction
        }
        return times to values
    }

    private fun lineSpans(lines: List<LyricLine>): List<Pair<Long, Long>> =
        lines.map { it.timeMs to (it.sungUntilMs ?: it.timeMs) }

    private fun wordSpans(lines: List<LyricLine>): List<Pair<Long, Long>> =
        lines.flatMap { line -> line.words.map { it.startMs to it.endMs } }

    private fun assertRecovers(delayMs: Long, toleranceMs: Long, stepMs: Long = 1_000) {
        val lines = songLines()
        val (times, values) = audioCurve(lineSpans(lines), delayMs, stepMs)
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(
            "delay $delayMs at step $stepMs was not measured",
            VocalSyncMeasurer.Verdict.MEASURED,
            measurement.verdict,
        )
        assertTrue(
            "delay $delayMs recovered as ${measurement.offsetMs} (tolerance $toleranceMs)",
            abs(measurement.offsetMs - delayMs) <= toleranceMs,
        )
    }

    @Test
    fun `recovers a positive delay on the analysis grid`() = assertRecovers(450, 200)

    @Test
    fun `recovers a negative delay on the analysis grid`() = assertRecovers(-300, 200)

    @Test
    fun `recovers zero delay on the analysis grid`() = assertRecovers(0, 150)

    @Test
    fun `recovers a large positive delay`() = assertRecovers(1_800, 250)

    @Test
    fun `recovers a large negative delay near the range edge`() = assertRecovers(-2_600, 250)

    @Test
    fun `recovers a delay precisely on a fine grid`() = assertRecovers(450, 40, stepMs = 100)

    @Test
    fun `recovers a small negative delay on a fine grid`() = assertRecovers(-120, 40, stepMs = 100)

    @Test
    fun `recovers a delay from word spans`() {
        val lines = wordLines()
        val (times, values) = audioCurve(wordSpans(lines), delayMs = 600)
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.MEASURED, measurement.verdict)
        assertTrue(
            "word-span delay recovered as ${measurement.offsetMs}",
            abs(measurement.offsetMs - 600) <= 200,
        )
    }

    @Test
    fun `flat audio is not measured`() {
        val lines = songLines()
        val times = (0L..durationMs step 1_000).toList()
        val values = times.map { 0.12 }
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }

    @Test
    fun `audio that claims singing everywhere is not measured`() {
        val lines = songLines()
        val times = (0L..durationMs step 1_000).toList()
        val values = times.map { 0.9 }
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }

    @Test
    fun `an instrumental curve is not measured`() {
        val lines = songLines()
        val times = (0L..durationMs step 1_000).toList()
        // Near-silent spectral noise, the shape of a track with no voice.
        val values = times.mapIndexed { index, _ -> if (index % 2 == 0) 0.03 else 0.05 }
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }

    @Test
    fun `sparse lyrics are not measured`() {
        val lines = listOf(
            LyricLine(20_000, "one", sungUntilMs = 24_000),
            LyricLine(60_000, "two", sungUntilMs = 64_000),
            LyricLine(120_000, "three", sungUntilMs = 124_000),
        )
        val (times, values) = audioCurve(lineSpans(lines), delayMs = 400)
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }

    @Test
    fun `a perfectly periodic song is ambiguous and not measured`() {
        // The same 1 s phrase every 2 s, edge to edge: shifts a whole
        // period apart fit exactly equally, so no single shift is an
        // honest answer and the margin gate must refuse them all.
        val lines = (0L until durationMs step 2_000).map { t ->
            LyricLine(t, "again", sungUntilMs = t + 1_000)
        }
        val (times, values) = audioCurve(lineSpans(lines), delayMs = 400)
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }

    @Test
    fun `a curve that does not line up with its times is not measured`() {
        val lines = songLines()
        val (times, values) = audioCurve(lineSpans(lines), delayMs = 400)
        val measurement = VocalSyncMeasurer.measure(
            lines,
            times,
            values.dropLast(3),
            durationMs,
        )
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }

    @Test
    fun `a stub of a curve is not measured`() {
        val lines = songLines()
        val times = (0L..9_000L step 1_000).toList()
        val values = times.map { 0.8 }
        val measurement = VocalSyncMeasurer.measure(lines, times, values, durationMs)
        assertEquals(VocalSyncMeasurer.Verdict.NOT_MEASURED, measurement.verdict)
    }
}
