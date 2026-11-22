package com.music.sonariq.data.aifix

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [DiagnosticsSnapshot]: the rendered block carries the facts a diagnosis
 * needs, and absent state renders as explicit wording rather than a
 * crash or a silent gap.
 */
class DiagnosticsSnapshotTest {

    private fun input(
        currentTrackId: String? = "track-1",
        latestCrashHeadline: String? = "NullPointerException in player",
    ) = DiagnosticsInput(
        appVersion = "2.7.0-beta",
        deviceModel = "Test Phone",
        androidVersion = "14",
        crashCount = 2,
        latestCrashHeadline = latestCrashHeadline,
        downloadsQueued = 1,
        downloadsRunning = 1,
        downloadsFailed = 3,
        downloadsComplete = 12,
        stuckDownloadNames = listOf("stuck-song"),
        libraryTrackCount = 340,
        libraryAlbumCount = 41,
        currentTrackId = currentTrackId,
        currentTrackTitle = "A Song",
        currentTrackArtist = "An Artist",
        currentLyricsState = "no provider had lyrics",
        playerState = "paused",
        freeStorageBytes = 812L * 1024 * 1024,
        totalStorageBytes = 64L * 1024 * 1024 * 1024,
    )

    @Test
    fun renderContainsTheFacts() {
        val text = DiagnosticsSnapshot.render(input())
        assertTrue(text.contains("2.7.0-beta"))
        assertTrue(text.contains("Crashes recorded: 2"))
        assertTrue(text.contains("NullPointerException in player"))
        assertTrue(text.contains("1 queued"))
        assertTrue(text.contains("3 failed"))
        assertTrue(text.contains("12 complete"))
        assertTrue(text.contains("stuck-song"))
        assertTrue(text.contains("340 tracks"))
        assertTrue(text.contains("track-1"))
        assertTrue(text.contains("A Song"))
        assertTrue(text.contains("no provider had lyrics"))
        assertTrue(text.contains("paused"))
    }

    @Test
    fun nullCurrentTrackHandled() {
        val text = DiagnosticsSnapshot.render(input(currentTrackId = null))
        assertTrue(text.contains("Now playing: none"))
        assertFalse(text.contains("track id"))
    }

    @Test
    fun nullCrashHeadlineHandled() {
        val text = DiagnosticsSnapshot.render(input(latestCrashHeadline = null))
        assertTrue(text.contains("Latest crash: none"))
    }

    @Test
    fun storageFormattingIsSane() {
        val text = DiagnosticsSnapshot.render(input())
        assertTrue(text.contains("812 MB free"))
        assertTrue(text.contains("64 GB total"))
        assertEqualsStorage("0 B", 0L)
        assertEqualsStorage("512 B", 512L)
        assertEqualsStorage("1.5 KB", 1_536L)
        assertEqualsStorage("2 GB", 2L * 1024 * 1024 * 1024)
    }

    private fun assertEqualsStorage(expected: String, bytes: Long) {
        kotlin.test.assertEquals(expected, DiagnosticsSnapshot.formatBytes(bytes))
    }
}
