package com.music.sonariq.data

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The sampler against a software-drawn wave: the test rasterises the ideal
 * curve [WaveCodeGeometry] defines — the same points the share-card
 * painter strokes — into a luminance grid, then reads it back through
 * [WaveCodeSampler] and [WaveCode.decode]. The variants are the distortions
 * a photograph of a card actually applies.
 */
class WaveCodeSamplerTest {

    private val id = "dQw4w9WgXcQ"
    private val stripW = 952
    private val stripH = 128
    private val stroke = 11f

    /** Draws the wave for [levels] into a black grid, ink at 1.0. */
    private fun rasterize(levels: IntArray, yOffset: Int = 0): FloatArray {
        val grid = FloatArray(stripW * stripH)
        val waveLeft = (stripW * WaveCodeGeometry.WAVE_START_FRACTION).roundToInt()
        val waveRight = stripW - (stripW * WaveCodeGeometry.WAVE_END_FRACTION).roundToInt()
        val points = WaveCodeGeometry.wavePathPoints(
            levels,
            (waveRight - waveLeft).toDouble(),
            stripH.toDouble(),
        )
        val r = stroke / 2.0
        for (point in points) {
            val cx = waveLeft + point.x
            val cy = point.y + yOffset
            val x0 = floor(cx - r).toInt().coerceAtLeast(0)
            val x1 = ceil(cx + r).toInt().coerceAtMost(stripW - 1)
            val y0 = floor(cy - r).toInt().coerceAtLeast(0)
            val y1 = ceil(cy + r).toInt().coerceAtMost(stripH - 1)
            for (y in y0..y1) {
                for (x in x0..x1) {
                    val dx = x - cx
                    val dy = y - cy
                    if (dx * dx + dy * dy <= r * r) grid[y * stripW + x] = 1f
                }
            }
        }
        return grid
    }

    private fun readBack(grid: FloatArray): String? {
        val heights = WaveCodeSampler.sample(grid, stripW, stripH, 0, 0, stripW, stripH)
        assertNotNull(heights, "sampler refused a drawn wave")
        return WaveCode.decode(heights)
    }

    @Test
    fun `a drawn wave reads back as its song`() {
        val grid = rasterize(WaveCode.encode(id)!!)
        assertEquals(id, readBack(grid))
    }

    @Test
    fun `a dimmer drawing still reads`() {
        val grid = rasterize(WaveCode.encode(id)!!)
        for (i in grid.indices) grid[i] *= 0.6f
        assertEquals(id, readBack(grid))
    }

    @Test
    fun `additive noise still reads`() {
        val grid = rasterize(WaveCode.encode(id)!!)
        for (y in 0 until stripH) {
            for (x in 0 until stripW) {
                val i = y * stripW + x
                grid[i] = (grid[i] + 0.05 * sin((x * 31 + y * 17) * 0.7)).toFloat().coerceIn(0f, 1f)
            }
        }
        assertEquals(id, readBack(grid))
    }

    @Test
    fun `a one pixel vertical jitter still reads`() {
        val grid = rasterize(WaveCode.encode(id)!!, yOffset = 1)
        assertEquals(id, readBack(grid))
    }

    @Test
    fun `a slight blur still reads`() {
        val grid = rasterize(WaveCode.encode(id)!!)
        val blurred = FloatArray(grid.size)
        // One separable [1 2 1] / 4 pass each way — a soft focus, not a smear.
        for (y in 0 until stripH) {
            for (x in 0 until stripW) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(stripW - 1)
                blurred[y * stripW + x] =
                    (grid[y * stripW + xm] + 2 * grid[y * stripW + x] + grid[y * stripW + xp]) / 4f
            }
        }
        val soft = FloatArray(grid.size)
        for (y in 0 until stripH) {
            for (x in 0 until stripW) {
                val ym = (y - 1).coerceAtLeast(0)
                val yp = (y + 1).coerceAtMost(stripH - 1)
                soft[y * stripW + x] =
                    (blurred[ym * stripW + x] + 2 * blurred[y * stripW + x] + blurred[yp * stripW + x]) / 4f
            }
        }
        assertEquals(id, readBack(soft))
    }

    @Test
    fun `one peak painted a full level taller is refused`() {
        val levels = WaveCode.encode(id)!!
        val peak = (3..24).first { levels[it] < 7 }
        levels[peak] += 1
        val heights = WaveCodeSampler.sample(
            rasterize(levels), stripW, stripH, 0, 0, stripW, stripH,
        )
        assertNotNull(heights)
        assertNull(WaveCode.decode(heights), "a tampered peak still decoded")
    }

    @Test
    fun `a strip without contrast is refused`() {
        // Ink barely above its background: nothing here may be read as a code.
        val flat = FloatArray(stripW * stripH) { 0.5f }
        val wave = rasterize(WaveCode.encode(id)!!)
        for (i in flat.indices) if (wave[i] > 0f) flat[i] = 0.56f
        assertNull(WaveCodeSampler.sample(flat, stripW, stripH, 0, 0, stripW, stripH))
    }

    @Test
    fun `an empty strip is refused`() {
        val blank = FloatArray(stripW * stripH)
        assertNull(WaveCodeSampler.sample(blank, stripW, stripH, 0, 0, stripW, stripH))
    }

    @Test
    fun `a box outside the grid is refused`() {
        val grid = rasterize(WaveCode.encode(id)!!)
        assertNull(WaveCodeSampler.sample(grid, stripW, stripH, -1, 0, stripW, stripH))
        assertNull(WaveCodeSampler.sample(grid, stripW, stripH, 0, 0, stripW + 10, stripH))
        assertNull(WaveCodeSampler.sample(grid, stripW, stripH, 0, 0, 40, stripH))
    }
}
