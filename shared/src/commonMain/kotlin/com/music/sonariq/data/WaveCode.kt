package com.music.sonariq.data

import kotlin.math.roundToInt

/**
 * The wave code: a song id written as the peak heights of one continuous
 * wave line, the strip drawn at the foot of every song share card.
 *
 * A video id is 11 symbols from a 64-symbol alphabet — a 66-bit value. The
 * wave carries it as base-8 digits, one per peak:
 *
 * - peak 0: a sync peak at the maximum level (7), peak 1: a sync peak at
 *   the minimum (0). The pair anchors the scale, so a code read from a
 *   photograph — brighter, darker, nearer, farther — normalises against
 *   its own two references instead of any absolute height.
 * - peak 2: the type digit. 1 means a song; other types are refused here
 *   rather than half-read.
 * - peaks 3..24: the 66-bit value, big-endian base-8 (22 digits — each id
 *   symbol is exactly two digits, 6 bits apiece).
 * - peaks 25..26: a checksum over the 23 type-and-payload digits, each
 *   weighted by its 1-based position, mod 64, as two base-8 digits.
 *
 * Decoding is all-or-nothing: any failed check returns null. A code that
 * almost reads is a wrong song waiting to happen, so nothing here guesses.
 */
object WaveCode {

    /** Peaks in one code, sync pair included. */
    const val PEAKS = 27

    /** The type digit a song carries. */
    private const val TYPE_SONG = 1

    /** Payload digits: 22 base-8 digits hold the 66 bits exactly. */
    private const val PAYLOAD_DIGITS = 22

    /** Type + payload: the digits the checksum runs over. */
    private const val CHECKED_DIGITS = 1 + PAYLOAD_DIGITS

    /** The 64 id symbols, in value order: a symbol's index is its 6 bits. */
    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private const val ID_LENGTH = 11
    private const val MAX_LEVEL = 7

    /** Height fraction of the lowest level — the wave never touches its centre line. */
    private const val MIN_FRACTION = 0.22

    /** Height fraction span across levels 0..7. */
    private const val FRACTION_SPAN = 0.78

    /** The height fraction a [level] peak rises to, 0.22 at level 0 to 1.0 at 7. */
    fun fraction(level: Int): Double = MIN_FRACTION + (level / MAX_LEVEL.toDouble()) * FRACTION_SPAN

    /**
     * The 27 peak levels [videoId] encodes to, or null when [videoId] is not
     * an 11-symbol id over the alphabet.
     */
    fun encode(videoId: String): IntArray? {
        if (videoId.length != ID_LENGTH) return null
        val digits = IntArray(CHECKED_DIGITS)
        digits[0] = TYPE_SONG
        for (i in 0 until ID_LENGTH) {
            val value = ALPHABET.indexOf(videoId[i])
            if (value < 0) return null
            // One symbol is 6 bits: exactly two base-8 digits, high first.
            digits[1 + i * 2] = value shr 3
            digits[2 + i * 2] = value and MAX_LEVEL
        }
        val check = checksum(digits)
        val levels = IntArray(PEAKS)
        levels[0] = MAX_LEVEL
        levels[1] = 0
        for (i in 0 until CHECKED_DIGITS) levels[2 + i] = digits[i]
        levels[25] = check shr 3
        levels[26] = check and MAX_LEVEL
        return levels
    }

    /** The 27 peak height fractions [videoId] encodes to, or null as [encode]. */
    fun heightsFor(videoId: String): DoubleArray? =
        encode(videoId)?.let { levels -> DoubleArray(PEAKS) { fraction(levels[it]) } }

    /**
     * The song id in a measured set of 27 peak heights, or null when the
     * heights are not a readable song code.
     *
     * The heights may sit on any scale and any baseline the sync pair can
     * correct: each height is normalised through peaks 0 and 1 before it is
     * quantised to a level, so an affine change to every height (a photo
     * taken closer, a brighter screen) decodes to the same id.
     */
    fun decode(heights: DoubleArray): String? {
        if (heights.size != PEAKS) return null
        if (heights.any { it.isNaN() || it.isInfinite() }) return null
        val max = heights[0]
        val min = heights[1]
        // The sync pair must stand clearly apart, or there is no scale to
        // read the rest against.
        if (max - min <= 0.25 * max) return null
        val step = FRACTION_SPAN / MAX_LEVEL
        val levels = IntArray(PEAKS)
        for (i in 0 until PEAKS) {
            val f = MIN_FRACTION + (heights[i] - min) * FRACTION_SPAN / (max - min)
            val level = ((f - MIN_FRACTION) / step).roundToInt()
            if (level !in 0..MAX_LEVEL) return null
            levels[i] = level
        }
        if (levels[0] != MAX_LEVEL || levels[1] != 0) return null
        val digits = IntArray(CHECKED_DIGITS) { levels[2 + it] }
        if (digits[0] != TYPE_SONG) return null
        val carried = (levels[25] shl 3) or levels[26]
        if (carried != checksum(digits)) return null
        val id = StringBuilder(ID_LENGTH)
        for (i in 0 until ID_LENGTH) {
            val value = (digits[1 + i * 2] shl 3) or digits[2 + i * 2]
            id.append(ALPHABET[value])
        }
        return id.toString()
    }

    /** Position-weighted sum of the type-and-payload digits, mod 64. */
    private fun checksum(digits: IntArray): Int {
        var sum = 0
        for (i in digits.indices) sum += digits[i] * (i + 1)
        return sum % 64
    }
}
