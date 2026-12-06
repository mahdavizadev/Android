package com.studytracker.residency.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Arithmetic Jalali (Persian) calendar based on the 33-year leap cycle.
 * Year y is leap when (8*y + 29) mod 33 < 8. Anchored at 1 Farvardin 1405 = 2026-03-21.
 * Pure Kotlin, java.time only.
 */
object Jalali {
    private val MONTH_NAMES = listOf(
        "Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
        "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"
    )

    private const val EPOCH_YEAR = 1405
    private val EPOCH_DATE: LocalDate = LocalDate.of(2026, 3, 21)

    fun monthName(m: Int): String {
        require(m in 1..12) { "Month must be 1..12, was $m" }
        return MONTH_NAMES[m - 1]
    }

    fun isLeap(y: Int): Boolean = Math.floorMod(8L * y + 29L, 33L) < 8L

    fun monthLength(y: Int, m: Int): Int {
        require(m in 1..12) { "Month must be 1..12, was $m" }
        return when {
            m <= 6 -> 31
            m <= 11 -> 30
            isLeap(y) -> 30
            else -> 29
        }
    }

    /** True when y/m/d is a real Jalali date (year 1..9999). */
    fun isValid(y: Int, m: Int, d: Int): Boolean =
        y in 1..9999 && m in 1..12 && d in 1..monthLength(y, m)

    /** Days from 1 Farvardin of year 1 to 1 Farvardin of year [y]. */
    private fun daysBeforeYear(y: Int): Long =
        365L * (y - 1) + Math.floorDiv(8L * (y - 1) + 29L, 33L)

    /** Days from 1 Farvardin 1405 to 1 Farvardin of year [y] (negative before 1405). */
    private fun yearStart(y: Int): Long = daysBeforeYear(y) - daysBeforeYear(EPOCH_YEAR)

    private fun daysBeforeMonth(m: Int): Int =
        if (m <= 7) (m - 1) * 31 else 186 + (m - 7) * 30

    fun toGregorian(j: JDate): LocalDate {
        require(isValid(j.y, j.m, j.d)) { "Invalid Jalali date ${j.y}/${j.m}/${j.d}" }
        return EPOCH_DATE.plusDays(yearStart(j.y) + daysBeforeMonth(j.m) + (j.d - 1))
    }

    fun toJalali(d: LocalDate): JDate {
        val diff = ChronoUnit.DAYS.between(EPOCH_DATE, d)
        var y = EPOCH_YEAR + Math.floorDiv(diff, 366L).toInt()
        while (yearStart(y + 1) <= diff) y++
        while (yearStart(y) > diff) y--
        val doy = (diff - yearStart(y)).toInt()
        return if (doy < 186) {
            JDate(y, doy / 31 + 1, doy % 31 + 1)
        } else {
            val r = doy - 186
            JDate(y, 7 + r / 30, r % 30 + 1)
        }
    }

    /** "13 Azar 1405" */
    fun format(d: LocalDate): String {
        val j = toJalali(d)
        return "${j.d} ${monthName(j.m)} ${j.y}"
    }

    /** "13 Azar" */
    fun formatShort(d: LocalDate): String {
        val j = toJalali(d)
        return "${j.d} ${monthName(j.m)}"
    }
}
