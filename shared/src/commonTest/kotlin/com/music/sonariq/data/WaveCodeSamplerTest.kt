package com.music.sonariq.data

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * The sampler against software-drawn bars: the test rasterises the bars
 * [WaveCodeGeometry] defines — capsule crowns on the shared baseline,
 * the same shapes the share-card painter draws — into a luminance grid,
 * then reads them back through [WaveCodeSampler] and [WaveCode.decode].
 * The variants are the distortions a photograph of a card actually
 * applies.
 */
class WaveCodeSamplerTest {

    private val id = "dQw4w9WgXcQ"
    private val stripW = 952
    private val stripH = 128

    /** Draws the bars for [levels] into a black grid, ink at 1.0. */
    private fun rasterize(levels: IntArray, yOffset: Int = 0): FloatArray {
        val grid = FloatArray(stripW * stripH)
        drawBars(grid, stripW, stripH, 0, yOffset, stripW, stripH, levels, ink = 1f)
        return grid
    }

    private fun readBack(grid: FloatArray): String? {
        val heights = WaveCodeSampler.sample(grid, stripW, stripH, 0, 0, stripW, stripH)
        assertNotNull(heights, "sampler refused drawn bars")
        return WaveCode.decode(heights)
    }

    @Test
    fun `drawn bars read back as their song`() {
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
    fun `one bar painted a full level taller is refused`() {
        val levels = WaveCode.encode(id)!!
        val peak = (3..24).first { levels[it] < 7 }
        levels[peak] += 1
        val heights = WaveCodeSampler.sample(
            rasterize(levels), stripW, stripH, 0, 0, stripW, stripH,
        )
        assertNotNull(heights)
        assertNull(WaveCode.decode(heights), "a tampered bar still decoded")
    }

    @Test
    fun `a strip without contrast is refused`() {
        // Ink barely above its background: nothing here may be read as a code.
        val flat = FloatArray(stripW * stripH) { 0.5f }
        val bars = rasterize(WaveCode.encode(id)!!)
        for (i in flat.indices) if (bars[i] > 0f) flat[i] = 0.56f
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

/**
 * The bar rasteriser the code tests draw with: capsule-crowned bars on
 * the shared baseline inside the strip box ([left], [top]) of size
 * [stripW]×[stripH] in a [width]×[height] grid — the painter's shapes,
 * without the pill unless the caller lays one down first. The baseline
 * rule is alpha-blended over what is under it, as the painter draws it.
 */
internal fun drawBars(
    grid: FloatArray,
    width: Int,
    height: Int,
    left: Int,
    top: Int,
    stripW: Int,
    stripH: Int,
    levels: IntArray,
    ink: Float,
) {
    val barsLeft = left + (stripW * WaveCodeGeometry.BARS_START_FRACTION).roundToInt()
    val barsRight = left + stripW - (stripW * WaveCodeGeometry.BARS_END_FRACTION).roundToInt()
    val barsWidth = (barsRight - barsLeft).toDouble()
    val barWidth = WaveCodeGeometry.barWidth(barsWidth)
    val radius = barWidth / 2.0
    val baseline = top + WaveCodeGeometry.barBottomY(stripH.toDouble())
    for (index in levels.indices) {
        val centreX = barsLeft + WaveCodeGeometry.peakCentreX(index, barsWidth)
        val barTop = top + WaveCodeGeometry.barTopY(levels[index], stripH.toDouble())
        val x0 = floor(centreX - radius).toInt().coerceAtLeast(0)
        val x1 = ceil(centreX + radius).toInt().coerceAtMost(width - 1)
        val y1 = ceil(baseline).toInt().coerceAtMost(height - 1)
        for (x in x0..x1) {
            val dx = kotlin.math.abs(x - centreX)
            if (dx >= radius) continue
            val drop = radius - sqrt(radius * radius - dx * dx)
            val yStart = ceil(barTop + drop).toInt().coerceAtLeast(0)
            for (y in yStart..y1) {
                grid[y * width + x] = ink
            }
        }
    }
    val ruleHeight = maxOf(2.0, 0.03 * stripH)
    val ruleTop = baseline.roundToInt()
    val ruleBottom = (baseline + ruleHeight).roundToInt()
    for (y in ruleTop..ruleBottom) {
        if (y < 0 || y >= height) continue
        for (x in barsLeft until barsRight) {
            if (x < 0 || x >= width) continue
            val i = y * width + x
            grid[i] = 0.35f + 0.65f * grid[i]
        }
    }
}
