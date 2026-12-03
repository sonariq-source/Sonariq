package com.music.sonariq.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.music.sonariq.R

/**
 * Accent choices for the Sonariq visual system: shades of the emerald
 * family. Enum identifiers remain stable for saved-preference compatibility
 * while the displayed colors use the emerald palette.
 */
enum class AccentColor(
    val darkArgb: Long,
    val lightArgb: Long,
    val holiday: Boolean = false,
) {
    // Identifiers retained for preference compatibility; the actual palette
    // is the emerald family, from deep emerald to pale mint.
    LIME(0xFFFFFFFF, 0xFF111111),
    EMERALD(0xFFE5E5E5, 0xFF1A1A1A),
    TEAL(0xFFCCCCCC, 0xFF242424),
    GREEN(0xFFBFBFBF, 0xFF2E2E2E),
    YELLOW(0xFFA6A6A6, 0xFF383838),
    AMBER(0xFF8C8C8C, 0xFF424242),

    // The holiday set: offered by the picker only while the winter theme is
    // in force, and handed out by the Advent calendar. They stay applied once
    // chosen — a colour the listener picked is never taken back when the
    // season ends.
    PINE(0xFFD9D9D9, 0xFF1E1E1E, holiday = true),
    CRANBERRY(0xFFF2F2F2, 0xFF141414, holiday = true),
    GOLD(0xFFEDEDED, 0xFF292929, holiday = true),
}
/**
 * Stored name back to an accent. Anything unknown — a fresh install, a
 * hand-edited backup, an entry from a build with a different set — falls back
 * to the brand lime rather than crashing the theme.
 */
fun accentColorFromStored(stored: String?): AccentColor =
    runCatching { AccentColor.valueOf(stored ?: "") }.getOrDefault(AccentColor.LIME)

@Composable
fun AccentColor.localizedLabel(): String = stringResource(
    when (this) {
        AccentColor.LIME -> R.string.accent_lime
        AccentColor.EMERALD -> R.string.accent_emerald
        AccentColor.TEAL -> R.string.accent_teal
        AccentColor.GREEN -> R.string.accent_green
        AccentColor.YELLOW -> R.string.accent_yellow
        AccentColor.AMBER -> R.string.accent_amber
        AccentColor.PINE -> R.string.accent_pine
        AccentColor.CRANBERRY -> R.string.accent_cranberry
        AccentColor.GOLD -> R.string.accent_gold
    },
)
