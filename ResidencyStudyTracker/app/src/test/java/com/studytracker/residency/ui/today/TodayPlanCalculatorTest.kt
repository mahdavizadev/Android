package com.studytracker.residency.ui.today

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.DayTarget
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupCfg
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Settings
import com.studytracker.residency.domain.Subject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TodayPlanCalculatorTest {
    private val anchor = LocalDate.of(2026, 1, 1)

    private fun config(subjects: List<Subject> = listOf(
        Subject("Cardiology", GroupId.A, 100),
        Subject("Pulmonology", GroupId.A, 50),
        Subject("Nephrology", GroupId.B, 80)
    )) = PlanConfig(
        settings = Settings(anchor = anchor, exam = anchor.plusDays(9), paceRoundId = 1),
        groups = listOf(
            GroupCfg(GroupId.A, 150, 30),
            GroupCfg(GroupId.B, 80, 20),
            GroupCfg(GroupId.C, 0, 0)
        ),
        rounds = listOf(Round(1, "Round 1", anchor, anchor.plusDays(9))),
        mockDates = emptyList(),
        segments = emptyList(),
        subjects = subjects,
        exams = emptyList<Exam>(),
        aliases = emptyMap()
    )

    @Test
    fun allocatesPagesInConfiguredBookOrderAcrossGroupBooks() {
        val (ranges, missing) = TodayPlanCalculator.bookRanges(
            config(), emptyList(), targetDay = 1,
            target = DayTarget.Reading(GroupId.A, 120.0, 30.0, 120, 4),
            alreadyReadToday = 0,
            includeTargetDay = true
        )

        assertNull(missing)
        assertEquals(
            listOf(
                BookReadingRange("Cardiology", GroupId.A, 1, 100),
                BookReadingRange("Pulmonology", GroupId.A, 1, 20)
            ),
            ranges
        )
    }

    @Test
    fun startsAtTheNextPageWhenTodaysPagesAreAlreadyLogged() {
        val log = listOf(
            DayLog(anchor, listOf(Entry("Cardiology", 20)), null, null, null, "")
        )
        val (ranges, missing) = TodayPlanCalculator.bookRanges(
            config(), log, targetDay = 1,
            target = DayTarget.Reading(GroupId.A, 120.0, 30.0, 120, 4),
            alreadyReadToday = 20,
            includeTargetDay = true
        )

        assertNull(missing)
        assertEquals(
            listOf(
                BookReadingRange("Cardiology", GroupId.A, 21, 100),
                BookReadingRange("Pulmonology", GroupId.A, 1, 20)
            ),
            ranges
        )
    }

    @Test
    fun stopsAndNamesTheFirstBookWithMissingPageLimit() {
        val (ranges, missing) = TodayPlanCalculator.bookRanges(
            config(listOf(
                Subject("Cardiology", GroupId.A, null),
                Subject("Pulmonology", GroupId.A, 50)
            )),
            emptyList(), targetDay = 1,
            target = DayTarget.Reading(GroupId.A, 40.0, 20.0, 40, 2),
            alreadyReadToday = 0,
            includeTargetDay = true
        )

        assertEquals("Cardiology", missing)
        assertEquals(emptyList<BookReadingRange>(), ranges)
    }
}
