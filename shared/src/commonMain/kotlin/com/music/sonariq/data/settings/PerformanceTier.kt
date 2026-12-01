package com.music.sonariq.data.settings

/**
 * How much visual and background work this device should be asked to do.
 *
 * The classification is pure on purpose: the platform side only reads the
 * three facts (the low-RAM flag, the per-app memory class, the API level)
 * and hands them here, so the whole table is pinned by unit tests rather
 * than by eyeballing one phone.
 */

/** The listener's choice in Settings. [AUTO] is the default. */
enum class PerformanceModePreference {
    AUTO,
    FULL,
    LITE,
}

/** What the hardware looks like, before the listener's choice is applied. */
enum class DeviceTier {
    LOW,
    STANDARD,
    HIGH,
}

/**
 * Classifies a device from its platform facts.
 *
 * The low-RAM flag the platform itself maintains outranks everything: a
 * device that calls itself low-RAM gets the lite treatment whatever its
 * memory class claims. A small memory class (192 MB or under for the app)
 * says the same thing on devices that never set the flag. The high tier
 * needs both a generous memory class and a current platform (API 31+, the
 * level where the backdrop effects the full mode leans on exist); anything
 * else is standard, which keeps today's full rendering.
 */
fun classifyDeviceTier(
    isLowRamDevice: Boolean,
    memoryClassMb: Int,
    sdkInt: Int,
): DeviceTier = when {
    isLowRamDevice -> DeviceTier.LOW
    memoryClassMb in 1..192 -> DeviceTier.LOW
    memoryClassMb >= 512 && sdkInt >= 31 -> DeviceTier.HIGH
    else -> DeviceTier.STANDARD
}

/**
 * Whether the lite performance treatment applies: the listener's explicit
 * choice wins in both directions, and under [PerformanceModePreference.AUTO]
 * only a [DeviceTier.LOW] device is treated lite — standard and high
 * devices keep full quality unchanged.
 */
fun litePerformanceActive(
    preference: PerformanceModePreference,
    tier: DeviceTier,
): Boolean = when (preference) {
    PerformanceModePreference.FULL -> false
    PerformanceModePreference.LITE -> true
    PerformanceModePreference.AUTO -> tier == DeviceTier.LOW
}

/**
 * Whether deferrable background work (lyrics warmup and prefetch, AI
 * lyrics measurement for tracks nobody is waiting on) should stand aside:
 * while music is playing or the listener is actively interacting, the
 * foreground owns the device. Work the listener is waiting on — the
 * playing track's own lyrics — never defers; callers keep that path
 * separate rather than asking here.
 */
fun shouldDeferBackgroundWork(
    isPlaying: Boolean,
    userInteracting: Boolean,
): Boolean = isPlaying || userInteracting

/** Coil memory-cache share of the app's memory class, lite versus full. */
fun imageMemoryCachePercent(lite: Boolean): Double = if (lite) 0.10 else 0.20

/** Coil disk-cache ceiling in bytes for artwork, lite versus full. */
fun imageDiskCacheBytes(lite: Boolean): Long =
    if (lite) 50L * 1024 * 1024 else 100L * 1024 * 1024

/** Artwork crossfade in milliseconds; lite devices skip the fade entirely. */
fun artworkCrossfadeMs(lite: Boolean): Int = if (lite) 0 else 200
