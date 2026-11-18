package com.music.sonariq.data

import kotlin.math.roundToInt

/**
 * Measures a code's bars back out of a picture: given a luminance grid
 * and the strip's bounding box inside it, returns the 27 peak heights
 * for [WaveCode.decode], or null when the strip does not hold readable
 * bars.
 *
 * The strip box is in pixels of the grid (left/top inclusive, right/bottom
 * exclusive), and the bars area inside it follows [WaveCodeGeometry] —
 * the same fractions the share-card painter draws with, so what is
 * measured is the strip as drawn, not a guess at where it might be.
 *
 * A height is measured per peak against the strip's own baseline: the
 * bars all stand on one line, so the median bar bottom across the peaks
 * is that line wherever the box's edges actually fell, and a bar's
 * height is the distance from its crown to it. The crown is read across
 * a window of columns around the peak's centre — tolerant of the box
 * sitting a little off the strip — taking a low percentile of the
 * columns' tops so the crown's flat, not a rounded corner or a gap
 * column (which reads the strip's foot), sets the height.
 *
 * The threshold is adaptive — background from the strip's corner
 * patches, ink from the strip itself — because a code arrives as a
 * photograph of a screen or a printout, never at the brightness it was
 * drawn at. A strip whose ink does not stand clear of its background
 * is refused outright.
 *
 * Three readers, one contract: [sample] is the careful one (a patch
 * scan for the ink, a wide window, a percentile crown) used wherever a
 * box is believed; [quickSample] is the same measurement with the ink
 * read off the sync-max bar's column and a narrow window, cheap enough
 * for the photo finder to judge the boxes its probe flags; [probe] is
 * the cheapest gate of all, asking only whether the sync pair stands
 * where a code's would.
 */
object WaveCodeSampler {

    /** Ink must clear the background by at least this much luminance, or nothing is read. */
    private const val MIN_CONTRAST = 0.18

    /** Where between background and ink the bright-enough line sits. */
    private const val THRESHOLD_FRACTION = 0.4

    /** Half-width, in pixels, of the narrowest column window read per peak. */
    private const val COLUMN_WINDOW = 2

    /** Side of the square patches the background and ink estimates read. */
    private const val PATCH = 5

    /** Bars whose bottoms were found, out of 27, before a baseline is believed. */
    private const val MIN_BASELINE_BARS = 14

    /**
     * The 27 peak heights (pixels above the baseline) in the strip at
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
        val frame = frame(grid, width, height, left, top, right, bottom) ?: return null
        val ink = inkLevel(
            grid, width, frame.barsLeft, frame.barsWidth, top, frame.centreY,
        ) ?: return null
        if (ink - frame.background < MIN_CONTRAST) return null
        val threshold = frame.background + THRESHOLD_FRACTION * (ink - frame.background)
        return measure(
            grid, width, frame, threshold,
            baselineFrom = top,
            windowFactor = 0.30,
            crownPercentile = 0.25,
            crownToBaseline = false,
        )
    }

    /**
     * The same measurement as [sample], at the photo sweep's price: the
     * ink is the brightest pixel of the sync-max bar's own column rather
     * than a patch scan, the baseline search starts halfway down (the
     * baseline lives in the strip's lower half by construction), and
     * each crown is the highest top in a narrow window. A peak whose
     * window holds no ink refuses the box at once, which is what makes
     * this cheap on the boxes that merely overlap a code.
     */
    fun quickSample(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): DoubleArray? {
        val frame = frame(grid, width, height, left, top, right, bottom) ?: return null
        val ink = columnInk(grid, width, frame, top, bottom)
        if (ink - frame.background < MIN_CONTRAST) return null
        val threshold = frame.background + THRESHOLD_FRACTION * (ink - frame.background)
        return measure(
            grid, width, frame, threshold,
            baselineFrom = top + frame.stripHeight / 2,
            windowFactor = 0.15,
            crownPercentile = 0.0,
            crownToBaseline = true,
        )
    }

