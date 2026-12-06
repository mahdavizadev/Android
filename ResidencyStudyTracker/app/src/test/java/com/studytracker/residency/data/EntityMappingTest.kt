package com.studytracker.residency.data

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.Mock
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class EntityMappingTest {

    private val base = DefaultPlan.config().copy(
        exams = listOf(
            Exam(1, 1, LocalDate.of(2026, 2, 1), Institute.KAMRAN, "Core Medicine", 50, "test fixture")
        )
    )

    private fun sampleLog() = listOf(
        DayLog(LocalDate.of(2026, 1, 1), listOf(Entry("Core Medicine", 178)), null, 500, null, "sample"),
        DayLog(
            LocalDate.of(2026, 1, 2),
            listOf(Entry("Core Medicine", 64), Entry("Surgery", 114)),
            "Core Medicine rapid sheet", 500, null, ""
        ),
        DayLog(LocalDate.of(2026, 1, 13), emptyList(), "Surgery", 40, Mock(1, "62%"), ""),
        DayLog(LocalDate.of(2026, 1, 14), emptyList(), null, null, Mock(2, null), "rest")
    )

    @Test
    fun genericDefaultsContainNoPersonalStudyPlan() {
        val defaults = DefaultPlan.config()
        assertEquals(2, defaults.rounds.size)
        assertTrue(defaults.mockDates.isEmpty())
        assertTrue(defaults.exams.isEmpty())
        assertEquals(3, defaults.subjects.size)
        assertEquals(1000, defaults.groups.sumOf { it.total })
        assertEquals(LocalDate.of(2026, 1, 1), defaults.settings.anchor)
        assertEquals(LocalDate.of(2026, 6, 1), defaults.settings.exam)
        assertEquals(1, defaults.dayOf(defaults.settings.anchor))
        assertEquals(152, defaults.dayOf(defaults.settings.exam))
    }

    @Test
    fun genericPlanSurvivesRowRoundTrip() {
        assertEquals(base, base.toRows().toConfig())
    }

    @Test
    fun nullablePagesStayNull() {
        val back = base.toRows().toConfig()
        assertEquals(null, back.subjects.first { it.name == "Pathology" }.pages)
        assertEquals(300, back.subjects.first { it.name == "Core Medicine" }.pages)
    }

    @Test
    fun overridesSurviveRowRoundTrip() {
        val exam = base.exams.first().copy(done = true, score = "62%")
        val c = base.copy(
            settings = base.settings.copy(
                hoursPerDay = 5.5,
                blockMinutes = 25,
                groupOrder = listOf(GroupId.C, GroupId.B, GroupId.A),
                placeholderSegments = false,
                paceRoundId = 2,
                reminder = LocalTime.of(7, 30),
                theme = ThemeMode.DARK
            ),
            segments = listOf(Segment(GroupId.C, 1, 11), Segment(GroupId.B, 12, 47), Segment(GroupId.A, 48, 53)),
            aliases = mapOf("core" to "Core Medicine", "surg" to "Surgery"),
            exams = listOf(exam) + base.exams.drop(1)
        )
        assertEquals(c, c.toRows().toConfig())
    }

    @Test
    fun segmentsToStoreCanBeEmptyEvenWhenConfigHasSegments() {
        val c = base.copy(segments = listOf(Segment(GroupId.A, 1, 6)))
        assertTrue(c.toRows(emptyList()).segments.isEmpty())
        assertTrue(c.toRows().segments.size == 1)
    }

    @Test
    fun logSurvivesRowRoundTrip() {
        val log = sampleLog()
        val rows = log.toLogRows()
        assertEquals(log, logFromRows(rows.days, rows.entries))
    }

    @Test
    fun logRowsKeepEntryOrderEvenWhenReadBackShuffled() {
        val days = listOf(LogDayEntity("2026-01-01", null, null, null, null, ""))
        val entries = listOf(
            LogEntryEntity(2L, "2026-01-01", 1, "B", 2),
            LogEntryEntity(1L, "2026-01-01", 0, "A", 1)
        )
        assertEquals(listOf(Entry("A", 1), Entry("B", 2)), logFromRows(days, entries).single().entries)
    }

    @Test
    fun laterDayWithSameDateWins() {
        val d = LocalDate.of(2026, 1, 3)
        val first = DayLog(d, listOf(Entry("A", 1)), null, null, null, "first")
        val second = DayLog(d, listOf(Entry("B", 2)), null, null, null, "second")
        val back = listOf(first, second).toLogRows().let { logFromRows(it.days, it.entries) }
        assertEquals(listOf(second), back)
    }

    @Test
    fun logDaysComeBackSortedByDate() {
        val late = DayLog(LocalDate.of(2026, 1, 5), emptyList(), null, null, null, "")
        val early = DayLog(LocalDate.of(2026, 1, 3), emptyList(), null, null, null, "")
        val back = listOf(late, early).toLogRows().let { logFromRows(it.days, it.entries) }
        assertEquals(listOf(early, late), back)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownGroupNameIsRejected() {
        base.toRows().copy(groups = listOf(GroupEntity("Z", 1, 1))).toConfig()
    }

    @Test
    fun reminderSecondsAreDropped() {
        val c = base.copy(settings = base.settings.copy(reminder = LocalTime.of(7, 30, 45)))
        assertEquals(LocalTime.of(7, 30), c.toRows().toConfig().settings.reminder)
    }
}
