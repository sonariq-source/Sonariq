package com.music.sonariq.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Tests for [LyricWord.fillFractionAt]: the word's fill as a fraction, stated
 * once in the data layer. It is [LyricWord.charsSungAt] as a share of the
 * word, so the pacing pinned here is the sweep's own — linear for an unsplit
 * word, syllable by syllable for a split one, resting on a boundary through
 * a pause — plus the one case a character count cannot state: a word with
 * no honest duration fills discretely, all at its stamp.
 */
class LyricWordFillFractionTest {

    @Test
    fun `unsplit word fills linearly over its own span`() {
        val word = LyricWord(1_000, 2_000, "word")
        assertEquals(0f, word.fillFractionAt(999))
        assertEquals(0f, word.fillFractionAt(1_000))
        assertEquals(0.25f, word.fillFractionAt(1_250), 0.001f)
        assertEquals(0.5f, word.fillFractionAt(1_500), 0.001f)
        assertEquals(1f, word.fillFractionAt(2_000))
        assertEquals(1f, word.fillFractionAt(2_001))
    }

    @Test
    fun `fraction clamps far outside the span`() {
        val word = LyricWord(1_000, 2_000, "word")
        assertEquals(0f, word.fillFractionAt(-5_000))
        assertEquals(0f, word.fillFractionAt(Long.MIN_VALUE / 2))
        // Long past this word — past where a following line would have
        // started, too — the word stays simply done.
        assertEquals(1f, word.fillFractionAt(600_000))
    }

    @Test
    fun `syllables pace the fraction by their own spans and shares`() {
        // "enough" split the way a TTML provider splits it: "e" (one of the
        // word's six letters) sung over 31839-31996, "nough" held over
        // 31996-32529. Uneven in both time and letters, so a linear wipe
        // across the whole word would disagree with every point below.
        val word = LyricWord(
            31_839, 32_529, "enough",
            listOf(
                LyricSyllable(31_839, 31_996, 0, 1),
                LyricSyllable(31_996, 32_529, 1, 6),
            ),
        )
        // Mid first syllable: half of one letter of six.
        assertEquals(0.5f / 6f, word.fillFractionAt(31_917), 0.01f)
        // Exactly on the boundary: exactly the first syllable's share.
        assertEquals(1f / 6f, word.fillFractionAt(31_996))
        // Mid second syllable: "e" plus half of "nough".
        assertEquals(3.5f / 6f, word.fillFractionAt(32_262), 0.01f)
    }

    @Test
    fun `fraction rests at a syllable's share through a gap before the next`() {
        // "hel" sung over 1000-1200, then a pause, then "lo" over 1600-2000.
        val word = LyricWord(
            1_000, 2_000, "hello",
            listOf(
                LyricSyllable(1_000, 1_200, 0, 3),
                LyricSyllable(1_600, 2_000, 3, 5),
            ),
        )
        // Mid first syllable: half of its three letters, of five.
        assertEquals(1.5f / 5f, word.fillFractionAt(1_100), 0.001f)
        // From the first syllable's end until the second one starts, the
        // fraction holds at the completed share — it does not creep into
        // "lo" early.
        assertEquals(3f / 5f, word.fillFractionAt(1_200))
        assertEquals(3f / 5f, word.fillFractionAt(1_400))
        assertEquals(3f / 5f, word.fillFractionAt(1_599))
        // Mid second syllable it is on the move again.
        assertEquals(4f / 5f, word.fillFractionAt(1_800), 0.001f)
    }

    @Test
    fun `word with no duration fills discretely at its stamp`() {
        val atOnce = LyricWord(1_000, 1_000, "word")
        assertEquals(0f, atOnce.fillFractionAt(999))
        assertEquals(1f, atOnce.fillFractionAt(1_000))
        assertEquals(1f, atOnce.fillFractionAt(1_001))

        // An end stamped before its start is no more a span than an equal
        // one: still unsung before the start, sung from it, and nothing in
        // between is a fraction of anything.
        val backwards = LyricWord(2_000, 1_000, "word")
        assertEquals(0f, backwards.fillFractionAt(1_500))
        assertEquals(0f, backwards.fillFractionAt(1_999))
        assertEquals(1f, backwards.fillFractionAt(2_000))
        assertEquals(1f, backwards.fillFractionAt(5_000))
    }

    @Test
    fun `partial syllables follow the count's own fall-through`() {
        // Only the first half of the word carries a syllable. That is all
        // the fraction promises here: the syllable paces its own letters,
        // and past the last syllable listed the count falls through to the
        // whole word, so the fraction does too.
        val word = LyricWord(
            1_000, 2_000, "abcd",
            listOf(LyricSyllable(1_000, 1_500, 0, 2)),
        )
        assertEquals(0.25f, word.fillFractionAt(1_250), 0.001f)
        assertEquals(1f, word.fillFractionAt(1_750))
    }

    @Test
    fun `empty word reads its fraction off its span and counts nothing`() {
        val word = LyricWord(1_000, 2_000, "")
        assertEquals(0f, word.fillFractionAt(1_000))
        assertEquals(0.5f, word.fillFractionAt(1_500), 0.001f)
        assertEquals(1f, word.fillFractionAt(2_000))
        // There are no letters to sing, at any point.
        assertEquals(0f, word.charsSungAt(1_500))
        assertEquals(0f, word.charsSungAt(2_000))
    }
}
