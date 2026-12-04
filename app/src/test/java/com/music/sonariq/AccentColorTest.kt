package com.music.sonariq

import com.music.sonariq.ui.theme.AccentColor
import com.music.sonariq.ui.theme.accentColorFromStored
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The accent choice: what the stored name maps to, and the curated set
 * itself.
 *
 * The persistence mapping is pure — [accentColorFromStored] — because the
 * SharedPreferences read in AppSettings needs a device. The ARGB values are
 * pinned here so a careless edit to the palette fails loudly: the beta's
 * monochrome structure maps every stored accent to a grey — near-white for
 * the dark theme, near-black for the light theme — so the identifiers stay
 * stable for saved preferences while no colour survives.
 */
class AccentColorTest {

    @Test
    fun `the default is the brand lime`() {
        assertEquals(AccentColor.LIME, accentColorFromStored(null))
    }

    @Test
    fun `a stored name restores its accent`() {
        assertEquals(AccentColor.LIME, accentColorFromStored("LIME"))
        assertEquals(AccentColor.EMERALD, accentColorFromStored("EMERALD"))
        assertEquals(AccentColor.TEAL, accentColorFromStored("TEAL"))
        assertEquals(AccentColor.GREEN, accentColorFromStored("GREEN"))
        assertEquals(AccentColor.YELLOW, accentColorFromStored("YELLOW"))
        assertEquals(AccentColor.AMBER, accentColorFromStored("AMBER"))
    }

    @Test
    fun `anything unknown falls back to lime, not a crash`() {
        assertEquals(AccentColor.LIME, accentColorFromStored(""))
        assertEquals(AccentColor.LIME, accentColorFromStored("TURQUOISE"))
        assertEquals(AccentColor.LIME, accentColorFromStored("lime"))
        assertEquals(AccentColor.LIME, accentColorFromStored("VIOLET"))
    }

    @Test
    fun `the curated set keeps its dark and light primaries`() {
        assertEquals(0xFFFFFFFFL, AccentColor.LIME.darkArgb)
        assertEquals(0xFF111111L, AccentColor.LIME.lightArgb)
        assertEquals(0xFFE5E5E5L, AccentColor.EMERALD.darkArgb)
        assertEquals(0xFF1A1A1AL, AccentColor.EMERALD.lightArgb)
        assertEquals(0xFFCCCCCCL, AccentColor.TEAL.darkArgb)
        assertEquals(0xFF242424L, AccentColor.TEAL.lightArgb)
        assertEquals(0xFFBFBFBFL, AccentColor.GREEN.darkArgb)
        assertEquals(0xFF2E2E2EL, AccentColor.GREEN.lightArgb)
        assertEquals(0xFFA6A6A6L, AccentColor.YELLOW.darkArgb)
        assertEquals(0xFF383838L, AccentColor.YELLOW.lightArgb)
        assertEquals(0xFF8C8C8CL, AccentColor.AMBER.darkArgb)
        assertEquals(0xFF424242L, AccentColor.AMBER.lightArgb)
    }

    @Test
    fun `every light variant differs from its dark neon`() {
        for (accent in AccentColor.entries) {
            assertEquals(
                "light variant of $accent must be its own grey, not a copy",
                true,
                accent.lightArgb != accent.darkArgb,
            )
        }
    }
}
