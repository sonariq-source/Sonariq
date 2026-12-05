package com.music.sonariq.data.lyrics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [DocumentIdentity]: a lyric document is judged on the identity its
 * own header declares, before its words are believed. These are the
 * wrong-song scenarios at that door — same title, different artist;
 * a live cut filed under a plain title — plus the discipline that a
 * document declaring nothing contradicts nothing.
 */
class DocumentIdentityTest {

    private fun lrc(title: String? = null, artist: String? = null): String = buildString {
        if (title != null) appendLine("[ti:$title]")
        if (artist != null) appendLine("[ar:$artist]")
        appendLine("[00:01.00]the opening line")
        appendLine("[00:05.00]the second line")
    }

    @Test
    fun matchingLrcTagsAreAccepted() {
        val raw = lrc(title = "Blue Sky", artist = "First Singer")
        assertTrue(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
        assertEquals(
            DocumentIdentity.Claim("Blue Sky", "First Singer"),
            DocumentIdentity.claimOf(raw),
        )
    }

    @Test
    fun wrongArtistSameTitleTagsAreRejected() {
        val raw = lrc(title = "Blue Sky", artist = "Second Singer")
        assertFalse(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
    }

    @Test
    fun wrongTitleTagsAreRejected() {
        val raw = lrc(title = "Grey Sky", artist = "First Singer")
        assertFalse(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
    }

    @Test
    fun remasterTaggedTitleIsAccepted() {
        // A remaster declares the same performance under fuller
        // packaging; the version judgement tolerates it.
        val raw = lrc(title = "Blue Sky (Remastered 2011)", artist = "First Singer")
        assertTrue(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
    }

    @Test
    fun liveTaggedTitleIsRejectedForAPlainRequest() {
        val raw = lrc(title = "Blue Sky (Live)", artist = "First Singer")
        assertFalse(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
    }

    @Test
    fun documentWithNoTagsIsAccepted() {
        val raw = "[00:01.00]the opening line\n[00:05.00]the second line"
        assertNull(DocumentIdentity.claimOf(raw))
        assertTrue(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
    }

    @Test
    fun ttmlTitleContradictingIsRejected() {
        val raw = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <head><metadata><ttm:title>Grey Sky</ttm:title></metadata></head>
              <body><div><p begin="1.0" end="5.0">the opening line</p></div></body>
            </tt>
        """.trimIndent()
        assertEquals("Grey Sky", DocumentIdentity.claimOf(raw)?.title)
        assertFalse(DocumentIdentity.accepts(raw, "Blue Sky", "First Singer"))
    }
}
