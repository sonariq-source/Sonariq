package com.music.sonariq

import com.music.sonariq.data.season.AdventDayState
import com.music.sonariq.data.season.AdventReward
import com.music.sonariq.data.season.CountdownPlan
import com.music.sonariq.data.season.WinterSeason
import com.music.sonariq.data.season.WinterThemeMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The season helper: every December gate in the app reads these answers, so
 * they are pinned across the whole calendar — in-season, out-of-season, the
 * January auto-off, the Advent day rules and the countdown arithmetic.
 */
class WinterSeasonTest {

    // ---- The theme gate ---------------------------------------------------

    @Test
    fun `auto mode is on through December`() {
        assertTrue(WinterSeason.isWinterActive(WinterThemeMode.AUTO, LocalDate.of(2026, 12, 1)))
        assertTrue(WinterSeason.isWinterActive(WinterThemeMode.AUTO, LocalDate.of(2026, 12, 25)))
        assertTrue(WinterSeason.isWinterActive(WinterThemeMode.AUTO, LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun `auto mode switches itself off in January`() {
        assertFalse(WinterSeason.isWinterActive(WinterThemeMode.AUTO, LocalDate.of(2027, 1, 1)))
        assertFalse(WinterSeason.isWinterActive(WinterThemeMode.AUTO, LocalDate.of(2027, 1, 31)))
    }

    @Test
    fun `auto mode is off for the rest of the year`() {
        for (month in listOf(2, 3, 4, 5, 6, 7, 8, 9, 10, 11)) {
            assertFalse(
                "month $month",
                WinterSeason.isWinterActive(WinterThemeMode.AUTO, LocalDate.of(2026, month, 15)),
            )
        }
    }

    @Test
    fun `manual modes override the calendar both ways`() {
        assertTrue(WinterSeason.isWinterActive(WinterThemeMode.ON, LocalDate.of(2026, 7, 4)))
        assertFalse(WinterSeason.isWinterActive(WinterThemeMode.OFF, LocalDate.of(2026, 12, 24)))
    }

    // ---- Advent -----------------------------------------------------------

    @Test
    fun `advent days up to today are claimable, future days locked`() {
        val date = LocalDate.of(2026, 12, 10)
        assertEquals(AdventDayState.AVAILABLE, WinterSeason.adventDayState(1, date))
        assertEquals(AdventDayState.AVAILABLE, WinterSeason.adventDayState(10, date))
        assertEquals(AdventDayState.LOCKED_FUTURE, WinterSeason.adventDayState(11, date))
        assertEquals(AdventDayState.LOCKED_FUTURE, WinterSeason.adventDayState(25, date))
        assertEquals((1..10).toSet(), WinterSeason.claimableAdventDays(date))
    }

    @Test
    fun `advent on christmas day has every day claimable`() {
        val date = LocalDate.of(2026, 12, 25)
        assertEquals((1..25).toSet(), WinterSeason.claimableAdventDays(date))
    }

    @Test
    fun `advent before december has not begun`() {
        val date = LocalDate.of(2026, 11, 30)
        assertEquals(AdventDayState.BEFORE_SEASON, WinterSeason.adventDayState(1, date))
        assertTrue(WinterSeason.claimableAdventDays(date).isEmpty())
    }

    @Test
    fun `advent in january is a record, not a door`() {
        val date = LocalDate.of(2027, 1, 6)
        assertEquals(AdventDayState.AFTER_SEASON, WinterSeason.adventDayState(1, date))
        assertEquals(AdventDayState.AFTER_SEASON, WinterSeason.adventDayState(25, date))
        assertTrue(WinterSeason.claimableAdventDays(date).isEmpty())
    }

    @Test
    fun `advent rewards follow the table and christmas day is gold`() {
        assertEquals(AdventReward.ACCENT_PINE, WinterSeason.adventReward(1))
        assertEquals(AdventReward.PLAYLIST, WinterSeason.adventReward(2))
        assertEquals(AdventReward.TINT_FROST, WinterSeason.adventReward(3))
        assertEquals(AdventReward.ACCENT_CRANBERRY, WinterSeason.adventReward(4))
        assertEquals(AdventReward.PLAYLIST, WinterSeason.adventReward(5))
        assertEquals(AdventReward.TINT_EMBER, WinterSeason.adventReward(6))
        // The six-day rhythm repeats.
        assertEquals(AdventReward.ACCENT_PINE, WinterSeason.adventReward(7))
        assertEquals(AdventReward.ACCENT_GOLD, WinterSeason.adventReward(25))
    }

    // ---- Throwbacks -------------------------------------------------------

    @Test
    fun `last december is the previous year's december`() {
        assertEquals(
            YearMonth.of(2025, 12),
            WinterSeason.lastDecember(LocalDate.of(2026, 12, 15)),
        )
        assertEquals(
            YearMonth.of(2025, 12),
            WinterSeason.lastDecember(LocalDate.of(2026, 1, 15)),
        )
    }

    // ---- Countdown --------------------------------------------------------

    private val midnight = LocalDateTime.of(2027, 1, 1, 0, 0, 0)

    @Test
    fun `new year midnight is the turn of the year`() {
        assertEquals(midnight, WinterSeason.newYearMidnight(2026))
    }

    @Test
    fun `countdown start is midnight minus the moment`() {
        // A moment 3:30 into the song must start at 23:56:30.
        assertEquals(
            LocalDateTime.of(2026, 12, 31, 23, 56, 30),
            WinterSeason.countdownStartAt(midnight, 210_000L),
        )
    }

    @Test
    fun `plan is ready before the start time`() {
        val now = LocalDateTime.of(2026, 12, 31, 20, 0, 0)
        val plan = WinterSeason.countdownPlan(now, midnight, 210_000L, 300_000L)
        assertTrue(plan is CountdownPlan.Ready)
        plan as CountdownPlan.Ready
        assertEquals(LocalDateTime.of(2026, 12, 31, 23, 56, 30), plan.startAt)
        assertEquals(3 * 3600_000L + 56 * 60_000L + 30_000L, plan.startsInMs)
    }

    @Test
    fun `plan is in window between the start time and midnight`() {
        // One minute after the planned start: play now, from 1:00 in.
        val now = LocalDateTime.of(2026, 12, 31, 23, 57, 30)
        val plan = WinterSeason.countdownPlan(now, midnight, 210_000L, 300_000L)
        assertTrue(plan is CountdownPlan.InWindow)
        plan as CountdownPlan.InWindow
        assertEquals(60_000L, plan.playFromMs)
    }

    @Test
    fun `plan is passed after midnight`() {
        val now = LocalDateTime.of(2027, 1, 1, 0, 0, 1)
        assertEquals(
            CountdownPlan.Passed,
            WinterSeason.countdownPlan(now, midnight, 210_000L, 300_000L),
        )
    }

    @Test
    fun `a moment past the end of the song is invalid`() {
        val now = LocalDateTime.of(2026, 12, 31, 20, 0, 0)
        assertEquals(
            CountdownPlan.Invalid,
            WinterSeason.countdownPlan(now, midnight, 400_000L, 300_000L),
        )
    }

    @Test
    fun `an unknown duration cannot invalidate a moment`() {
        val now = LocalDateTime.of(2026, 12, 31, 20, 0, 0)
        assertTrue(
            WinterSeason.countdownPlan(now, midnight, 400_000L, null) is CountdownPlan.Ready,
        )
    }

    @Test
    fun `a zero moment starts at midnight itself`() {
        val now = LocalDateTime.of(2026, 12, 31, 23, 59, 0)
        val plan = WinterSeason.countdownPlan(now, midnight, 0L, 300_000L)
        assertTrue(plan is CountdownPlan.Ready)
        assertEquals(midnight, (plan as CountdownPlan.Ready).startAt)
    }
}
