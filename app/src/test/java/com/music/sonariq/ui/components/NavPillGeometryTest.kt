package com.music.sonariq.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The floating nav pill's sizing, pinned after the 2.7.0 pill ballooned on a
 * tablet: its height and the selection capsule's height are stated constants,
 * and the only measured input left is the width, which the indicator's
 * geometry divides but never feeds.
 */
class NavPillGeometryTest {

    @Test
    fun pillHeightIsTheDockHeightItReplaced() {
        assertEquals(70.dp, NAV_PILL_HEIGHT)
    }

    @Test
    fun indicatorHeightIsThePillInsideItsInset() {
        assertEquals(58.dp, NAV_INDICATOR_HEIGHT)
        assertEquals(NAV_PILL_HEIGHT - PILL_INSET * 2, NAV_INDICATOR_HEIGHT)
    }

    @Test
    fun tabWidthDividesTheContentInsideTheInset() {
        // A 980px pill — the 560dp cap at a tablet's 1.75 density, where the
        // 6dp inset is 10.5px — split four ways: (980 - 21) / 4.
        assertEquals(239.75f, navTabWidthPx(980, 10.5f, 4), 0.001f)
    }

    @Test
    fun tabWidthIsZeroWithNoTabs() {
        assertEquals(0f, navTabWidthPx(980, 10.5f, 0), 0f)
    }

    @Test
    fun indicatorWidthIsOneCellLessItsBreathingRoom() {
        assertEquals(229.25f, navIndicatorWidthPx(239.75f, 5.25f), 0.001f)
    }

    @Test
    fun indicatorWidthNeverGoesNegative() {
        assertEquals(0f, navIndicatorWidthPx(8f, 5.25f), 0f)
    }

    @Test
    fun indicatorOffsetTracksPositionInTabUnits() {
        assertEquals(5.25f, navIndicatorOffsetPx(0f, 239.75f, 5.25f), 0.001f)
        assertEquals(724.5f, navIndicatorOffsetPx(3f, 239.75f, 5.25f), 0.001f)
        // Mid-glide positions land between cells, which is the glide itself.
        assertEquals(364.875f, navIndicatorOffsetPx(1.5f, 239.75f, 5.25f), 0.001f)
    }
}
