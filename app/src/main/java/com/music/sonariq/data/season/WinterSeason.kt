package com.music.sonariq.data.season

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** How the listener has set the winter theme: follow the calendar, or pinned. */
enum class WinterThemeMode { AUTO, ON, OFF }

/** What one Advent day holds. The reward table is fixed — see [WinterSeason.adventReward]. */
enum class AdventReward {
    ACCENT_PINE,
    ACCENT_CRANBERRY,
    ACCENT_GOLD,
    TINT_FROST,
    TINT_EMBER,
    PLAYLIST,
}

/** Where one Advent day stands against a date. */
enum class AdventDayState {
    /** December has not started yet this year. */
    BEFORE_SEASON,

    /** The day is still ahead in this December. */
    LOCKED_FUTURE,

    /** The day has arrived (or passed) and may be claimed. */
    AVAILABLE,

    /** December is over; the calendar is a record, not a door. */
    AFTER_SEASON,
}

/**
 * Every December decision in the app, in one pure place.
 *
 * The season is a calendar question, so it is answered from a [LocalDate]
 * handed in by the caller rather than from a clock read deep inside a
 * composable: the same function decides for the theme, the Home shelves, the
 * Advent calendar and the widgets, and a unit test can walk it across the
 * whole year without a device. Nothing here reads the time itself.
 */
object WinterSeason {

    const val ADVENT_FIRST_DAY = 1
    const val ADVENT_LAST_DAY = 25

    /** The winter theme's own month. January is the season switching itself off. */
    fun isDecember(date: LocalDate): Boolean = date.monthValue == 12

    /**
     * Whether the winter theme is in force: the listener's mode over the
     * calendar. AUTO is December only — the theme arrives with the month and
     * leaves with it, which is the "auto-off in January" the season promises.
     */
    fun isWinterActive(mode: WinterThemeMode, date: LocalDate): Boolean = when (mode) {
        WinterThemeMode.ON -> true
        WinterThemeMode.OFF -> false
        WinterThemeMode.AUTO -> isDecember(date)
    }

    /** The December the throwbacks shelf looks back at: last year's. */
    fun lastDecember(date: LocalDate): YearMonth = YearMonth.of(date.year - 1, 12)

    /**
     * Where Advent day [day] (1–25) stands on [date].
     *
     * In December, days up to and including today are claimable — a missed
     * day is never lost, only late — and the rest are locked. In January the
     * season just ended reads as a record; from February to November the next
     * one has not begun.
     */
    fun adventDayState(day: Int, date: LocalDate): AdventDayState {
        require(day in ADVENT_FIRST_DAY..ADVENT_LAST_DAY) { "Advent day out of range: $day" }
        return when {
            date.monthValue == 12 -> {
                if (day <= date.dayOfMonth) AdventDayState.AVAILABLE else AdventDayState.LOCKED_FUTURE
            }
            date.monthValue == 1 -> AdventDayState.AFTER_SEASON
            else -> AdventDayState.BEFORE_SEASON
        }
    }

    /** Every Advent day that may be claimed on [date], claimed or not. */
    fun claimableAdventDays(date: LocalDate): Set<Int> =
        (ADVENT_FIRST_DAY..ADVENT_LAST_DAY)
            .filter { adventDayState(it, date) == AdventDayState.AVAILABLE }
            .toSet()

    /**
     * The fixed reward table: accents and tints the season adds, and curated
     * playlists between them, in a repeating six-day rhythm so the month is
     * varied without any day being random. Christmas Day itself is the gold
     * accent.
     */
    fun adventReward(day: Int): AdventReward {
        require(day in ADVENT_FIRST_DAY..ADVENT_LAST_DAY) { "Advent day out of range: $day" }
        if (day == ADVENT_LAST_DAY) return AdventReward.ACCENT_GOLD
        return when ((day - 1) % 6) {
            0 -> AdventReward.ACCENT_PINE
            1 -> AdventReward.PLAYLIST
            2 -> AdventReward.TINT_FROST
            3 -> AdventReward.ACCENT_CRANBERRY
            4 -> AdventReward.PLAYLIST
            else -> AdventReward.TINT_EMBER
        }
    }

    /** The instant the countdown aims at: midnight at the turn of [year]. */
    fun newYearMidnight(year: Int): LocalDateTime = LocalDateTime.of(year + 1, 1, 1, 0, 0, 0)

    /** When playback must start so that [momentMs] into the song lands on [target]. */
    fun countdownStartAt(target: LocalDateTime, momentMs: Long): LocalDateTime =
        target.minusNanos(momentMs.coerceAtLeast(0L) * 1_000_000L)

    /**
     * The countdown plan for a song of [durationMs] (null when unknown) whose
     * chosen moment is [momentMs], read at [now] against [target] midnight.
     *
     * Pure arithmetic, so the screen only ever draws what this decides:
     * - [CountdownPlan.Invalid] — the moment sits past the song's end.
     * - [CountdownPlan.Ready] — playback has not had to start yet.
     * - [CountdownPlan.InWindow] — the start moment has passed but midnight
     *   has not: play now, from the returned position, and the moment still
     *   lands on midnight.
     * - [CountdownPlan.Passed] — midnight has gone; the plan is a record.
     */
    fun countdownPlan(
        now: LocalDateTime,
        target: LocalDateTime,
        momentMs: Long,
        durationMs: Long?,
    ): CountdownPlan {
        val moment = momentMs.coerceAtLeast(0L)
        if (durationMs != null && moment > durationMs) return CountdownPlan.Invalid
        val startAt = countdownStartAt(target, moment)
        return when {
            now.isBefore(startAt) -> CountdownPlan.Ready(
                startAt = startAt,
                startsInMs = ChronoUnit.MILLIS.between(now, startAt),
            )
            now.isBefore(target) -> CountdownPlan.InWindow(
                startAt = startAt,
                playFromMs = ChronoUnit.MILLIS.between(startAt, now),
            )
            else -> CountdownPlan.Passed
        }
    }
}

/** What [WinterSeason.countdownPlan] decided — see there for the meanings. */
sealed interface CountdownPlan {
    data object Invalid : CountdownPlan
    data class Ready(val startAt: LocalDateTime, val startsInMs: Long) : CountdownPlan
    data class InWindow(val startAt: LocalDateTime, val playFromMs: Long) : CountdownPlan
    data object Passed : CountdownPlan
}
