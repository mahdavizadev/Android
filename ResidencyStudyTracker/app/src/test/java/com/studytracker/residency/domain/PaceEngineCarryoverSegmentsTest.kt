package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PaceEngineCarryoverSegmentsTest {

    private val anchor: LocalDate = LocalDate.of(2026, 11, 30)

    private fun jd(y: Int, m: Int, d: Int): LocalDate = Jalali.toGregorian(JDate(y, m, d))

    private fun cfg(segments: List<Segment>): PlanConfig = PlanConfig(
        settings = Settings(anchor = anchor, exam = jd(1406, 2, 9)),
        groups = listOf(
            GroupCfg(GroupId.A, 1228, 200),
            GroupCfg(GroupId.B, 5450, 150),
            GroupCfg(GroupId.C, 1371, 130)
        ),
        rounds = listOf(
            Round(1, "Round 1", jd(1405, 9, 9), jd(1405, 11, 1)),
            Round(2, "Round 2", jd(1405, 11, 2), jd(1405, 12, 9))
        ),
        mockDates = listOf(
            jd(1405, 9, 22), jd(1405, 9, 26), jd(1405, 10, 2),
            jd(1405, 10, 13), jd(1405, 10, 19), jd(1405, 10, 25)
        ),
        segments = segments,
        subjects = listOf(
            Subject("Pulmonology", GroupId.A, 242),
            Subject("Cardiology", GroupId.A, 470),
            Subject("Rheumatology", GroupId.A, 243),
            Subject("Endocrine", GroupId.A, null),
            Subject("Nephrology", GroupId.B, 281),
            Subject("Hematology", GroupId.B, null),
            Subject("Pathology", GroupId.C, null)
        ),
        exams = emptyList(),
        aliases = emptyMap()
    )

    private fun day(c: PlanConfig, n: Int, vararg e: Pair<String, Int>) =
        DayLog(c.dateOf(n), e.map { Entry(it.first, it.second) }, null, null, null, "")

    // Manual layout A, B, A: group A has a second scheduled segment after B.
    private val splitSegments = listOf(
        Segment(GroupId.A, 1, 6),
        Segment(GroupId.B, 7, 20),
        Segment(GroupId.A, 21, 30)
    )

    @Test
    fun a_group_with_a_later_segment_is_not_treated_as_finished_carryover() {
        val c = cfg(splitSegments)
        val b = PaceEngine.groupState(c, emptyList(), GroupId.B, 7)
        assertEquals(0, b.carryoverPages)
        assertEquals(5450, b.pagesLeft)
    }

    @Test
    fun a_group_never_carries_its_own_unfinished_pages_into_its_later_segment() {
        val c = cfg(splitSegments)
        val log = listOf(
            day(c, 1, "Pulmonology" to 200),
            day(c, 7, "Nephrology" to 1000)
        )
        val a = PaceEngine.groupState(c, log, GroupId.A, 21)
        // Only B has finished all of its segments before day 21.
        assertEquals(5450 - 1000, a.carryoverPages)
        // A's own balance is counted once.
        assertEquals(1228 - 200, a.pagesLeft - a.carryoverPages)
        // Days 21..30 minus mock day 24 = 9 days; B's leftover costs 4450 / (1000 pages/day).
        assertEquals(9.0 - 4450.0 / 1000.0, a.effectiveDaysLeft, 1e-9)
    }
}
