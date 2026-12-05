package com.music.sonariq.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Finds a code in a still picture — a saved share card, a screenshot of
 * one, a photograph of one on another screen — where no guide frame can
 * say where the strip sits.
 *
 * Two passes, cheapest first. A picture shaped like a story card is
 * sampled at the cards' own strip rects ([WaveCodeGeometry.CARD_STRIPS] —
 * the song card's and the lyrics card's, which sit at different heights),
 * one of which is where a card's code always is. Anything else gets the
 * sweep: the whole picture, at every size a strip could plausibly be.
 *
 * The sweep walks strip widths from nearly the picture's full width
 * down to under a third of it, tops from near the top of the frame to
 * the bottom in steps of a third of the strip's own height, and sideways
 * positions in steps of a few percent of the strip's width — fine enough
 * that some box always lands within the sampler's reach of the true
 * strip, wherever in the picture it lies: a card photographed small in
 * a corner, a card cropped at the top, a screenshot with margins. Every
 * box is first asked the cheap question — [WaveCodeSampler.probe], the
 * sync pair — and the overwhelming majority are refused by it in a few
 * hundred reads. A box that passes is judged by
 * [WaveCodeSampler.quickSample] and [WaveCode.decode]'s checks; a quick
 * decode is believed only after the careful [WaveCodeSampler.sample]
 * agrees at the same box, and a box that measures like a code but does
 * not decode earns a bounded refinement — small nudges of width,
 * height, top and sideways offset, each fully sampled — before the
 * sweep moves on.
 *
 * The budgets are the sweep's promise about time: at most [MAX_PROBES]
 * probes, [MAX_QUICK_SAMPLES] quick judgements and [MAX_FULL_SAMPLES]
 * careful samples per picture, so a picture holding no code costs one
 * bounded pass and returns null.
 */
object WaveCodePhotoFinder {

    /** The story card's shape, and how close a picture must be to earn the canonical pass. */
    private const val STORY_ASPECT = 9.0 / 16.0
    private const val STORY_ASPECT_TOLERANCE = 0.03

    /** The sweep's strip widths: from this fraction of the picture's width… */
    private const val FIRST_WIDTH = 0.98

    /** …down to this one, shrinking by [WIDTH_RATIO] each step. */
    private const val LAST_WIDTH = 0.295
    private const val WIDTH_RATIO = 1.03

    /** The sweep's first top, as a fraction of the picture's height. */
    private const val FIRST_TOP = 0.03

    /** Tops step by this fraction of the strip's own height. */
    private const val TOP_STEP = 0.30

    /** Sideways positions step by this fraction of the strip's own width. */
    private const val X_STEP = 0.03

    /** No picture, however suggestive, gets more of any budget than this. */
    private const val MAX_PROBES = 90_000
    private const val MAX_QUICK_SAMPLES = 400
    private const val MAX_FULL_SAMPLES = 260

    /** Refinement attempts around one near-miss box before the sweep moves on. */
    private const val REFINE_PER_CANDIDATE = 24

    /** One picture's spending, counted across the passes that share it. */
    private class Budget {
        var probes = 0
        var quickSamples = 0
        var fullSamples = 0
    }

    /**
     * The song id in the [width]×[height] row-major luminance [grid]
     * (values 0..1), or null when no readable code is in it.
     */
    fun find(grid: FloatArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        val budget = Budget()
        findInCard(grid, width, height, budget)?.let { return it }
        return search(grid, width, height, budget)
    }

    /**
     * The canonical pass: a story-shaped picture sampled at each card's
     * strip rect in turn — the song card's first, then the lyrics card's.
     * Null when the picture is not story-shaped, or no rect reads.
     */
    fun findInCard(grid: FloatArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        return findInCard(grid, width, height, Budget())
    }

    private fun findInCard(
        grid: FloatArray,
        width: Int,
        height: Int,
        budget: Budget,
    ): String? {
        if (abs(width.toDouble() / height - STORY_ASPECT) > STORY_ASPECT_TOLERANCE) {
            return null
        }
        for (rect in WaveCodeGeometry.CARD_STRIPS) {
            val left = (rect.left * width).roundToInt()
            val top = (rect.top * height).roundToInt()
            val right = left + (rect.width * width).roundToInt()
            val bottom = top + (rect.height * height).roundToInt()
            decodeAt(grid, width, height, left, top, right, bottom, budget)?.let { return it }
        }
        return null
    }

