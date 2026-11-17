package com.music.sonariq.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The wave code's contract: an id round-trips through its peak heights, a
 * photograph's worth of distortion still reads, and anything tampered with
 * or malformed is refused rather than misread as another song.
 */
class WaveCodeTest {

    private val ids = listOf(
        "AAAAAAAAAAA", // every symbol at value 0
        "___________", // every symbol at value 63
        "-----------", // the two non-alphanumeric symbols
        "ABCDEFGHIJK", // alphabet start
        "abcdefghijk", // lower-case block
        "0123456789-", // digit block into the dash
        "dQw4w9WgXcQ", // a realistic id
        "eJx8K2mP9aB",
        "ZZZZZZZZZZ0",
    )

    @Test
    fun `an id round-trips through its peak heights`() {
        for (id in ids) {
            val heights = WaveCode.heightsFor(id)
            assertNotNull(heights, "encode refused $id")
            assertEquals(WaveCode.PEAKS, heights.size)
            assertEquals(id, WaveCode.decode(heights), "round-trip changed $id")
        }
    }

    @Test
    fun `the sync peaks anchor the ends of the scale`() {
        val levels = WaveCode.encode("dQw4w9WgXcQ")
        assertNotNull(levels)
        assertEquals(7, levels[0])
        assertEquals(0, levels[1])
        assertEquals(1, levels[2], "peak 2 is the song type digit")
        val heights = WaveCode.heightsFor("dQw4w9WgXcQ")!!
        assertEquals(1.0, heights[0], 1e-9)
        assertEquals(0.22, heights[1], 1e-9)
    }

    @Test
    fun `decode is invariant under an affine change to every height`() {
        // The copies are made from pixel-scale heights — the scale a camera
        // sampler measures on, and the one the sync-separation check is
        // written for: it weighs the separation against the tallest height
        // above the baseline the heights were measured from.
        val transforms: List<(Double) -> Double> = listOf(
            { it * 0.5 },
            { it * 2.75 },
            { it + 3.7 },
            { it * 0.31 + 11.25 },
            { it * 1.4 + 6.0 },
        )
        for (id in ids) {
            val pixels = WaveCode.heightsFor(id)!!.map { it * 140.0 }
            for (transform in transforms) {
                val moved = DoubleArray(pixels.size) { transform(pixels[it]) }
                assertEquals(id, WaveCode.decode(moved), "affine copy of $id misread")
            }
        }
    }

    @Test
    fun `per-peak noise inside a third of a level step still decodes`() {
        val step = (1.0 - 0.22) / 7.0
        for (id in ids) {
            val heights = WaveCode.heightsFor(id)!!
            // A fixed wobble, deterministic across runs: every peak is
            // pushed by a different amount within ±0.30 of one level step.
            val noisy = DoubleArray(heights.size) { i ->
                heights[i] + step * 0.30 * kotlin.math.sin(i * 3.1)
            }
            assertEquals(id, WaveCode.decode(noisy), "noisy copy of $id misread")
        }
    }

    @Test
    fun `one payload peak a full level off fails the checksum`() {
        val heights = WaveCode.heightsFor("dQw4w9WgXcQ")!!
        val step = (1.0 - 0.22) / 7.0
        for (peak in 3..24) {
            val tampered = heights.copyOf()
            // Move the peak a full level — down where there is room, else up.
            tampered[peak] += if (tampered[peak] > 0.5) -step else step
            assertNull(WaveCode.decode(tampered), "peak $peak a level off still decoded")
        }
    }

    @Test
    fun `a tampered checksum peak is refused`() {
        val heights = WaveCode.heightsFor("dQw4w9WgXcQ")!!
        val step = (1.0 - 0.22) / 7.0
        for (peak in 25..26) {
            val tampered = heights.copyOf()
            tampered[peak] += if (tampered[peak] > 0.5) -step else step
            assertNull(WaveCode.decode(tampered), "checksum peak $peak a level off still decoded")
        }
    }

    @Test
    fun `wrong sync peaks are refused`() {
        val heights = WaveCode.heightsFor("dQw4w9WgXcQ")!!
        val swapped = heights.copyOf()
        swapped[0] = heights[1]
        swapped[1] = heights[0]
        assertNull(WaveCode.decode(swapped), "swapped sync peaks decoded")

        val flattened = heights.copyOf()
        flattened[0] = flattened[1] + 0.1 * flattened[1]
        assertNull(WaveCode.decode(flattened), "sync peaks too close together decoded")
    }

    @Test
    fun `a non-song type digit is refused`() {
        // Hand-build a code whose type digit is 2, with a checksum that is
        // honest for those digits — only the type can refuse it.
        val levels = WaveCode.encode("dQw4w9WgXcQ")!!.copyOf()
        levels[2] = 2
        var sum = 0
        for (i in 0 until 23) sum += levels[2 + i] * (i + 1)
        levels[25] = (sum % 64) shr 3
        levels[26] = (sum % 64) and 7
        val heights = DoubleArray(WaveCode.PEAKS) { WaveCode.fraction(levels[it]) }
        assertNull(WaveCode.decode(heights))
    }

    @Test
    fun `encode rejects ids that are not eleven alphabet symbols`() {
        assertNull(WaveCode.encode(""))
        assertNull(WaveCode.encode("dQw4w9WgXc")) // ten
        assertNull(WaveCode.encode("dQw4w9WgXcQQ")) // twelve
        assertNull(WaveCode.encode("dQw4w9WgXc!")) // off the alphabet
        assertNull(WaveCode.encode("dQw4w9WgXc ")) // a space is not a symbol
        assertNull(WaveCode.heightsFor("nope"))
    }

    @Test
    fun `decode refuses malformed height sets`() {
        assertNull(WaveCode.decode(DoubleArray(0)))
        assertNull(WaveCode.decode(DoubleArray(26) { 1.0 }))
        assertNull(WaveCode.decode(DoubleArray(28) { 1.0 }))
        assertNull(WaveCode.decode(DoubleArray(27) { 1.0 })) // no sync separation
        val withNaN = WaveCode.heightsFor("dQw4w9WgXcQ")!!
        withNaN[7] = Double.NaN
        assertNull(WaveCode.decode(withNaN))
    }

    @Test
    fun `distinct ids never share a code`() {
        val seen = HashSet<List<Int>>()
        for (id in ids) {
            val levels = WaveCode.encode(id)!!
            assertTrue(seen.add(levels.toList()), "$id collided with an earlier id")
        }
    }
}
