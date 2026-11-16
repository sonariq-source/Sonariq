package com.music.sonariq.playback

import android.content.Context
import android.media.MediaPlayer
import androidx.annotation.RawRes
import com.music.sonariq.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The sleep timer's ambient loops: a fireplace and a soft piano, both
 * synthesized for the app and bundled with it — no streamed audio, no
 * third-party recording, nothing fetched at play time.
 *
 * A sound plays on its own small player, independent of the music queue:
 * it is a room tone, not a track, so it never enters the queue, the
 * history or the scrobbles. Its lifetime is tied to the sleep timer the
 * way the picker's copy promises — while a timer is running, the sound
 * stops when the timer stops (fired or cancelled); with no timer running
 * it loops until it is stopped from the same picker.
 */
object SleepSounds {

    enum class Sound(@RawRes val resId: Int, val label: String) {
        FIREPLACE(R.raw.sleep_fireplace, "Fireplace"),
        PIANO(R.raw.sleep_piano, "Soft piano"),
    }

    val playing = MutableStateFlow<Sound?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var watcher: Job? = null

    fun play(context: Context, sound: Sound) {
        stopPlayer()
        val created = MediaPlayer.create(context.applicationContext, sound.resId) ?: return
        created.isLooping = true
        created.setVolume(0.75f, 0.75f)
        created.start()
        player = created
        playing.value = sound
        watchTimer()
    }

    fun stop() {
        stopPlayer()
        playing.value = null
    }

    private fun stopPlayer() {
        watcher?.cancel()
        watcher = null
        player?.let { current ->
            runCatching { if (current.isPlaying) current.stop() }
            current.release()
        }
        player = null
    }

    /**
     * End the sound with the timer: poll the timer's running state once a
     * second (the same cadence the picker's own countdown reads it at) and
     * stop on the running-to-stopped edge. A sound started before any timer
     * is armed simply keeps looping — there is no edge to catch until a
     * timer has been seen running.
     */
    private fun watchTimer() {
        watcher?.cancel()
        watcher = scope.launch {
            var sawRunning = SleepTimer.isRunning
            while (true) {
                delay(1_000)
                val running = SleepTimer.isRunning
                if (running) sawRunning = true
                if (sawRunning && !running) {
                    stop()
                    return@launch
                }
            }
        }
    }
}
