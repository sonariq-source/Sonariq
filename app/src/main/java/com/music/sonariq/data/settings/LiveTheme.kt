package com.music.sonariq.data.settings

/**
 * The animated-background themes offered in Settings, Appearance.
 *
 * Each entry carries the budget its renderer must respect: a hard cap on
 * live particles and a base colour the motion is tinted with. The caps are
 * what keep a decorative background from competing with playback — the
 * renderer seeds no more than [particleCap] particles, and the frame loop
 * stops whenever the app is not in the foreground.
 */
enum class LiveTheme(
    val particleCap: Int,
    val tintArgb: Long,
) {
    OFF(0, 0x00000000),
    SMOKE(26, 0xFF8E9AAF),
    SNOW(48, 0xFFFFFFFF),
    SAKURA(30, 0xFFF7A8B8),
    AURORA(0, 0xFF64FFC8),
    RAIN(64, 0xFF9DB8D2),
    NEON(22, 0xFFFF4FD8),
    STARRY(72, 0xFFDCE6FF),
    ;

    /** Gradient-motion themes draw moving colour fields instead of particles. */
    val usesGradientMotion: Boolean get() = this == AURORA || this == NEON

    companion object {
        fun fromPersistedName(name: String?): LiveTheme =
            entries.firstOrNull { it.name == name } ?: OFF
    }
}
