package com.music.sonariq.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * [PaxSenix.parseLrcGet]: the general endpoint answers with several
 * documents, each naming the song it belongs to. A document naming a
 * different song is excluded from the selection outright — not merely
 * outscored — and when every document names a stranger, the answer is
 * a miss rather than the least-wrong song's words.
 */
class PaxSenixIdentityTest {

    private val wrongDocument =
        """{"name":"Wrong Song","artistName":"Other Singer",""" +
            """"lyrics":"[00:01.00]a stranger's opening line\n[00:05.00]a stranger's second line"}"""

    private val rightDocument =
        """{"name":"Right Song","artistName":"Right Singer",""" +
            """"lyrics":"[00:01.00]the right opening line\n[00:05.00]the right second line"}"""

    private val anotherWrongDocument =
        """{"name":"Another Song","artistName":"Third Singer",""" +
            """"lyrics":"[00:01.00]yet another opening line\n[00:05.00]yet another second line"}"""

    @Test
    fun parseLrcGetSelectsTheDocumentNamingTheRequestedSong() {
        val raw = """{"lyrics":[$wrongDocument,$rightDocument]}"""
        val lines = PaxSenix.parseLrcGet(raw, "Right Song", "Right Singer", 180_000)
        assertNotNull(lines)
        assertEquals(
            listOf("the right opening line", "the right second line"),
            lines.map { it.text },
        )
    }

    @Test
    fun parseLrcGetIsAMissWhenEveryDocumentNamesAnotherSong() {
        val raw = """{"lyrics":[$wrongDocument,$anotherWrongDocument]}"""
        assertNull(PaxSenix.parseLrcGet(raw, "Right Song", "Right Singer", 180_000))
    }
}
