package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LastPageLogTest {
    private val start = LocalDate.of(2026, 12, 1)
    private val config = PlanConfig(
        settings = Settings(anchor = start, exam = start.plusDays(9)),
        groups = listOf(GroupCfg(GroupId.A, 300, 30), GroupCfg(GroupId.B, 0, 0), GroupCfg(GroupId.C, 0, 0)),
        rounds = listOf(Round(1, "Round 1", start, start.plusDays(4)), Round(2, "Round 2", start.plusDays(5), start.plusDays(9))),
        mockDates = emptyList(), segments = emptyList(),
        subjects = listOf(Subject("Cardiology", GroupId.A, 300)),
        exams = emptyList(), aliases = mapOf("cardio" to "Cardiology")
    )
    private fun day(offset: Long, pages: Int) = DayLog(start.plusDays(offset), listOf(Entry("Cardiology", pages)), null, null, null, "")

    @Test fun previousAndCurrentPositionsUseSavedDailyDeltas() {
        val log = listOf(day(0, 100), day(1, 50))
        assertEquals(100, LastPageLog.positionBefore(config, log, start.plusDays(1), "cardio"))
        assertEquals(150, LastPageLog.positionAtEndOfDate(config, log, start.plusDays(1), "Cardiology"))
    }

    @Test fun editingAnEarlierDayPreservesLaterLastPagePositions() {
        val log = listOf(day(0, 100), day(1, 50), day(2, 25))
        val edited = DayLog(start, emptyList(), null, null, null, "")
        val updates = LastPageLog.replaceDay(config, log, edited, mapOf("Cardiology" to 80))
        val byDate = (log.filterNot { it.date == start } + updates).associateBy { it.date }
        assertEquals(80, byDate[start]?.entries?.sumOf { it.pages })
        assertEquals(70, byDate[start.plusDays(1)]?.entries?.sumOf { it.pages })
        assertEquals(25, byDate[start.plusDays(2)]?.entries?.sumOf { it.pages })
        assertEquals(175, LastPageLog.positionAtEndOfDate(config, byDate.values.toList(), start.plusDays(2), "Cardiology"))
    }

    @Test fun aNewRoundStartsAtPageZeroForThatBook() {
        val log = listOf(day(4, 300))
        val nextDate = start.plusDays(5)
        assertEquals(0, LastPageLog.positionBefore(config, log, nextDate, "Cardiology"))
        val updates = LastPageLog.replaceDay(config, log, DayLog(nextDate, emptyList(), null, null, null, ""), mapOf("Cardiology" to 45))
        assertEquals(45, updates.single().entries.single().pages)
    }

    @Test fun refusesAnEarlierPositionThatWouldExceedALaterSavedPosition() {
        val log = listOf(day(0, 100), day(1, 50))
        val edited = DayLog(start, emptyList(), null, null, null, "")
        assertTrue(runCatching { LastPageLog.replaceDay(config, log, edited, mapOf("Cardiology" to 160)) }.isFailure)
    }

    @Test fun aliasesAreStoredUnderTheCanonicalBookName() {
        val updates = LastPageLog.replaceDay(config, emptyList(), DayLog(start, emptyList(), null, null, null, ""), mapOf("cardio" to 120))
        assertEquals("Cardiology", updates.single().entries.single().subject)
        assertEquals(120, updates.single().entries.single().pages)
    }

    @Test fun outOfRoundDatesOnlyAccumulateOtherOutOfRoundEntries() {
        val log = listOf(
            day(0, 100), // Round 1
            day(5, 300), // Round 2
            DayLog(start.plusDays(10), listOf(Entry("Cardiology", 25)), null, null, null, "")
        )

        assertEquals(25, LastPageLog.positionBefore(config, log, start.plusDays(12), "Cardiology"))
    }
}
