package com.mcqbooks.study.data.exam

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamGroupsTest {
    private val subjects = mapOf("a" to "Heart", "b" to "Heart", "c" to "Lung")

    @Test
    fun groups() {
        assertFalse(isComprehensive(Exam(1, "x", listOf("a", "b")), subjects::get))
        assertTrue(isComprehensive(Exam(2, "x", listOf("a", "c")), subjects::get))
        assertTrue(isComprehensive(Exam(3, "x", listOf("a"), readyMade = true), subjects::get))
    }

    @Test
    fun status() {
        val exam = Exam(1, "x", listOf("a"))
        assertEquals(ExamStatus.NOT_STARTED, statusOf(exam))
        assertEquals(ExamStatus.IN_PROGRESS, statusOf(exam.copy(answers = mapOf("a" to 1))))
        assertEquals(ExamStatus.DONE, statusOf(exam.copy(submittedAt = 5)))
    }

    @Test
    fun resultFilters() {
        assertTrue(matches(ResultFilter.WRONG, 2, 1))
        assertFalse(matches(ResultFilter.WRONG, null, 1))
        assertTrue(matches(ResultFilter.BLANK, null, 1))
        assertTrue(matches(ResultFilter.RIGHT, 1, 1))
        assertFalse(matches(ResultFilter.RIGHT, null, null))
    }
}
