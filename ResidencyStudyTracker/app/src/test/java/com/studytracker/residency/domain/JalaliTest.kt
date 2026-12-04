package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JalaliTest {

    @Test
    fun day1_is_9_Azar_1405() {
        val d = LocalDate.of(2026, 11, 30)
        assertEquals(JDate(1405, 9, 9), Jalali.toJalali(d))
        assertEquals(d, Jalali.toGregorian(JDate(1405, 9, 9)))
    }

    @Test
    fun exam_day_is_9_Ordibehesht_1406() {
        assertEquals(JDate(1406, 2, 9), Jalali.toJalali(LocalDate.of(2027, 4, 29)))
        assertEquals(LocalDate.of(2027, 4, 29), Jalali.toGregorian(JDate(1406, 2, 9)))
    }

    @Test
    fun nowruz_dates() {
        assertEquals(LocalDate.of(2024, 3, 20), Jalali.toGregorian(JDate(1403, 1, 1)))
        assertEquals(LocalDate.of(2025, 3, 21), Jalali.toGregorian(JDate(1404, 1, 1)))
        assertEquals(LocalDate.of(2026, 3, 21), Jalali.toGregorian(JDate(1405, 1, 1)))
        assertEquals(LocalDate.of(2027, 3, 21), Jalali.toGregorian(JDate(1406, 1, 1)))
    }

    @Test
    fun leap_years() {
        assertFalse(Jalali.isLeap(1405))
        assertEquals(29, Jalali.monthLength(1405, 12))
        assertTrue(Jalali.isLeap(1403))
        assertEquals(30, Jalali.monthLength(1403, 12))
        assertTrue(Jalali.isLeap(1399))
        assertFalse(Jalali.isLeap(1404))
        assertFalse(Jalali.isLeap(1400))
    }

    @Test
    fun month_lengths() {
        for (m in 1..6) assertEquals(31, Jalali.monthLength(1405, m))
        for (m in 7..11) assertEquals(30, Jalali.monthLength(1405, m))
    }

    @Test
    fun names_and_format() {
        assertEquals("Farvardin", Jalali.monthName(1))
        assertEquals("Ordibehesht", Jalali.monthName(2))
        assertEquals("Azar", Jalali.monthName(9))
        assertEquals("Esfand", Jalali.monthName(12))
        val d = LocalDate.of(2026, 12, 4) // 13 Azar 1405
        assertEquals("13 Azar 1405", Jalali.format(d))
        assertEquals("13 Azar", Jalali.formatShort(d))
    }

    @Test
    fun validity() {
        assertTrue(Jalali.isValid(1403, 12, 30))
        assertFalse(Jalali.isValid(1405, 12, 30))
        assertFalse(Jalali.isValid(1405, 13, 1))
        assertFalse(Jalali.isValid(1405, 7, 31))
        assertFalse(Jalali.isValid(1405, 1, 0))
    }

    @Test
    fun round_trip_and_consecutive_days_2020_to_2035() {
        var d = LocalDate.of(2020, 1, 1)
        val end = LocalDate.of(2035, 12, 31)
        var prev: JDate? = null
        while (!d.isAfter(end)) {
            val j = Jalali.toJalali(d)
            assertTrue("invalid $j for $d", Jalali.isValid(j.y, j.m, j.d))
            assertEquals(d, Jalali.toGregorian(j))
            val p = prev
            if (p != null) {
                val expected = when {
                    p.d < Jalali.monthLength(p.y, p.m) -> JDate(p.y, p.m, p.d + 1)
                    p.m < 12 -> JDate(p.y, p.m + 1, 1)
                    else -> JDate(p.y + 1, 1, 1)
                }
                assertEquals("after $p", expected, j)
            }
            prev = j
            d = d.plusDays(1)
        }
    }
}
