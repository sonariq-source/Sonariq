package com.music.sonariq.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Finds a wave code in a still picture — a saved share card, a screenshot,
 * a photograph of one — where no guide frame can say where the strip sits.
 *
 * Two passes, cheapest first. A picture shaped like the story card is
 * sampled at the card's own strip rect ([WaveCodeGeometry]'s fractions),
 * which is where a card's code always is. Anything else — and a card
 * whose canonical rect does not read — gets a bounded search: strip boxes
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
     * The canonical pass: a story-shaped picture sampled at the card's
     * strip rect. Null when the picture is not story-shaped, or the rect
     * does not read.
     */
    fun findInCard(grid: FloatArray, width: Int, height: Int): String? {
        if (width <= 0 || height <= 0 || grid.size < width * height) return null
        if (abs(width.toDouble() / height - STORY_ASPECT) > STORY_ASPECT_TOLERANCE) return null
        val left = (WaveCodeGeometry.CARD_STRIP_LEFT_FRACTION * width).roundToInt()
        val top = (WaveCodeGeometry.CARD_STRIP_TOP_FRACTION * height).roundToInt()
        val right = left + (WaveCodeGeometry.CARD_STRIP_WIDTH_FRACTION * width).roundToInt()
        val bottom = top + (WaveCodeGeometry.CARD_STRIP_HEIGHT_FRACTION * height).roundToInt()
        return decodeAt(grid, width, height, left, top, right, bottom)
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
