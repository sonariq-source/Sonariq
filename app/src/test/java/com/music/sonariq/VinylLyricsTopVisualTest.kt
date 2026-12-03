package com.music.sonariq

import com.music.sonariq.playback.VinylMath
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The pure view selection behind the portrait vinyl player's top slot:
 * only the clean lyrics view — portrait, lyrics open, queue closed —
 * swaps the record for the track's square artwork. Every other shape
 * keeps the record.
 */
class VinylLyricsTopVisualTest {

    private fun visual(
        landscape: Boolean,
        lyricsOpen: Boolean,
        queueOpen: Boolean,
    ): VinylMath.LyricsTopVisual =
        VinylMath.lyricsTopVisual(landscape, lyricsOpen, queueOpen)

    @Test
    fun portraitLyricsNoQueueIsSquareArtwork() {
        assertEquals(
            VinylMath.LyricsTopVisual.SQUARE_ARTWORK,
            visual(landscape = false, lyricsOpen = true, queueOpen = false),
        )
    }

    @Test
    fun portraitQueueOnlyIsRecord() {
        assertEquals(
            VinylMath.LyricsTopVisual.RECORD,
            visual(landscape = false, lyricsOpen = false, queueOpen = true),
        )
    }

    @Test
    fun portraitNeitherPanelIsRecord() {
        assertEquals(
            VinylMath.LyricsTopVisual.RECORD,
            visual(landscape = false, lyricsOpen = false, queueOpen = false),
        )
    }

    @Test
    fun portraitBothPanelsIsRecord() {
        assertEquals(
            VinylMath.LyricsTopVisual.RECORD,
            visual(landscape = false, lyricsOpen = true, queueOpen = true),
        )
    }

    @Test
    fun landscapeLyricsIsRecord() {
        assertEquals(
            VinylMath.LyricsTopVisual.RECORD,
            visual(landscape = true, lyricsOpen = true, queueOpen = false),
        )
    }

    @Test
    fun landscapeNeitherPanelIsRecord() {
        assertEquals(
            VinylMath.LyricsTopVisual.RECORD,
            visual(landscape = true, lyricsOpen = false, queueOpen = false),
        )
    }
}
