package com.music.sonariq.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PerformanceTierTest {

    // ---- classifyDeviceTier ----

    @Test
    fun lowRamFlagAlwaysClassifiesLow() {
        assertEquals(
            DeviceTier.LOW,
            classifyDeviceTier(isLowRamDevice = true, memoryClassMb = 1024, sdkInt = 35),
        )
    }

    @Test
    fun smallMemoryClassClassifiesLowWithoutTheFlag() {
        assertEquals(
            DeviceTier.LOW,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 128, sdkInt = 34),
        )
        assertEquals(
            DeviceTier.LOW,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 192, sdkInt = 34),
        )
    }

    @Test
    fun generousMemoryOnCurrentPlatformClassifiesHigh() {
        assertEquals(
            DeviceTier.HIGH,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 512, sdkInt = 31),
        )
        assertEquals(
            DeviceTier.HIGH,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 1024, sdkInt = 35),
        )
    }

    @Test
    fun generousMemoryOnOldPlatformStaysStandard() {
        assertEquals(
            DeviceTier.STANDARD,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 512, sdkInt = 29),
        )
    }

    @Test
    fun midRangeAndUnknownMemoryClassifyStandard() {
        assertEquals(
            DeviceTier.STANDARD,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 256, sdkInt = 34),
        )
        // 0 is the "platform did not say" answer, not a tiny memory class.
        assertEquals(
            DeviceTier.STANDARD,
            classifyDeviceTier(isLowRamDevice = false, memoryClassMb = 0, sdkInt = 34),
        )
    }

    // ---- litePerformanceActive: the Settings override ----

    @Test
    fun autoTreatsOnlyLowDevicesLite() {
        assertTrue(litePerformanceActive(PerformanceModePreference.AUTO, DeviceTier.LOW))
        assertFalse(litePerformanceActive(PerformanceModePreference.AUTO, DeviceTier.STANDARD))
        assertFalse(litePerformanceActive(PerformanceModePreference.AUTO, DeviceTier.HIGH))
    }

    @Test
    fun fullOverrideKeepsEveryDeviceFull() {
        for (tier in DeviceTier.entries) {
            assertFalse(litePerformanceActive(PerformanceModePreference.FULL, tier))
        }
    }

    @Test
    fun liteOverrideMakesEveryDeviceLite() {
        for (tier in DeviceTier.entries) {
            assertTrue(litePerformanceActive(PerformanceModePreference.LITE, tier))
        }
    }

    // ---- shouldDeferBackgroundWork ----

    @Test
    fun backgroundWorkDefersWhilePlayingOrInteracting() {
        assertTrue(shouldDeferBackgroundWork(isPlaying = true, userInteracting = false))
        assertTrue(shouldDeferBackgroundWork(isPlaying = false, userInteracting = true))
        assertTrue(shouldDeferBackgroundWork(isPlaying = true, userInteracting = true))
        assertFalse(shouldDeferBackgroundWork(isPlaying = false, userInteracting = false))
    }

    // ---- image cache caps ----

    @Test
    fun liteCapsImageCachesBelowFull() {
        assertTrue(imageMemoryCachePercent(lite = true) < imageMemoryCachePercent(lite = false))
        assertTrue(imageDiskCacheBytes(lite = true) < imageDiskCacheBytes(lite = false))
        assertEquals(0, artworkCrossfadeMs(lite = true))
        assertTrue(artworkCrossfadeMs(lite = false) > 0)
    }
}
