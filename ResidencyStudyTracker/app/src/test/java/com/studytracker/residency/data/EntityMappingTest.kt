package com.studytracker.residency.data

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Mock
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class EntityMappingTest {

    private val base = DefaultPlan.config()

    private fun sampleLog() = listOf(
        DayLog(LocalDate.of(2026, 11, 30), listOf(Entry("Pulmonology", 178)), null, 500, null, "estimated even spread"),
        DayLog(
            LocalDate.of(2026, 12, 1),
            listOf(Entry("Pulmonology", 64), Entry("Cardiology", 114)),
            "Pulmo rapid sheet", 500, null, ""
        ),
        DayLog(LocalDate.of(2026, 12, 13), emptyList(), "GI, hematology", 40, Mock(1, "62%"), ""),
        DayLog(LocalDate.of(2026, 12, 14), emptyList(), null, null, Mock(2, null), "rest")
    )

    @Test
    fun defaultPlanHasTheBriefValues() {
        assertEquals(5, base.rounds.size)
        assertEquals(6, base.mockDates.size)
        assertEquals(18, base.exams.size)
        assertEquals(10, base.subjects.size)
        assertEquals(8049, base.groups.sumOf { it.total })
        assertEquals(LocalDate.of(2026, 11, 30), base.settings.anchor)
        assertEquals(LocalDate.of(2027, 4, 29), base.settings.exam)
        assertEquals(1, base.dayOf(LocalDate.of(2026, 11, 30)))
        assertEquals(53, base.dayOf(base.rounds[0].end))
        assertEquals(151, base.dayOf(base.settings.exam))
        assertEquals(listOf(14, 18, 24, 35, 41, 47), base.mockDates.map { base.dayOf(it) })
        assertEquals(LocalDate.of(2027, 4, 27), base.exams.last().date)
    }

    @Test
    fun defaultPlanSurvivesRowRoundTrip() {
        assertEquals(base, base.toRows().toConfig())
    }

    @Test
    fun nullablePagesStayNull() {
        val back = base.toRows().toConfig()
        assertEquals(null, back.subjects.first { it.name == "Pathology" }.pages)
        assertEquals(242, back.subjects.first { it.name == "Pulmonology" }.pages)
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
            aliases = mapOf("pulmo" to "Pulmonology", "cardio" to "Cardiology"),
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
        val days = listOf(LogDayEntity("2026-11-30", null, null, null, null, ""))
        val entries = listOf(
            LogEntryEntity(2L, "2026-11-30", 1, "B", 2),
            LogEntryEntity(1L, "2026-11-30", 0, "A", 1)
        )
        assertEquals(listOf(Entry("A", 1), Entry("B", 2)), logFromRows(days, entries).single().entries)
    }

    @Test
    fun laterDayWithSameDateWins() {
        val d = LocalDate.of(2026, 12, 2)
        val first = DayLog(d, listOf(Entry("A", 1)), null, null, null, "first")
        val second = DayLog(d, listOf(Entry("B", 2)), null, null, null, "second")
        val back = listOf(first, second).toLogRows().let { logFromRows(it.days, it.entries) }
        assertEquals(listOf(second), back)
    }

    @Test
    fun logDaysComeBackSortedByDate() {
        val late = DayLog(LocalDate.of(2026, 12, 5), emptyList(), null, null, null, "")
        val early = DayLog(LocalDate.of(2026, 12, 3), emptyList(), null, null, null, "")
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
