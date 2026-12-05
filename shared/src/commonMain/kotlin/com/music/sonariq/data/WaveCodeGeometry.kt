package com.music.sonariq.data

/**
 * Where the bars sit inside a code's strip, and how tall each one stands.
 *
 * One geometry shared by the three readers of a code — the share-card
 * painter that draws it, the sampler that measures it back, and the tests
 * that draw it in software — so a change here moves all three together
 * and a drawn code can never drift out of the sampler's reach.
 *
 * The strip carries [WaveCode.PEAKS] bars, one per peak, standing on a
 * shared baseline near the strip's foot. A bar's height above the
 * baseline is its peak's height — the same numbers [WaveCode] encodes
 * and decodes — so the data the bars carry is the data the wave line
 * carried before them, unchanged.
 *
 * Coordinates are plain pixels in whatever space the caller works in:
 * x grows right, y grows down, and a bar's top is the point the sampler
 * finds scanning down its column.
 */
object WaveCodeGeometry {

    /**
     * Fraction of the strip's width the soundline glyph holds at the left.
     * The bars area runs from here to [BARS_END_FRACTION] of the width.
     */
    const val BARS_START_FRACTION = 0.17

    /** Fraction of the strip's width left clear at the right end of the bars area. */
    const val BARS_END_FRACTION = 0.03

    /** Where the bars stand: their bottoms sit this far down the strip. */
    const val BASELINE_FRACTION = 0.84

    /** The tallest bar's height (the top level), as a fraction of the strip height. */
    const val MAX_BAR_FRACTION = 0.68

    /** A bar's width, as a fraction of the slot one peak owns. */
    const val BAR_WIDTH_FRACTION = 0.55

    // ── The cards' strips, as fractions of the card ──────────────────────
    // The story cards are 1080×1920, and both painters lay the strip at
    // left 64, 952 wide and 128 tall — but not at the same height. The
    // song card's strip sits under its title block at top 1496 (bottom
    // 1624); the lyrics card's sits above its sleeve credit at top 1412
    // (bottom 1540). Both bottoms are above 86% of the frame: a story
    // editor's chrome covers the foot of a card it is handed, and a code
    // at the very foot is a code nobody sees. The rects are held here as
    // fractions so a picture of either card can be sampled at the same
    // rect at any resolution — see WaveCodePhotoFinder — and the painters
    // read the fractions back the other way (the song painter directly,
    // the lyrics painter through the sizing its top falls out of), so the
    // drawn rects and the sampled rects are the same rects, not pairs
    // that happen to agree.

    /** Left edge of a card's strip, as a fraction of the card's width. */
    const val CARD_STRIP_LEFT_FRACTION = 64.0 / 1080.0

    /** Top edge of the song card's strip, as a fraction of the card's height. */
    const val CARD_STRIP_TOP_FRACTION = 1496.0 / 1920.0

    /** Top edge of the lyrics card's strip, as a fraction of the card's height. */
    const val LYRICS_CARD_STRIP_TOP_FRACTION = 1412.0 / 1920.0

    /** Width of a card's strip, as a fraction of the card's width. */
    const val CARD_STRIP_WIDTH_FRACTION = 952.0 / 1080.0

    /** Height of a card's strip, as a fraction of the card's height. */
    const val CARD_STRIP_HEIGHT_FRACTION = 128.0 / 1920.0

    /** The card strip's width over its height — the shape the photo search looks for. */
    const val CARD_STRIP_ASPECT = 952.0 / 128.0

    /** One card's strip rect, as fractions of that card (left, top, width, height). */
    data class CardStripRect(
        val left: Double,
        val top: Double,
        val width: Double,
        val height: Double,
    )

    /**
     * Every canonical strip rect a 9:16 picture can carry — the song
     * card's, then the lyrics card's. The photo finder tries each in turn
     * before it falls back to searching.
     */
    val CARD_STRIPS: List<CardStripRect> = listOf(
        CardStripRect(
            CARD_STRIP_LEFT_FRACTION,
            CARD_STRIP_TOP_FRACTION,
            CARD_STRIP_WIDTH_FRACTION,
            CARD_STRIP_HEIGHT_FRACTION,
        ),
        CardStripRect(
            CARD_STRIP_LEFT_FRACTION,
            LYRICS_CARD_STRIP_TOP_FRACTION,
            CARD_STRIP_WIDTH_FRACTION,
            CARD_STRIP_HEIGHT_FRACTION,
        ),
    )

    /** The x of peak [index]'s centre within a bars area [barsWidth] wide. */
    fun peakCentreX(index: Int, barsWidth: Double): Double =
        barsWidth * (index + 0.5) / WaveCode.PEAKS

    /** The width one peak's slot owns within a bars area [barsWidth] wide. */
    fun slotWidth(barsWidth: Double): Double = barsWidth / WaveCode.PEAKS

    /** The drawn width of one bar within a bars area [barsWidth] wide. */
    fun barWidth(barsWidth: Double): Double = slotWidth(barsWidth) * BAR_WIDTH_FRACTION

    /**
     * The y of a [level] bar's top within a strip [stripHeight] tall: the
     * bar rises from the baseline by its peak's fraction of the tallest
     * bar's height.
     */
    fun barTopY(level: Int, stripHeight: Double): Double =
        (BASELINE_FRACTION - WaveCode.fraction(level) * MAX_BAR_FRACTION) * stripHeight

    /** The y of the baseline — every bar's bottom — within a strip [stripHeight] tall. */
    fun barBottomY(stripHeight: Double): Double = BASELINE_FRACTION * stripHeight
}
