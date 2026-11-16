package com.music.sonariq.data.season

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What December remembers between visits: which Advent days have been
 * claimed, keyed by the year they belong to so next December starts with a
 * fresh calendar rather than last year's opened doors.
 *
 * Small and local on purpose — the calendar is a keepsake, not account
 * data, and nothing here ever leaves the device.
 */
object DecemberStore {

    private const val PREF_NAME = "sonariq_december"
    private const val KEY_CLAIMED_PREFIX = "advent_claimed_"

    private lateinit var prefs: SharedPreferences

    private val _claimedDays = MutableStateFlow<Set<Int>>(emptySet())
    val claimedDays = _claimedDays.asStateFlow()

    private var loadedYear: Int = -1

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    }

    /** Load the claimed set for [year]; a new year reads as a fresh calendar. */
    fun loadForYear(year: Int) {
        if (!this::prefs.isInitialized) return
        loadedYear = year
        _claimedDays.value = prefs.getString(KEY_CLAIMED_PREFIX + year, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.filter { it in WinterSeason.ADVENT_FIRST_DAY..WinterSeason.ADVENT_LAST_DAY }
            ?.toSet()
            .orEmpty()
    }

    /** Record Advent day [day] as claimed for the loaded year. */
    fun claim(day: Int) {
        if (!this::prefs.isInitialized || loadedYear < 0) return
        if (day !in WinterSeason.ADVENT_FIRST_DAY..WinterSeason.ADVENT_LAST_DAY) return
        val updated = _claimedDays.value + day
        _claimedDays.value = updated
        prefs.edit()
            .putString(KEY_CLAIMED_PREFIX + loadedYear, updated.sorted().joinToString(","))
            .apply()
    }
}