    /**
     * The sweep's gate: does the strip at this box open like a code —
     * ink standing clear of the background, a tallest bar where peak 0
     * belongs and a shortest one where peak 1 belongs, standing clearly
     * apart? Two windowed columns answer it; the full measurement is
     * [quickSample]'s to make, and only for boxes that pass.
     */
    fun probe(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Boolean {
        val frame = frame(grid, width, height, left, top, right, bottom) ?: return false
        val ink = columnInk(grid, width, frame, top, bottom)
        if (ink - frame.background < MIN_CONTRAST) return false
        val threshold = frame.background + THRESHOLD_FRACTION * (ink - frame.background)
        val half = maxOf(
            COLUMN_WINDOW,
            (WaveCodeGeometry.slotWidth(frame.barsWidth) * 0.15).roundToInt(),
        )
        val centre0 = frame.barsLeft +
            WaveCodeGeometry.peakCentreX(0, frame.barsWidth).roundToInt()
        val top0 = windowTop(
            grid, width, centre0, half,
            yFrom = top,
            yTo = top + (frame.stripHeight * 0.55).toInt(),
            threshold = threshold, left = left, right = right,
            crownPercentile = 0.0,
        ) ?: return false
        val centre1 = frame.barsLeft +
            WaveCodeGeometry.peakCentreX(1, frame.barsWidth).roundToInt()
        val top1 = windowTop(
            grid, width, centre1, half,
            yFrom = top + (frame.stripHeight * 0.25).toInt(),
            yTo = bottom,
            threshold = threshold, left = left, right = right,
            crownPercentile = 0.0,
        ) ?: return false
        return top1 - top0 > 0.18 * frame.stripHeight
    }

    /** The box, checked and opened: its size, its background, the bars area inside it. */
    private class Frame(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val stripHeight: Int,
        val barsLeft: Int,
        val barsWidth: Double,
        val centreY: Int,
        val background: Double,
    )

    private fun frame(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): Frame? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        if (left < 0 || top < 0 || right > width || bottom > height) return null
        val stripW = right - left
        val stripH = bottom - top
        if (stripW < WaveCode.PEAKS * 4 || stripH < 16) return null
        val background = backgroundLevel(grid, width, left, top, right, bottom) ?: return null
        val barsLeft = left + (stripW * WaveCodeGeometry.BARS_START_FRACTION).roundToInt()
        val barsRight = right - (stripW * WaveCodeGeometry.BARS_END_FRACTION).roundToInt()
        val barsWidth = (barsRight - barsLeft).toDouble()
        if (barsWidth <= 0) return null
        return Frame(
            left, top, right, bottom, stripH, barsLeft, barsWidth,
            centreY = top + stripH / 2,
            background = background,
        )
    }

    /**
     * The shared measurement: a baseline from the bars' bottoms, then a
     * crown per peak, heights as baseline-minus-crown. [baselineFrom] is
     * where the bottom search starts (the baseline never lives above
     * it); [windowFactor] is the crown window's half-width as a fraction
     * of a slot; [crownPercentile] picks the crown out of the window's
     * tops — 0 for the highest, 0.25 for the careful reader's; and
     * [crownToBaseline] ends each crown search at the baseline instead
     * of the strip's foot, which the cheap reader can do because it
     * measures the baseline first and a crown below it is no crown.
     */
    private fun measure(
        grid: FloatArray,
        width: Int,
        frame: Frame,
        threshold: Double,
        baselineFrom: Int,
        windowFactor: Double,
        crownPercentile: Double,
        crownToBaseline: Boolean,
    ): DoubleArray? {
        val bottoms = ArrayList<Int>(WaveCode.PEAKS)
        for (peak in 0 until WaveCode.PEAKS) {
            val centreX = frame.barsLeft +
                WaveCodeGeometry.peakCentreX(peak, frame.barsWidth).roundToInt()
            if (centreX < frame.left || centreX >= frame.right) continue
            val bottomY = columnBottom(
                grid, width, centreX, baselineFrom, frame.bottom, threshold,
            )
            if (bottomY != null) bottoms += bottomY
        }
        if (bottoms.size < MIN_BASELINE_BARS) return null
        val baseline = bottoms.sorted()[bottoms.size / 2]
        val half = maxOf(
            COLUMN_WINDOW,
            (WaveCodeGeometry.slotWidth(frame.barsWidth) * windowFactor).roundToInt(),
        )
        val crownTo = if (crownToBaseline) baseline else frame.bottom
        val heights = DoubleArray(WaveCode.PEAKS)
        for (peak in 0 until WaveCode.PEAKS) {
            val centreX = frame.barsLeft +
                WaveCodeGeometry.peakCentreX(peak, frame.barsWidth).roundToInt()
            val crown = windowTop(
                grid, width, centreX, half,
                yFrom = frame.top,
                yTo = crownTo,
                threshold = threshold, left = frame.left, right = frame.right,
                crownPercentile = crownPercentile,
            ) ?: return null
            heights[peak] = (baseline - crown).toDouble()
            if (heights[peak] <= 0.0) return null
        }
        return heights
    }

