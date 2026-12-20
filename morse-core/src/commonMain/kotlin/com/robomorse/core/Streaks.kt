package com.robomorse.core

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus

private typealias YearMonth = Pair<Int, Month>

private fun yearMonth(d: LocalDate): YearMonth = d.year to d.month

private fun LocalDate.minusDays(n: Int): LocalDate = minus(n, DateTimeUnit.DAY)

data class StreakInfo(val days: Int, val freezesUsedThisMonth: Int, val practicedToday: Boolean)

/**
 * Forgiving streaks: a missed day is covered automatically by a "freeze", up to
 * [freezesPerMonth] per calendar month. Two missed days in a row always end the streak.
 */
object Streaks {
    fun compute(practiceDays: Set<LocalDate>, today: LocalDate, freezesPerMonth: Int = 2): StreakInfo {
        val practicedToday = today in practiceDays
        var day = if (practicedToday) today else today.minusDays(1)
        val used = HashMap<YearMonth, Int>()
        var streak = 0
        var lastWasFreeze = false
        while (true) {
            if (day in practiceDays) {
                streak++
                lastWasFreeze = false
            } else {
                val ym = yearMonth(day)
                val n = (used[ym] ?: 0)
                // A freeze only bridges a gap: there must be earlier practice to connect to.
                if (lastWasFreeze || n >= freezesPerMonth || streak == 0 || !practiceDays.any { it < day }) break
                used[ym] = n + 1
                lastWasFreeze = true
            }
            day = day.minusDays(1)
        }
        return StreakInfo(streak, (used[yearMonth(today)] ?: 0), practicedToday)
    }

    /** Distinct practice days in the Monday-start week containing [today]. */
    fun daysThisWeek(practiceDays: Set<LocalDate>, today: LocalDate): Int {
        val monday = today.minusDays(today.dayOfWeek.isoDayNumber - 1)
        return practiceDays.count { it >= monday && it <= today }
    }
}
