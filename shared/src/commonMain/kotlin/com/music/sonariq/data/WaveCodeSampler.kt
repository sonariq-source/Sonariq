package com.music.sonariq.data

import kotlin.math.roundToInt

/**
 * Measures a wave code back out of a picture: given a luminance grid and
 * the strip's bounding box inside it, returns the 27 peak heights for
 * [WaveCode.decode], or null when the strip does not hold a readable wave.
 *
 * The strip box is in pixels of the grid (left/top inclusive, right/bottom
 * exclusive), and the wave area inside it follows [WaveCodeGeometry] — the
 * same fractions the share-card painter draws with, so what is measured is
 * the strip as drawn, not a guess at where it might be.
 *
 * A height is measured per peak by scanning that peak's column from the
 * strip's vertical centre upward: the first pixel brighter than the
 * threshold is the wave's top line there. The threshold is adaptive —
 * background from the strip's corner patches, ink from the brightest patch
 * near the sync-max peak — because a code arrives as a photograph of a
 * screen or a printout, never at the brightness it was drawn at. A strip
 * whose ink does not stand clear of its background is refused outright.
 */
object WaveCodeSampler {

    /** Ink must clear the background by at least this much luminance, or nothing is read. */
    private const val MIN_CONTRAST = 0.18

    /** Where between background and ink the bright-enough line sits. */
    private const val THRESHOLD_FRACTION = 0.4

    /** Half-width, in pixels, of the column window averaged per peak. */
    private const val COLUMN_WINDOW = 2

    /** Side of the square patches the background and ink estimates read. */
    private const val PATCH = 5

    /**
     * The 27 peak heights (pixels above the strip's centre) in the strip at
     * ([left], [top])–([right], [bottom]) of the [width]×[height] row-major
     * luminance [grid] (values 0..1), or null when any peak cannot be
     * measured or the strip lacks the contrast to hold a code.
     */
    fun sample(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): DoubleArray? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        if (left < 0 || top < 0 || right > width || bottom > height) return null
        val stripW = right - left
        val stripH = bottom - top
        if (stripW < WaveCode.PEAKS * 4 || stripH < 16) return null

        val background = backgroundLevel(grid, width, left, top, right, bottom) ?: return null
        val waveLeft = left + (stripW * WaveCodeGeometry.WAVE_START_FRACTION).roundToInt()
        val waveRight = right - (stripW * WaveCodeGeometry.WAVE_END_FRACTION).roundToInt()
        val waveWidth = (waveRight - waveLeft).toDouble()
        if (waveWidth <= 0) return null
        val centreY = top + stripH / 2

        val ink = inkLevel(grid, width, waveLeft, waveWidth, top, centreY) ?: return null
        if (ink - background < MIN_CONTRAST) return null
        val threshold = background + THRESHOLD_FRACTION * (ink - background)

        val heights = DoubleArray(WaveCode.PEAKS)
        for (peak in 0 until WaveCode.PEAKS) {
            val centreX = waveLeft + WaveCodeGeometry.peakCentreX(peak, waveWidth).roundToInt()
            var sum = 0.0
            var found = 0
            for (x in centreX - COLUMN_WINDOW..centreX + COLUMN_WINDOW) {
                if (x < left || x >= right) continue
                val topY = columnTop(grid, width, x, top, centreY, threshold) ?: continue
                sum += topY
                found++
            }
            if (found == 0) return null
            heights[peak] = centreY - sum / found
            if (heights[peak] <= 0.0) return null
        }
        return heights
    }

    /**
     * The background luminance: the median of the strip's four corner
     * patches. Corners sit inside the pill but off the wave, so they read
     * the surface the wave is drawn on.
     */
    private fun backgroundLevel(
        grid: FloatArray,
        width: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Double? {
        val medians = ArrayList<Double>(4)
        val corners = listOf(
            (left + 2) to (top + 2),
            (right - 2 - PATCH) to (top + 2),
            (left + 2) to (bottom - 2 - PATCH),
            (right - 2 - PATCH) to (bottom - 2 - PATCH),
        )
        for ((px, py) in corners) {
            val values = patchValues(grid, width, px, py) ?: return null
            medians += values.sorted()[values.size / 2]
        }
        return medians.sorted()[medians.size / 2]
    }

    /**
     * The ink luminance: the brightest patch mean near the sync-max peak,
     * whose top is the highest point of the wave — the one place the strip
     * is guaranteed to carry ink when it carries a code at all.
     */
    private fun inkLevel(
        grid: FloatArray,
        width: Int,
        waveLeft: Int,
        waveWidth: Double,
        top: Int,
        centreY: Int,
    ): Double? {
        val centreX = waveLeft + WaveCodeGeometry.peakCentreX(0, waveWidth).roundToInt()
        var best: Double? = null
        var y = top
        while (y + PATCH <= centreY) {
            var x = centreX - PATCH
            while (x + PATCH <= centreX + PATCH) {
                val values = patchValues(grid, width, x, y) ?: return null
                val mean = values.average()
                if (best == null || mean > best) best = mean
                x += 2
            }
            y += 2
        }
        return best
    }

    /** The PATCH×PATCH luminance values at ([px], [py]), or null off the grid's edge. */
    private fun patchValues(grid: FloatArray, width: Int, px: Int, py: Int): DoubleArray? {
        if (px < 0 || py < 0 || px + PATCH > width) return null
        val values = DoubleArray(PATCH * PATCH)
        var i = 0
        for (dy in 0 until PATCH) {
            val row = (py + dy) * width + px
            if (row + PATCH > grid.size) return null
            for (dx in 0 until PATCH) values[i++] = grid[row + dx].toDouble()
        }
        return values
    }

    /**
     * The y of the first pixel brighter than [threshold] scanning column
     * [x] upward from [centreY] to [top], or null when the column carries
     * no ink above the centre.
     */
    private fun columnTop(
        grid: FloatArray,
        width: Int,
        x: Int,
        top: Int,
        centreY: Int,
        threshold: Double,
    ): Int? {
        var y = centreY
        while (y >= top) {
            if (grid[y * width + x] > threshold) return y
            y--
        }
        return null
    }
}
