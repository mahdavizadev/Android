package com.mcqbooks.study.data.plan

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ExamCalendarTest {
    @Test
    fun persianDates() {
        assertEquals(LocalDate.of(2027, 1, 21).toEpochDay(), jalaliDay(1405, 11, 1))
        assertEquals(LocalDate.of(2027, 4, 29).toEpochDay(), jalaliDay(1406, 2, 9))
        assertEquals(Triple(1405, 12, 29), jalaliOf(jalaliDay(1406, 1, 1)!! - 1))
        assertEquals(null, jalaliDay(1405, 12, 30))
    }

    @Test
    fun nextAndSave() {
        val list = defaultCalendar()
        assertEquals(jalaliDay(1405, 11, 1), nextExam(list, jalaliDay(1405, 10, 9)!!)?.start)
        assertEquals(list, decodeCalendar(encodeCalendar(list)))
    }
}
