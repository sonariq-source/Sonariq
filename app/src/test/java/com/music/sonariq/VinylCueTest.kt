package com.music.sonariq

import com.music.sonariq.playback.VinylCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The cue lever's state rules: the needle is a reading of the playback
 * state, the handle only ever toggles playback, and no event sequence
 * can leave the needle in the groove while playback is stopped.
 */
class VinylCueTest {

    @Test
    fun handleOutPauses() {
        // Playing, needle in: a handle tap stops playback...
        val playing = VinylCue.playingAfter(VinylCue.Event.HANDLE_TAP, isPlaying = true)
        assertFalse(playing)
        // ...and the needle reads out.
        assertEquals(VinylCue.Needle.OUT, VinylCue.needle(playing, panelParked = false))
    }

    @Test
    fun handleInResumes() {
        // Paused, needle out: a handle tap starts playback...
        val playing = VinylCue.playingAfter(VinylCue.Event.HANDLE_TAP, isPlaying = false)
        assertTrue(playing)
        // ...and the needle drops in.
        assertEquals(VinylCue.Needle.IN, VinylCue.needle(playing, panelParked = false))
    }

    @Test
    fun externalPauseParks() {
        // A pause from the transport (or a tap on the disc) parks the
        // arm exactly as the handle would.
        val playing = VinylCue.playingAfter(VinylCue.Event.PAUSE, isPlaying = true)
        assertFalse(playing)
        assertEquals(VinylCue.Needle.OUT, VinylCue.needle(playing, panelParked = false))
    }

    @Test
    fun trackChangeWhileOutStaysOut() {
        // Needle out (paused): the track changing under it must not
        // drop it back in.
        val playing = VinylCue.playingAfter(VinylCue.Event.TRACK_CHANGE, isPlaying = false)
        assertFalse(playing)
        assertEquals(VinylCue.Needle.OUT, VinylCue.needle(playing, panelParked = false))
    }

    @Test
    fun seekWhileOutKeepsArmOut() {
        val playing = VinylCue.playingAfter(VinylCue.Event.SEEK, isPlaying = false)
        assertFalse(playing)
        assertEquals(VinylCue.Needle.OUT, VinylCue.needle(playing, panelParked = false))
    }

    @Test
    fun trackChangeAndSeekWhilePlayingKeepNeedleIn() {
        assertTrue(VinylCue.needleIn(
            VinylCue.playingAfter(VinylCue.Event.TRACK_CHANGE, isPlaying = true),
            panelParked = false,
        ))
        assertTrue(VinylCue.needleIn(
            VinylCue.playingAfter(VinylCue.Event.SEEK, isPlaying = true),
            panelParked = false,
        ))
    }

    @Test
    fun panelParkReadsOutEvenWhilePlaying() {
        // A panel over the scene parks the arm; the needle reads out
        // whatever the transport says, and the handle still just
        // toggles playback underneath it.
        assertEquals(VinylCue.Needle.OUT, VinylCue.needle(isPlaying = true, panelParked = true))
        val playing = VinylCue.playingAfter(VinylCue.Event.HANDLE_TAP, isPlaying = false)
        assertTrue(playing)
        assertEquals(VinylCue.Needle.OUT, VinylCue.needle(playing, panelParked = true))
    }

    @Test
    fun noEventSequenceLeavesNeedleInWhileStopped() {
        // Every combination of state and event: the needle may only
        // read IN over a playing state.
        for (playing in listOf(false, true)) {
            for (parked in listOf(false, true)) {
                for (event in VinylCue.Event.entries) {
                    val after = VinylCue.playingAfter(event, playing)
                    if (VinylCue.needleIn(after, parked)) {
                        assertTrue(
                            "needle IN while stopped after $event (was playing=$playing, parked=$parked)",
                            after,
                        )
                    }
                }
            }
        }
    }

    @Test
    fun leverTravelsThirtyDegreesWithTheSwing() {
        assertEquals(-15f, VinylCue.leverAngleDegrees(0f), 0.001f)
        assertEquals(0f, VinylCue.leverAngleDegrees(0.5f), 0.001f)
        assertEquals(15f, VinylCue.leverAngleDegrees(1f), 0.001f)
        // Out-of-range swings clamp to the lever's end stops.
        assertEquals(-15f, VinylCue.leverAngleDegrees(-0.5f), 0.001f)
        assertEquals(15f, VinylCue.leverAngleDegrees(1.5f), 0.001f)
    }

    @Test
    fun leverPointsOutwardAlongThePivotDirection() {
        // The pivot sits up and to the right of the centre, so the
        // paddle's rest direction points up-right: negative degrees.
        val direction = VinylCue.leverBaseDirectionDegrees()
        assertTrue(direction < 0f)
        assertTrue(direction > -90f)
    }
}
