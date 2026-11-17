package com.music.sonariq.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Finds a wave code in a still picture — a saved share card, a screenshot,
 * a photograph of one — where no guide frame can say where the strip sits.
 *
 * Two passes, cheapest first. A picture shaped like a story card is
 * sampled at the cards' own strip rects ([WaveCodeGeometry.CARD_STRIPS] —
 * the song card's and the lyrics card's, which sit at different heights),
 * one of which is where a card's code always is. Anything else — and a
 * card whose canonical rects do not read — gets a bounded search: strip boxes
 * of the card strip's shape at a lattice of widths, tops and sideways
 * offsets, each measured by [WaveCodeSampler] and believed only when
 * [WaveCode.decode]'s checks agree. The lattice is a few hundred boxes at
 * most, so a full pass over a phone-sized picture stays quick, and a
 * picture holding no code costs that pass and returns null.
 */
object WaveCodePhotoFinder {

    /** The story card's shape, and how close a picture must be to earn the canonical pass. */
    private const val STORY_ASPECT = 9.0 / 16.0
    private const val STORY_ASPECT_TOLERANCE = 0.03

    /** The search lattice's ends: strip widths and strip tops, as fractions of the picture. */
    private const val FIRST_WIDTH = 0.50
    private const val LAST_WIDTH = 0.96
    private const val WIDTH_STEP = 0.08
    private const val FIRST_TOP = 0.30
    private const val LAST_TOP = 0.96
    private const val TOP_STEP = 0.04

    /** Sideways offsets from centred, as fractions of the picture's width. */
    private val X_OFFSETS = doubleArrayOf(0.0, -0.10, 0.10)

    /** No picture, however suggestive, gets more attempts than this. */
    private const val MAX_ATTEMPTS = 400

    /**
     * The song id in the [width]×[height] row-major luminance [grid]
     * (values 0..1), or null when no readable code is in it.
     */
    fun find(grid: FloatArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        findInCard(grid, width, height)?.let { return it }
        return search(grid, width, height)
    }

    /**
     * The canonical pass: a story-shaped picture sampled at each card's
     * strip rect in turn — the song card's first, then the lyrics card's.
     * Null when the picture is not story-shaped, or no rect reads.
     */
    fun findInCard(grid: FloatArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        if (abs(width.toDouble() / height - STORY_ASPECT) > STORY_ASPECT_TOLERANCE) return null
        for (rect in WaveCodeGeometry.CARD_STRIPS) {
            val left = (rect.left * width).roundToInt()
            val top = (rect.top * height).roundToInt()
            val right = left + (rect.width * width).roundToInt()
            val bottom = top + (rect.height * height).roundToInt()
            decodeAt(grid, width, height, left, top, right, bottom)?.let { return it }
        }
        return null
    }

    /** The bounded search over the lattice of strip boxes, first full read wins. */
    private fun search(grid: FloatArray, width: Int, height: Int): String? {
        var attempts = 0
        for (widthFraction in fractions(FIRST_WIDTH, LAST_WIDTH, WIDTH_STEP)) {
            val stripW = (widthFraction * width).roundToInt()
            val stripH = (stripW / WaveCodeGeometry.CARD_STRIP_ASPECT).roundToInt()
            if (stripW < WaveCode.PEAKS * 4 || stripH < 16 || stripH > height) continue
            val centred = (width - stripW) / 2
            for (topFraction in fractions(FIRST_TOP, LAST_TOP, TOP_STEP)) {
                val top = (topFraction * height).roundToInt()
                if (top + stripH > height) continue
                for (offsetFraction in X_OFFSETS) {
                    val left = (centred + offsetFraction * width).roundToInt()
                        .coerceIn(0, width - stripW)
                    if (++attempts > MAX_ATTEMPTS) return null
                    decodeAt(grid, width, height, left, top, left + stripW, top + stripH)
                        ?.let { return it }
                }
            }
        }
        return null
    }

    /** [first], then by [step] while short of [last], then [last] itself. */
    private fun fractions(first: Double, last: Double, step: Double): List<Double> {
        val out = ArrayList<Double>()
        var f = first
        while (f < last) {
            out += f
            f += step
        }
        out += last
        return out
    }

    /** One box's attempt: measure the strip, then let the checks judge it. */
    private fun decodeAt(
        grid: FloatArray,
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
    ): String? {
        val heights = WaveCodeSampler.sample(grid, width, height, left, top, right, bottom)
            ?: return null
        return WaveCode.decode(heights)
    }
}
