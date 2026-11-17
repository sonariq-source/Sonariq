package com.music.sonariq

import com.music.sonariq.data.lyrics.AutoOffsetSource
import com.music.sonariq.data.lyrics.LyricLine
import com.music.sonariq.data.lyrics.LyricWord
import com.music.sonariq.data.lyrics.LyricsAutoOffset
import com.music.sonariq.data.lyrics.VocalSyncMeasurer
import com.music.sonariq.data.lyrics.lyricsLinesFingerprint
import com.music.sonariq.ui.player.adjustedLyricsPosition
import com.music.sonariq.ui.player.applicableAutoOffsetMs
import com.music.sonariq.ui.player.decodeLyricAutoOffsets
import com.music.sonariq.ui.player.effectiveLyricsShiftMs
import com.music.sonariq.ui.player.encodeLyricAutoOffsets
import com.music.sonariq.ui.player.resolveLyricsOffsetMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAutoOffsetTest {

    private val videoId = "dQw4w9WgXcQ"

    /** Plain line sync, as a measurement is made against it. */
    private val lineSync = listOf(
        LyricLine(10_000, "verse one"),
        LyricLine(20_000, "verse two"),
    )

    private fun record(
        lines: List<LyricLine>,
        offsetMs: Int = 1_500,
    ) = LyricsAutoOffset(offsetMs, lyricsLinesFingerprint(lines))

    // -- Resolution composition ------------------------------------------

    @Test
    fun `the resolution is the applicable auto offset alone`() {
        // Nothing composes over or under the measurement any more: the
        // hand-set layers are gone, so what applies to the lines is
        // exactly what resolution hands the playhead.
        val records = mapOf(videoId to record(lineSync))
        assertEquals(
            1_500,
            resolveLyricsOffsetMs(applicableAutoOffsetMs(records, videoId, lineSync)),
        )
        assertEquals(
            0,
            resolveLyricsOffsetMs(applicableAutoOffsetMs(records, videoId, null)),
        )
    }

    @Test
    fun `resolution is held to the offset range`() {
        assertEquals(5_000, resolveLyricsOffsetMs(autoMs = 99_999))
        assertEquals(-5_000, resolveLyricsOffsetMs(autoMs = -99_999))
    }

    // -- Applicability -----------------------------------------------------

    @Test
    fun `record applies to the very lines it was measured against`() {
        val records = mapOf(videoId to record(lineSync))
        assertEquals(1_500, applicableAutoOffsetMs(records, videoId, lineSync))
    }

    @Test
    fun `record survives the ai-measured upgrade of the same lines`() {
        // The AI result is the provider's lines with measured words laid
        // over them: same stamps, same text, so the measurement still
        // names what is on screen.
        val measured = lineSync.map { line ->
            line.copy(
                words = listOf(
                    LyricWord(line.timeMs, line.timeMs + 500, line.text.substringBefore(' ')),
                ),
                wordsAiMeasured = true,
            )
        }
        val records = mapOf(videoId to record(lineSync))
        assertEquals(1_500, applicableAutoOffsetMs(records, videoId, measured))
    }

    @Test
    fun `record retires when provider word timings replace the lines`() {
        // The same stamps and text, but now carrying the provider's own
        // timings: a different thing from what was measured, and the
        // shift measured on line sync must not move verified timings.
        val wordSynced = lineSync.map { line ->
            line.copy(
                words = listOf(
                    LyricWord(line.timeMs, line.timeMs + 500, line.text.substringBefore(' ')),
                ),
            )
        }
        val records = mapOf(videoId to record(lineSync))
        assertEquals(0, applicableAutoOffsetMs(records, videoId, wordSynced))
    }

    @Test
    fun `record does not apply to a different track or other lines`() {
        val records = mapOf(videoId to record(lineSync))
        assertEquals(0, applicableAutoOffsetMs(records, "9bZkp7q19f0", lineSync))
        assertEquals(
            0,
            applicableAutoOffsetMs(
                records,
                videoId,
                listOf(LyricLine(10_000, "another song entirely")),
            ),
        )
        assertEquals(0, applicableAutoOffsetMs(records, null, lineSync))
        assertEquals(0, applicableAutoOffsetMs(records, videoId, null))
        assertEquals(0, applicableAutoOffsetMs(records, videoId, emptyList()))
    }

    @Test
    fun `record from another version does not apply`() {
        val future = LyricsAutoOffset(
            offsetMs = 1_500,
            fingerprint = lyricsLinesFingerprint(lineSync),
            version = LyricsAutoOffset.CURRENT_VERSION + 1,
        )
        assertEquals(0, applicableAutoOffsetMs(mapOf(videoId to future), videoId, lineSync))
    }

    @Test
    fun `zero offset record is a measurement, not an absence`() {
        // Checked and found aligned: the record exists, applies, and
        // shifts nothing.
        val records = mapOf(videoId to record(lineSync, offsetMs = 0))
        assertEquals(0, applicableAutoOffsetMs(records, videoId, lineSync))
        assertNotEquals(0, records.size)
    }

    // -- Fingerprint -------------------------------------------------------

    @Test
    fun `fingerprint changes with stamps and text`() {
        val base = lyricsLinesFingerprint(lineSync)
        assertEquals(base, lyricsLinesFingerprint(lineSync))
        assertNotEquals(base, lyricsLinesFingerprint(listOf(LyricLine(11_000, "verse one"))))
        assertNotEquals(base, lyricsLinesFingerprint(listOf(LyricLine(10_000, "verse uno"))))
    }

    // -- Codec ---------------------------------------------------------------

    @Test
    fun `codec round trips records`() {
        val records = mapOf(
            videoId to LyricsAutoOffset(1_500, lyricsLinesFingerprint(lineSync)),
            "9bZkp7q19f0" to LyricsAutoOffset(-250, lyricsLinesFingerprint(lineSync)),
        )
        assertEquals(records, decodeLyricAutoOffsets(encodeLyricAutoOffsets(records)))
        assertEquals(emptyMap<String, LyricsAutoOffset>(), decodeLyricAutoOffsets(""))
    }

    @Test
    fun `codec drops malformed and foreign-version entries quietly`() {
        val good = encodeLyricAutoOffsets(mapOf(videoId to record(lineSync)))
        val stored = listOf(
            good,
            "tiny:1:100:${"a".repeat(64)}",
            "$videoId:99:100:${"a".repeat(64)}",
            "$videoId:1:notanumber:${"a".repeat(64)}",
            "$videoId:1:100:short",
            "garbage",
        ).joinToString(",")
        val decoded = decodeLyricAutoOffsets(stored)
        assertEquals(mapOf(videoId to record(lineSync)), decoded)
    }

    // -- Source tagging ------------------------------------------------------

    @Test
    fun `codec round trips a vocal record with its source`() {
        val records = mapOf(
            videoId to LyricsAutoOffset(
                offsetMs = -140,
                fingerprint = lyricsLinesFingerprint(lineSync),
                source = AutoOffsetSource.VOCAL,
            ),
        )
        assertEquals(records, decodeLyricAutoOffsets(encodeLyricAutoOffsets(records)))
    }

    @Test
    fun `codec reads a legacy four-segment entry as an ai record`() {
        // Every entry written before the source tag existed has four
        // segments, and the AI path was the only writer there was.
        val fingerprint = lyricsLinesFingerprint(lineSync)
        val decoded = decodeLyricAutoOffsets("$videoId:1:1500:$fingerprint")
        assertEquals(
            mapOf(
                videoId to LyricsAutoOffset(
                    offsetMs = 1_500,
                    fingerprint = fingerprint,
                    source = AutoOffsetSource.AI,
                ),
            ),
            decoded,
        )
    }

    @Test
    fun `codec drops an entry with an unknown source tag`() {
        val fingerprint = lyricsLinesFingerprint(lineSync)
        assertEquals(
            emptyMap<String, LyricsAutoOffset>(),
            decodeLyricAutoOffsets("$videoId:1:1500:$fingerprint:x"),
        )
    }

    // -- Vocal measurement, end to end ----------------------------------------

    @Test
    fun `vocal measurement moves the playhead onto the heard vocal`() {
        // A song's lines, and a vocal curve built from those same lines
        // heard 450 ms later than their stamps. The measurer must find
        // a positive offset — the pipeline's sign, in which a positive
        // shift delays display — and the composed playhead must then
        // read a word's stamp at exactly the media position where the
        // word is heard.
        // Irregular lines, like a real song — a perfectly regular grid
        // would give every edge the same phase against the sampling grid.
        val random = kotlin.random.Random(7)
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
        val delayMs = 450L
        val times = (0L..240_000L step 1_000).toList()
        // Center-stamped window coverage, the shape of the real
        // analyzer's frames — not a binary point sample.
        val halfWindow = 185L
        val values = times.map { sample ->
            var covered = 0L
            for (line in lines) {
                val start = line.timeMs + delayMs
                val end = (line.sungUntilMs ?: line.timeMs) + delayMs
                val overlap = minOf(sample + halfWindow, end) - maxOf(sample - halfWindow, start)
                if (overlap > 0) covered += overlap
            }
            val fraction = (covered.toDouble() / (2 * halfWindow)).coerceIn(0.0, 1.0)
            0.06 + 0.84 * fraction
        }
        val measurement = VocalSyncMeasurer.measure(lines, times, values, 240_000)
        assertEquals(VocalSyncMeasurer.Verdict.MEASURED, measurement.verdict)
        assertTrue(
            "a late vocal must measure positive, got ${measurement.offsetMs}",
            measurement.offsetMs > 0,
        )

        val records = mapOf(
            videoId to LyricsAutoOffset(
                offsetMs = measurement.offsetMs,
                fingerprint = lyricsLinesFingerprint(lines),
                source = AutoOffsetSource.VOCAL,
            ),
        )
        val autoMs = applicableAutoOffsetMs(records, videoId, lines)
        assertEquals(measurement.offsetMs, autoMs)
        // No route calibration, no measured latency: the total shift is
        // the automatic value alone, and a word stamped at W is what
        // the playhead shows at media position W + offset — the moment
        // it is heard.
        val totalShift = effectiveLyricsShiftMs(resolveLyricsOffsetMs(autoMs), syncShiftMs = 0)
        val wordStampMs = lines.first().timeMs
        assertEquals(
            wordStampMs,
            adjustedLyricsPosition(wordStampMs + measurement.offsetMs, totalShift),
        )
    }
}
