package com.music.sonariq

import com.music.sonariq.data.lyrics.AutoOffsetSource
import com.music.sonariq.data.lyrics.LyricsAutoOffset
import com.music.sonariq.download.vocalStoreAllowed
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The precedence between the two auto-offset measurements sharing one
 * record slot: the AI measurement, made from transcribed words, wins
 * over the vocal-envelope one for the same lines — and only for the
 * same lines.
 */
class VocalSyncStoreTest {

    private val fingerprint = "a".repeat(64)
    private val otherFingerprint = "b".repeat(64)

    private fun record(source: AutoOffsetSource, print: String = fingerprint) =
        LyricsAutoOffset(offsetMs = 300, fingerprint = print, source = source)

    @Test
    fun `stores where nothing exists yet`() {
        assertTrue(vocalStoreAllowed(null, fingerprint))
    }

    @Test
    fun `never displaces an ai record for the same lines`() {
        assertFalse(vocalStoreAllowed(record(AutoOffsetSource.AI), fingerprint))
    }

    @Test
    fun `replaces an ai record measured against different lines`() {
        assertTrue(vocalStoreAllowed(record(AutoOffsetSource.AI, otherFingerprint), fingerprint))
    }

    @Test
    fun `refreshes a vocal record for the same lines`() {
        assertTrue(vocalStoreAllowed(record(AutoOffsetSource.VOCAL), fingerprint))
    }

    @Test
    fun `replaces a vocal record measured against different lines`() {
        assertTrue(vocalStoreAllowed(record(AutoOffsetSource.VOCAL, otherFingerprint), fingerprint))
    }
}