    /**
     * The background luminance: the median of the strip's four corner
     * patches. Corners sit inside the pill but off the bars, so they read
     * the surface the bars are drawn on.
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
     * The ink luminance for the careful reader: the brightest patch mean
     * near the sync-max bar, the one place the strip is guaranteed to
     * carry ink when it carries a code at all. The patches sweep most of
     * a slot either side of the bar's centre, so a box sitting a little
     * off the strip still finds the bar itself, not its edge.
     */
    private fun inkLevel(
        grid: FloatArray,
        width: Int,
        barsLeft: Int,
        barsWidth: Double,
        top: Int,
        centreY: Int,
    ): Double? {
        val centreX = barsLeft + WaveCodeGeometry.peakCentreX(0, barsWidth).roundToInt()
        val reach = (WaveCodeGeometry.slotWidth(barsWidth) * 0.4).roundToInt()
        var best: Double? = null
        var y = top
        while (y + PATCH <= centreY) {
            var x = centreX - reach
            while (x + PATCH <= centreX + reach + PATCH) {
                val values = patchValues(grid, width, x, y) ?: return null
                val mean = values.average()
                if (best == null || mean > best) best = mean
                x += 2
            }
            y += 2
        }
        return best
    }

    /**
     * The ink luminance for the cheap readers: the brightest pixel of
     * the sync-max bar's own column. A spike can only overstate it, and
     * an overstated ink raises the threshold — the measurement then
     * refuses, which is the safe direction for a gate to fail.
     */
    private fun columnInk(
        grid: FloatArray,
        width: Int,
        frame: Frame,
        top: Int,
        bottom: Int,
    ): Double {
        val centreX = frame.barsLeft +
            WaveCodeGeometry.peakCentreX(0, frame.barsWidth).roundToInt()
        var best = 0.0
        for (y in top until bottom) {
            val value = grid[y * width + centreX].toDouble()
            if (value > best) best = value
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
     * The crown of the bar at peak centre [centreX]: the tops of the
     * window's columns, sorted, at [crownPercentile] — the flat of the
     * bar's crown rather than its rounded corners or a neighbouring
     * gap. Null when no column in the window carries ink in the range.
     */
    private fun windowTop(
        grid: FloatArray,
        width: Int,
        centreX: Int,
        half: Int,
        yFrom: Int,
        yTo: Int,
        threshold: Double,
        left: Int,
        right: Int,
        crownPercentile: Double,
    ): Int? {
        val tops = ArrayList<Int>(half * 2 + 1)
        for (x in centreX - half..centreX + half) {
            if (x < left || x >= right) continue
            val topY = columnTop(grid, width, x, yFrom, yTo, threshold) ?: continue
            tops += topY
        }
        if (tops.isEmpty()) return null
        val sorted = tops.sorted()
        val index = (sorted.size * crownPercentile).toInt().coerceAtMost(sorted.size - 1)
        return sorted[index]
    }

    /**
     * The y of the first pixel brighter than [threshold] scanning column
     * [x] downward from [yFrom] to [yTo], confirmed by the pixel under
     * it also being bright — a single hot pixel is noise, not a crown.
     * Null when the column carries no ink in the range.
     */
    private fun columnTop(
        grid: FloatArray,
        width: Int,
        x: Int,
        yFrom: Int,
        yTo: Int,
        threshold: Double,
    ): Int? {
        var y = yFrom
        while (y + 1 < yTo) {
            if (grid[y * width + x] > threshold && grid[(y + 1) * width + x] > threshold) {
                return y
            }
            y++
        }
        return null
    }

    /**
     * The y of the last pixel brighter than [threshold] scanning column
     * [x] upward from [yTo] to [yFrom], confirmed by the pixel above it
     * also being bright: the bottom of the bar standing in the column,
     * which is the baseline every bar shares. Null when the column
     * carries no ink in the range.
     */
    private fun columnBottom(
        grid: FloatArray,
        width: Int,
        x: Int,
        yFrom: Int,
        yTo: Int,
        threshold: Double,
    ): Int? {
        var y = yTo - 1
        while (y - 1 >= yFrom) {
            if (grid[y * width + x] > threshold && grid[(y - 1) * width + x] > threshold) {
                return y
            }
            y--
        }
        return null
    }
}
