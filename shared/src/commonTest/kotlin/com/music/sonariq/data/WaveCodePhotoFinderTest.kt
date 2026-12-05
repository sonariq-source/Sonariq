package com.music.sonariq.data

import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The photo finder against software-drawn card pictures: a dark backdrop,
 * the strip's pill a shade lighter, the bars ink white — the same shapes
 * the sampler test draws with, at whatever box the test names. The routes
 * are exercised separately: the canonical rects of a story-shaped picture
 * (the song card's and the lyrics card's, which sit at different
 * heights), and the whole-picture sweep over pictures whose strip sits
 * somewhere no card's rect is — small in a corner, up near the top, a
 * card screenshot wearing margins.
 */
class WaveCodePhotoFinderTest {

    private val id = "dQw4w9WgXcQ"

    /** Draws the bars for [levels] into a card picture, the strip at the named box. */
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
        drawBars(grid, width, height, left, top, stripW, stripH, levels, ink = 1f)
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
    fun `a strip off the card rect is found by the sweep`() {
        val width = 1050
        val height = 1500
        // Nothing like the card's rect: a middling width, a top well above
        // the foot, off-centre. The sweep, not the canonical pass, owns it.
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
    fun `a small strip in a corner is found by the sweep`() {
        val width = 1200
        val height = 900
        // A card photographed small, up in the frame's corner: a third of
        // the picture's width, hard against the left and near the top.
        val stripW = (0.34 * width).roundToInt()
        val stripH = (stripW / WaveCodeGeometry.CARD_STRIP_ASPECT).roundToInt()
        val grid = drawCard(width, height, WaveCode.encode(id)!!, 40, 30, stripW, stripH)
        assertEquals(id, WaveCodePhotoFinder.find(grid, width, height))
    }

    @Test
    fun `a strip near the top is found by the sweep`() {
        val width = 1000
        val height = 1200
        // A cropped card: the strip rides at the very top of the picture,
        // where the old search — which started a third of the way down —
        // never looked.
        val stripW = (0.62 * width).roundToInt()
        val stripH = (stripW / WaveCodeGeometry.CARD_STRIP_ASPECT).roundToInt()
        val top = (0.06 * height).roundToInt()
        val left = (width - stripW) / 2
        val grid = drawCard(width, height, WaveCode.encode(id)!!, left, top, stripW, stripH)
        assertEquals(id, WaveCodePhotoFinder.find(grid, width, height))
    }

    @Test
    fun `a card screenshot with margins is found by the sweep`() {
        val width = 1080
        val height = 1920
        // The card itself, drawn at 80% and centred in a taller frame —
        // the shape of a screenshot of a card on a bigger screen. The
        // picture is story-shaped, but the strip is not at the canonical
        // rect, so the sweep owns this one too.
        val cardW = (1080 * 0.8).roundToInt()
        val cardH = (1920 * 0.8).roundToInt()
        val originX = (width - cardW) / 2
        val originY = (height - cardH) / 2
        val left = originX + (WaveCodeGeometry.CARD_STRIP_LEFT_FRACTION * cardW).roundToInt()
        val top = originY + (WaveCodeGeometry.CARD_STRIP_TOP_FRACTION * cardH).roundToInt()
        val stripW = (WaveCodeGeometry.CARD_STRIP_WIDTH_FRACTION * cardW).roundToInt()
        val stripH = (WaveCodeGeometry.CARD_STRIP_HEIGHT_FRACTION * cardH).roundToInt()
        val grid = drawCard(width, height, WaveCode.encode(id)!!, left, top, stripW, stripH)
        assertNull(WaveCodePhotoFinder.findInCard(grid, width, height))
        assertEquals(id, WaveCodePhotoFinder.find(grid, width, height))
    }

    @Test
    fun `a picture with no code in it finds nothing`() {
        val blank = FloatArray(540 * 960) { 0.06f }
        assertNull(WaveCodePhotoFinder.find(blank, 540, 960))
    }

    @Test
    fun `a busy picture with no code in it finds nothing`() {
        // Light and shade in blocks and waves — plenty for a probe to
        // trip on, nothing that is a code. The budgets absorb the false
        // candidates and the answer stays null.
        val width = 900
        val height = 1200
        val busy = FloatArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val block = if ((x / 90 + y / 90) % 3 == 0) 0.5f else 0f
                busy[y * width + x] =
                    0.25f + 0.2f * sin(x * 0.021).toFloat() * cos(y * 0.017).toFloat() + block
            }
        }
        assertNull(WaveCodePhotoFinder.find(busy, width, height))
    }
}
