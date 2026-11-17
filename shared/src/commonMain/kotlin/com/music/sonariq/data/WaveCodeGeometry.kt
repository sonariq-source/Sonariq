package com.music.sonariq.data

import kotlin.math.PI
import kotlin.math.cos

/**
 * Where the wave sits inside its strip, and the curve it follows.
 *
 * One geometry shared by the three readers of a wave code — the share-card
 * painter that draws it, the camera sampler that measures it back, and the
 * tests that draw it in software — so a change here moves all three
 * together and a drawn code can never drift out of the sampler's reach.
 *
 * Coordinates are plain pixels in whatever space the caller works in: x
 * grows right, y grows down, and a peak's point is the TOP of the wave at
 * that peak — the point the sampler finds scanning up from the centre.
 */
object WaveCodeGeometry {

    /**
     * Fraction of the strip's width the soundline glyph holds at the left.
     * The wave area runs from here to [WAVE_END_FRACTION] of the width.
     */
    const val WAVE_START_FRACTION = 0.17

    /** Fraction of the strip's width left clear at the right end of the wave area. */
    const val WAVE_END_FRACTION = 0.03

    /** How far the tallest peak rises above the centre, as a fraction of the strip height. */
    const val AMPLITUDE_FRACTION = 0.40

    // ── The song card's strip, as fractions of the card ──────────────────
    // The story card is 1080×1920, and its painter lays the strip at left
    // 64, top 1624 (1920 less 168 of clearance above the brand foot, less
    // the strip's own 128), 952 wide and 128 tall. The rect is held here
    // as fractions so a picture of the card can be sampled at the same
    // rect at any resolution — see WaveCodePhotoFinder — and the painter
    // reads the fractions back the other way, so the drawn rect and the
    // sampled rect are one rect, not two that happen to agree.

    /** Left edge of the song card's strip, as a fraction of the card's width. */
    const val CARD_STRIP_LEFT_FRACTION = 64.0 / 1080.0

    /** Top edge of the song card's strip, as a fraction of the card's height. */
    const val CARD_STRIP_TOP_FRACTION = 1624.0 / 1920.0

    /** Width of the song card's strip, as a fraction of the card's width. */
    const val CARD_STRIP_WIDTH_FRACTION = 952.0 / 1080.0

    /** Height of the song card's strip, as a fraction of the card's height. */
    const val CARD_STRIP_HEIGHT_FRACTION = 128.0 / 1920.0

    /** The card strip's width over its height — the shape the photo search looks for. */
    const val CARD_STRIP_ASPECT = 952.0 / 128.0

    /** A point on the wave, in the caller's pixel space. */
    data class Point(val x: Double, val y: Double)

    /** The x of peak [index]'s centre within a wave area [waveWidth] wide. */
    fun peakCentreX(index: Int, waveWidth: Double): Double =
        waveWidth * (index + 0.5) / WaveCode.PEAKS

    /**
     * The y of a [level] peak's top within a strip [stripHeight] tall: the
     * peaks ride on the strip's vertical centre and rise [AMPLITUDE_FRACTION]
     * of the height at the top level.
     */
    fun peakTopY(level: Int, stripHeight: Double): Double =
        stripHeight / 2.0 - WaveCode.fraction(level) * AMPLITUDE_FRACTION * stripHeight

    /**
     * The 27 peak points of the wave for [levels], in a wave area
     * [waveWidth] wide inside a strip [stripHeight] tall, relative to the
     * wave area's top-left.
     */
    fun peakPoints(levels: IntArray, waveWidth: Double, stripHeight: Double): List<Point> =
        List(WaveCode.PEAKS) { i ->
            Point(peakCentreX(i, waveWidth), peakTopY(levels[i], stripHeight))
        }

    /**
     * The full curve through the peaks, sampled densely enough to draw or
     * rasterise: flat from the wave area's left edge to the first peak,
     * cosine-interpolated between peaks (the curve passes exactly through
     * every peak point, which is what lets the sampler trust the height it
     * measures at a peak's centre), and flat out to the right edge.
     */
    fun wavePathPoints(
        levels: IntArray,
        waveWidth: Double,
        stripHeight: Double,
        stepsPerSegment: Int = 16,
    ): List<Point> {
        val peaks = peakPoints(levels, waveWidth, stripHeight)
        val points = ArrayList<Point>(WaveCode.PEAKS * stepsPerSegment + 1)
        points += Point(0.0, peaks.first().y)
        for (i in 0 until peaks.lastIndex) {
            val a = peaks[i]
            val b = peaks[i + 1]
            for (s in 1..stepsPerSegment) {
                val t = s.toDouble() / stepsPerSegment
                // Cosine ease: 0 at a, 1 at b, level at both ends.
                val ease = (1.0 - cos(PI * t)) / 2.0
                points += Point(
                    x = a.x + (b.x - a.x) * t,
                    y = a.y + (b.y - a.y) * ease,
                )
            }
        }
        points += Point(waveWidth, peaks.last().y)
        return points
    }
}
