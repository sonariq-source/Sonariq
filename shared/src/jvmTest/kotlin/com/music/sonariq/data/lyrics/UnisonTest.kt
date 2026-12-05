package com.music.sonariq.data.lyrics

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [Unison.entryAccepted]: a contributed entry is judged on the names it
 * carries before its words are believed — a carried name that
 * contradicts the track refuses it, a blank one judges nothing.
 */
class UnisonTest {

    private fun entry(song: String?, artist: String?) = Unison.Entry(
        song = song,
        artist = artist,
        lyrics = "[00:01.00]the opening line",
        format = "lrc",
        syncType = "linesync",
    )

    @Test
    fun matchingEntryIsAccepted() {
        assertTrue(
            Unison.entryAccepted(
                entry("Blue Sky", "First Singer"),
                title = "Blue Sky",
                artist = "First Singer",
            ),
        )
    }

    @Test
    fun wrongArtistEntryIsRejected() {
        assertFalse(
            Unison.entryAccepted(
                entry("Blue Sky", "Second Singer"),
                title = "Blue Sky",
                artist = "First Singer",
            ),
        )
    }

    @Test
    fun wrongTitleEntryIsRejected() {
        assertFalse(
            Unison.entryAccepted(
                entry("Grey Sky", "First Singer"),
                title = "Blue Sky",
                artist = "First Singer",
            ),
        )
    }

    @Test
    fun blankNamesAreAccepted() {
        // An entry naming nothing contradicts nothing.
        assertTrue(
            Unison.entryAccepted(
                entry(null, null),
                title = "Blue Sky",
                artist = "First Singer",
            ),
        )
        assertTrue(
            Unison.entryAccepted(
                entry("", "  "),
                title = "Blue Sky",
                artist = "First Singer",
            ),
        )
    }
}
