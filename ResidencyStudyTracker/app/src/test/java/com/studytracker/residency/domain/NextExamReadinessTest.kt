package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NextExamReadinessTest {
    private val anchor = LocalDate.of(2026, 12, 1)

    private fun config(): PlanConfig = PlanConfig(
        settings = Settings(
            anchor = anchor,
            exam = anchor.plusDays(10),
            paceRoundId = 1,
            groupOrder = listOf(GroupId.A, GroupId.B, GroupId.C)
        ),
        groups = listOf(
            GroupCfg(GroupId.A, 100, 10),
            GroupCfg(GroupId.B, 100, 10),
            GroupCfg(GroupId.C, 0, 10)
        ),
        rounds = listOf(Round(1, "Round 1", anchor, anchor.plusDays(9))),
        mockDates = emptyList(),
        segments = emptyList(),
        subjects = listOf(
            Subject("GI", GroupId.A, 100),
            Subject("Hematology", GroupId.B, 100)
        ),
        exams = listOf(
            Exam(1, 1, anchor.plusDays(3), Institute.KAMRAN, "GI", 50, "", done = true),
            Exam(2, 1, anchor.plusDays(7), Institute.KAMRAN, "Internal 2 (GI, hematology)", 100, "")
        ),
        aliases = mapOf("Gastro" to "GI")
    )

    @Test
    fun selectsNearestUpcomingUnfinishedExamAndMatchesBooks() {
        val result = NextExamReadinessCalculator.calculate(config(), emptyList(), anchor)

        assertNotNull(result)
        assertEquals(2, result?.exam?.id)
        assertEquals(listOf("GI", "Hematology"), result?.books?.map { it.name })
        assertFalse(result?.unmatched ?: true)
    }

    @Test
    fun reportsUnmatchedExamTextInsteadOfGuessingBooks() {
        val c = config().copy(
            exams = listOf(
                Exam(3, 1, anchor.plusDays(2), Institute.KAMRAN, "Unknown module", 50, "")
            )
        )

        val result = NextExamReadinessCalculator.calculate(c, emptyList(), anchor)

        assertTrue(result?.unmatched == true)
        assertTrue(result?.books?.isEmpty() == true)
    }

    @Test
    fun manualUntickOverridePreventsMockLogFromHidingExam() {
        val c = config()
        val mockLog = listOf(
            DayLog(anchor.plusDays(7), emptyList(), null, null, Mock(1, null), "")
        )

        assertNull(NextExamReadinessCalculator.calculate(c, mockLog, anchor))
        val result = NextExamReadinessCalculator.calculate(c, mockLog, anchor, setOf(2))
        assertEquals(2, result?.exam?.id)
    }

    @Test
    fun returnsNullWhenNoUpcomingUnfinishedExamExists() {
        val c = config().copy(exams = config().exams.map { it.copy(done = true) })

        assertNull(NextExamReadinessCalculator.calculate(c, emptyList(), anchor))
    }
}
