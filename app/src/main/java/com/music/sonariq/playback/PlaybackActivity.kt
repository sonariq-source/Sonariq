package com.music.sonariq.playback

import android.os.SystemClock

/**
 * Whether the foreground owns the device right now, for the background
 * work that must not compete with it: lyrics warmup and prefetch, and AI
 * lyrics measurement for tracks nobody is waiting on.
 *
 * [isPlaying] is written by PlaybackService's player listener, the one
 * place that knows. Interaction is stamped by MainActivity on touch, and
 * counts as active for a short window afterwards — a listener scrolling
 * and tapping is interacting even between touches. The decision itself
 * (defer while either holds) is the shared, unit-tested
 * [com.music.sonariq.data.settings.shouldDeferBackgroundWork]; this object
 * only holds the two facts.
 */
object PlaybackActivity {

    /** How long after the last touch the listener still counts as interacting. */
    private const val INTERACTION_WINDOW_MS = 10_000L

    @Volatile
    var isPlaying: Boolean = false

    @Volatile
    private var lastInteractionAtMs: Long = 0L

    /** Stamps a user interaction, from the activity's touch dispatch. */
    fun noteUserInteraction() {
        lastInteractionAtMs = SystemClock.elapsedRealtime()
    }

    /** True while the last touch is still inside the interaction window. */
    fun userInteracting(): Boolean =
        lastInteractionAtMs > 0L &&
            SystemClock.elapsedRealtime() - lastInteractionAtMs < INTERACTION_WINDOW_MS
}
