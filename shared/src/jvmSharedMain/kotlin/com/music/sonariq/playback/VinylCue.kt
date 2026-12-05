package com.music.sonariq.playback

import kotlin.math.atan2

/**
 * The pure state of the landscape turntable's cue lever: the handle by
 * the tonearm pivot that drops the needle into the groove or lifts it
 * back to its rest, the way the cueing lever on a real deck does.
 *
 * The needle has no life of its own — it is a reading of the playback
 * state, never a second state that could disagree with it. The needle
 * rides the groove exactly while playback runs and no panel has parked
 * the arm; every other moment it rests out. The handle's one job is to
 * toggle playback, so the arm, the lever and the transport can never
 * tell different stories. Kept free of any UI so the transitions can be
 * pinned by unit tests.
 */
object VinylCue {

    /** Where the needle rests: in the groove, or out on its rest. */
    enum class Needle { IN, OUT }

    /** The events that can reach the needle. */
    enum class Event { HANDLE_TAP, PLAY, PAUSE, TRACK_CHANGE, SEEK }

    /**
     * The needle's place for a playback state: in the groove only while
     * playback runs and no panel has parked the arm. A parked arm (a
     * panel open over the scene) reads OUT whatever playback does.
     */
    fun needle(isPlaying: Boolean, panelParked: Boolean): Needle =
        if (isPlaying && !panelParked) Needle.IN else Needle.OUT

    /** Whether the needle rides the groove for a playback state. */
    fun needleIn(isPlaying: Boolean, panelParked: Boolean): Boolean =
        needle(isPlaying, panelParked) == Needle.IN

    /**
     * The playing state after [event]. Only the play/pause events move
     * playback: the handle toggles it, the transport sets it. A track
     * change or a seek never starts or stops playback on its own — so a
     * needle lifted out stays out across track changes and seeks until
     * something plays again.
     */
    fun playingAfter(event: Event, isPlaying: Boolean): Boolean = when (event) {
        Event.HANDLE_TAP -> !isPlaying
        Event.PLAY -> true
        Event.PAUSE -> false
        Event.TRACK_CHANGE, Event.SEEK -> isPlaying
    }

    /** The lever's resting angle, needle out: degrees from its centre. */
    const val LEVER_OUT_DEGREES: Float = -15f

    /** The lever's dropped angle, needle in: degrees from its centre. */
    const val LEVER_IN_DEGREES: Float = 15f

    /**
     * The lever's drawn angle for an arm swing of [swing] (0 parked,
     * 1 riding the groove): the lever travels its thirty degrees in
     * step with the arm it cues, so the two always agree.
     */
    fun leverAngleDegrees(swing: Float): Float {
        val t = swing.coerceIn(0f, 1f)
        return LEVER_OUT_DEGREES + (LEVER_IN_DEGREES - LEVER_OUT_DEGREES) * t
    }

    /**
     * The direction the lever's paddle points from the pivot, in
     * degrees: outward along the pivot's own direction from the disc
     * centre, the way a real cue lever sits beside its arm's base.
     */
    fun leverBaseDirectionDegrees(): Float {
        val degrees = atan2(
            VinylMath.PIVOT_Y_FRACTION.toDouble(),
            VinylMath.PIVOT_X_FRACTION.toDouble(),
        ) * 180.0 / kotlin.math.PI
        return degrees.toFloat()
    }
}
