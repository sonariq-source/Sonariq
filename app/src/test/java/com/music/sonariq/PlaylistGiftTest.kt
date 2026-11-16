package com.music.sonariq

import com.music.sonariq.data.model.Song
import com.music.sonariq.data.season.PlaylistGift
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Gift-a-playlist codes: the wrap/unwrap round trip, and the strictness the
 * redeem box relies on — a damaged or foreign code must read as "not a gift
 * code", never as a half-imported playlist.
 */
class PlaylistGiftTest {

    private fun song(id: String, title: String = "Song $id", artist: String = "Artist $id") =
        Song(
            videoId = id,
            title = title,
            artist = artist,
            thumbnailUrl = "https://img.example/$id.jpg",
            durationText = "3:45",
        )

    @Test
    fun `round trip carries title note and songs`() {
        val songs = listOf(song("a1"), song("b2"), song("c3"))
        val code = PlaylistGift.encode("Road Trip", "For the drive home", songs)
        assertTrue(code.startsWith(PlaylistGift.PREFIX))

        val gift = PlaylistGift.decode(code)
        assertEquals("Road Trip", gift?.title)
        assertEquals("For the drive home", gift?.note)
        assertEquals(songs.map { it.videoId }, gift?.songs?.map { it.videoId })
        assertEquals("Song b2", gift?.songs?.get(1)?.title)
        assertEquals("Artist c3", gift?.songs?.get(2)?.artist)
        assertEquals("3:45", gift?.songs?.first()?.durationText)
    }

    @Test
    fun `titles with separator-shaped text survive`() {
        // The payload is length-prefixed, so colons, semicolons and digits in
        // the text itself cannot spoof the framing.
        val tricky = Song(
            videoId = "x9",
            title = "12:34; An:them [v2]",
            artist = "A;B:C",
            thumbnailUrl = null,
            durationText = null,
        )
        val gift = PlaylistGift.decode(PlaylistGift.encode("T:;1", "n;0:te", listOf(tricky)))
        assertEquals("T:;1", gift?.title)
        assertEquals("n;0:te", gift?.note)
        assertEquals("12:34; An:them [v2]", gift?.songs?.first()?.title)
        assertEquals("A;B:C", gift?.songs?.first()?.artist)
        assertNull(gift?.songs?.first()?.thumbnailUrl)
    }

    @Test
    fun `foreign and damaged codes are refused`() {
        assertNull(PlaylistGift.decode(""))
        assertNull(PlaylistGift.decode("hello"))
        assertNull(PlaylistGift.decode("SQG2.something"))
        assertNull(PlaylistGift.decode("SQG1.!!!not-base64!!!"))
        val code = PlaylistGift.encode("Mix", "", listOf(song("a1")))
        // A truncated paste loses the tail of the payload.
        assertNull(PlaylistGift.decode(code.dropLast(6)))
        // Extra trailing content after a valid payload is damage, not a gift.
        assertNull(PlaylistGift.decode(code + "AAAA"))
    }

    @Test
    fun `a code with no songs or no title is refused`() {
        assertNull(PlaylistGift.decode(PlaylistGift.encode("Mix", "", emptyList())))
        assertNull(PlaylistGift.decode(PlaylistGift.encode("  ", "", listOf(song("a1")))))
    }

    @Test
    fun `oversized playlists are trimmed to fit the code cap`() {
        val many = (1..200).map { i ->
            Song(
                videoId = "video-$i",
                title = "A very long song title that keeps going number $i with extra words",
                artist = "Some artist with a long name $i",
                thumbnailUrl = "https://img.example/some/fairly/long/path/$i.jpg",
                durationText = "12:34",
            )
        }
        val code = PlaylistGift.encode("Big", "", many)
        assertTrue(code.length <= PlaylistGift.MAX_CODE_CHARS)
        val wrapped = PlaylistGift.wrappedCount("Big", "", many)
        assertTrue(wrapped < many.size)
        assertEquals(wrapped, PlaylistGift.decode(code)?.songs?.size)
    }
}
