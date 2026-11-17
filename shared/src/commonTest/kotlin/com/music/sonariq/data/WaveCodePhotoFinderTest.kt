package com.music.sonariq.data

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The photo finder against software-drawn card pictures: a dark backdrop,
 * the strip's pill a shade lighter, the wave ink white — the same disc
 * brush the sampler test draws with, at whatever box the test names. The
 * two routes are exercised separately: the canonical rects of a
 * story-shaped picture (the song card's and the lyrics card's, which sit
 * at different heights), and the bounded search over a picture whose
 * strip sits somewhere no card's rect is.
 */
class WaveCodePhotoFinderTest {

    private val id = "dQw4w9WgXcQ"

    /** Draws the wave for [levels] into a card picture, the strip at the named box. */
    private fun drawCard(
        width: Int,
        height: Int,
        levels: IntArray,
        left: Int,
        top: Int,
        stripW: Int,
        stripH: Int,
    ): FloatArray {
        val grid = FloatArray(width * height) { 0.06f }
        for (y in top until top + stripH) {
            for (x in left until left + stripW) {
                grid[y * width + x] = 0.16f
            }
        }
        val waveLeft = left + (stripW * WaveCodeGeometry.WAVE_START_FRACTION).roundToInt()
        val waveRight = left + stripW -
            (stripW * WaveCodeGeometry.WAVE_END_FRACTION).roundToInt()
        val points = WaveCodeGeometry.wavePathPoints(
            levels,
            (waveRight - waveLeft).toDouble(),
            stripH.toDouble(),
        )
        // The painter's 11px stroke at its 952px strip, scaled to this one.
        val r = 11.0 * stripW / 952.0 / 2.0
        for (point in points) {
            val cx = waveLeft + point.x
            val cy = top + point.y
            val x0 = floor(cx - r).toInt().coerceAtLeast(0)
            val x1 = ceil(cx + r).toInt().coerceAtMost(width - 1)
            val y0 = floor(cy - r).toInt().coerceAtLeast(0)
            val y1 = ceil(cy + r).toInt().coerceAtMost(height - 1)
            for (y in y0..y1) {
                for (x in x0..x1) {
                    val dx = x - cx
                    val dy = y - cy
                    if (dx * dx + dy * dy <= r * r) grid[y * width + x] = 1f
                }
            }
        }
        return grid
    }

    @Test
    fun `the canonical rects are the painted ones, clear of the cards' feet`() {
        // The fractions are pinned to the pixel rects the painters draw —
        // 64/1496 and 64/1412 on a 1080×1920 card, 952×128 — not merely to
        // wherever the finder happens to look. Both strips end above 86%
        // of the frame, out of the band a story editor's chrome covers.
        assertEquals(1496.0 / 1920.0, WaveCodeGeometry.CARD_STRIP_TOP_FRACTION)
        assertEquals(1412.0 / 1920.0, WaveCodeGeometry.LYRICS_CARD_STRIP_TOP_FRACTION)
        for (rect in WaveCodeGeometry.CARD_STRIPS) {
            assertEquals(64.0 / 1080.0, rect.left)
            assertEquals(952.0 / 1080.0, rect.width)
            assertEquals(128.0 / 1920.0, rect.height)
            assertTrue(rect.top + rect.height <= 0.86)
        }
        assertEquals(2, WaveCodeGeometry.CARD_STRIPS.size)
    }

    @Test
    fun `a story card reads at its canonical rect`() {
        val width = 810
        val height = 1440
        val left = (WaveCodeGeometry.CARD_STRIP_LEFT_FRACTION * width).roundToInt()
        val top = (WaveCodeGeometry.CARD_STRIP_TOP_FRACTION * height).roundToInt()
        val stripW = (WaveCodeGeometry.CARD_STRIP_WIDTH_FRACTION * width).roundToInt()
        val stripH = (WaveCodeGeometry.CARD_STRIP_HEIGHT_FRACTION * height).roundToInt()
        val grid = drawCard(width, height, WaveCode.encode(id)!!, left, top, stripW, stripH)
        assertEquals(id, WaveCodePhotoFinder.findInCard(grid, width, height))
        assertEquals(id, WaveCodePhotoFinder.find(grid, width, height))
    }

    @Test
    fun `a lyrics card reads at its own canonical rect`() {
        val width = 810
        val height = 1440
        // The lyrics card's strip rides higher than the song card's; the
        // canonical pass must reach the second rect, not stop at the first.
        val left = (WaveCodeGeometry.CARD_STRIP_LEFT_FRACTION * width).roundToInt()
        val top = (WaveCodeGeometry.LYRICS_CARD_STRIP_TOP_FRACTION * height).roundToInt()
        val stripW = (WaveCodeGeometry.CARD_STRIP_WIDTH_FRACTION * width).roundToInt()
        val stripH = (WaveCodeGeometry.CARD_STRIP_HEIGHT_FRACTION * height).roundToInt()
        val grid = drawCard(width, height, WaveCode.encode(id)!!, left, top, stripW, stripH)
        assertEquals(id, WaveCodePhotoFinder.findInCard(grid, width, height))
        assertEquals(id, WaveCodePhotoFinder.find(grid, width, height))
    }

    @Test
    fun `a strip off the card rect is found by the search`() {
        val width = 1050
        val height = 1500
        // A lattice point of the search, but nothing like the card's rect:
        // the narrowest width, a top well above the foot, off-centre.
        val stripW = (0.50 * width).roundToInt()
        val stripH = (stripW / WaveCodeGeometry.CARD_STRIP_ASPECT).roundToInt()
        val top = (0.38 * height).roundToInt()
        val left = ((width - stripW) / 2 - 0.10 * width).roundToInt()
        val grid = drawCard(width, height, WaveCode.encode(id)!!, left, top, stripW, stripH)
        // Not story-shaped, so the canonical pass has nothing to say.
        assertNull(WaveCodePhotoFinder.findInCard(grid, width, height))
        assertEquals(id, WaveCodePhotoFinder.find(grid, width, height))
    }

    @Test
    fun `a picture with no code in it finds nothing`() {
        val blank = FloatArray(540 * 960) { 0.06f }
        assertNull(WaveCodePhotoFinder.find(blank, 540, 960))
    }
}