    /** The whole-picture sweep: probe-gated boxes, first full read wins. */
    private fun search(grid: FloatArray, width: Int, height: Int, budget: Budget): String? {
        var widthFraction = FIRST_WIDTH
        while (widthFraction >= LAST_WIDTH) {
            val stripW = (widthFraction * width).roundToInt()
            val stripH = (stripW / WaveCodeGeometry.CARD_STRIP_ASPECT).roundToInt()
            if (stripW >= WaveCode.PEAKS * 4 && stripH in 16..height) {
                val topStep = maxOf(1, (TOP_STEP * stripH).roundToInt())
                var top = (FIRST_TOP * height).roundToInt()
                while (top + stripH <= height) {
                    val xStep = maxOf(1, (X_STEP * stripW).roundToInt())
                    var left = 0
                    while (left + stripW <= width) {
                        if (budget.probes >= MAX_PROBES) return null
                        budget.probes++
                        if (WaveCodeSampler.probe(
                                grid, width, height, left, top, left + stripW, top + stripH,
                            )
                        ) {
                            candidate(grid, width, height, left, top, stripW, stripH, budget)
                                ?.let { return it }
                            if (budget.quickSamples >= MAX_QUICK_SAMPLES ||
                                budget.fullSamples >= MAX_FULL_SAMPLES
                            ) {
                                return null
                            }
                        }
                        left += xStep
                    }
                    top += topStep
                }
            }
            widthFraction /= WIDTH_RATIO
        }
        return null
    }

    /**
     * One probe hit, judged. A quick decode is verified by the careful
     * sampler at the same box before it is believed — the quick reader's
     * narrow window is a finder, not a judge — and a box that measures
     * like a code but does not decode goes to refinement. A box the
     * quick reader cannot measure at all is simply wrong, and the sweep
     * moves on.
     */
    private fun candidate(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        stripW: Int,
        stripH: Int,
        budget: Budget,
    ): String? {
        budget.quickSamples++
        val heights = WaveCodeSampler.quickSample(
            grid, width, height, left, top, left + stripW, top + stripH,
        ) ?: return null
        val found = WaveCode.decode(heights)
        if (found != null) {
            val verified = decodeAt(
                grid, width, height, left, top, left + stripW, top + stripH, budget,
            )
            return verified ?: found
        }
        return refine(grid, width, height, left, top, stripW, stripH, budget)
    }

    /**
     * The bounded refinement around a near-miss: the box measured like a
     * code — every crown found, every level in range — but the checksum
     * disagreed, which is what a box a few pixels off the true strip
     * looks like. Small nudges, likeliest first (the box itself already
     * failed, so it is skipped), each fully sampled and judged.
     */
    private fun refine(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        stripW: Int,
        stripH: Int,
        budget: Budget,
    ): String? {
        data class Nudge(
            val deviation: Double,
            val widthScale: Double,
            val heightScale: Double,
            val topShift: Double,
            val xShift: Double,
        )

        val nudges = ArrayList<Nudge>()
        for (widthScale in doubleArrayOf(1.0, 0.985, 1.015)) {
            for (heightScale in doubleArrayOf(1.0, 1.12)) {
                for (topShift in doubleArrayOf(0.0, -0.2, 0.2)) {
                    for (xShift in doubleArrayOf(0.0, -0.008, 0.008)) {
                        val deviation = abs(widthScale - 1) * 10 + abs(heightScale - 1) * 2 +
                            abs(topShift) + abs(xShift) * 10
                        nudges += Nudge(deviation, widthScale, heightScale, topShift, xShift)
                    }
                }
            }
        }
        nudges.sortBy { it.deviation }
        var tried = 0
        for (nudge in nudges) {
            if (tried >= REFINE_PER_CANDIDATE || budget.fullSamples >= MAX_FULL_SAMPLES) break
            if (nudge.widthScale == 1.0 && nudge.heightScale == 1.0 &&
                nudge.topShift == 0.0 && nudge.xShift == 0.0
            ) {
                continue
            }
            tried++
            val w2 = (stripW * nudge.widthScale).roundToInt()
            val h2 = (stripH * nudge.heightScale).roundToInt()
            if (w2 < WaveCode.PEAKS * 4 || h2 < 16) continue
            val l2 = (left + nudge.xShift * stripW).roundToInt().coerceIn(0, width - w2)
            val t2 = (top + nudge.topShift * stripH).roundToInt().coerceIn(0, height - h2)
            decodeAt(grid, width, height, l2, t2, l2 + w2, t2 + h2, budget)?.let { return it }
        }
        return null
    }

    /** One box's careful attempt: measure the strip, then let the checks judge it. */
    private fun decodeAt(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        budget: Budget,
    ): String? {
        budget.fullSamples++
        val heights = WaveCodeSampler.sample(grid, width, height, left, top, right, bottom)
            ?: return null
        return WaveCode.decode(heights)
    }
}
