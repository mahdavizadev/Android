package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookPageProgressTest {
    private val anchor = LocalDate.of(2026, 12, 1)

    private fun config(missingSecondBook: Boolean = false): PlanConfig = PlanConfig(
        settings = Settings(
            anchor = anchor,
            exam = anchor.plusDays(9),
            groupOrder = listOf(GroupId.C, GroupId.A, GroupId.B)
        ),
        groups = listOf(
            GroupCfg(GroupId.A, 300, 30),
            GroupCfg(GroupId.B, 150, 15),
            GroupCfg(GroupId.C, 50, 5)
        ),
        rounds = listOf(Round(1, "Round 1", anchor, anchor.plusDays(9))),
        mockDates = emptyList(),
        segments = emptyList(),
        subjects = listOf(
            Subject("A first", GroupId.A, 100),
            Subject("A second", GroupId.A, if (missingSecondBook) null else 200),
            Subject("B first", GroupId.B, 150),
            Subject("C first", GroupId.C, 50)
        ),
        exams = emptyList(),
        aliases = mapOf("A2" to "A second")
    )

    private fun day(c: PlanConfig, vararg entries: Pair<String, Int>) =
        DayLog(anchor, entries.map { Entry(it.first, it.second) }, null, null, null, "")

    @Test
    fun mapsPlanAndActualToConfiguredGroupAndBookOrder() {
        val c = config()
        val log = listOf(day(c, "C first" to 50, "A first" to 100, "A2" to 40))

        val result = BookPageProgressCalculator.calculate(c, log, throughDay = 1, plannedPages = 170.0)

        assertEquals(500, result.totalPages)
        assertEquals("A second", result.planned?.book)
        assertEquals(20, result.planned?.page)
        assertEquals("A second", result.studied?.book)
        assertEquals(40, result.studied?.page)
        assertEquals(190, result.studied?.cumulativePages)
        assertNull(result.missingBook)
    }

    @Test
    fun laterBookLogsDoNotMoveActualFrontierPastAnUnfinishedEarlierBook() {
        val c = config()
        val log = listOf(day(c, "C first" to 50, "A first" to 100, "A second" to 40, "B first" to 100))

        val result = BookPageProgressCalculator.calculate(c, log, throughDay = 1, plannedPages = 170.0)

        assertEquals("A second", result.studied?.book)
        assertEquals(40, result.studied?.page)
    }

    @Test
    fun reportsFirstBookWithoutPageCountInsteadOfInventingItsPosition() {
        val result = BookPageProgressCalculator.calculate(
            config(missingSecondBook = true),
            emptyList(),
            throughDay = 1,
            plannedPages = 100.0
        )

        assertEquals("A second", result.missingBook)
        assertEquals(0, result.totalPages)
        assertNull(result.planned)
        assertNull(result.studied)
    }
    @Test
    fun showsPagesStudiedTodayEvenWhenBookPageCountsAreIncomplete() {
        val c = config(missingSecondBook = true)
        val log = listOf(day(c, "A first" to 75))
        val result = BookPageProgressCalculator.calculate(
            c, log, throughDay = 1, plannedPages = 20.0, today = anchor
        )
        assertEquals(75, result.pagesToday)
        assertEquals("A second", result.missingBook)
    }
}
