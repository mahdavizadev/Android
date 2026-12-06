package com.studytracker.residency.data

import com.studytracker.residency.domain.GroupCfg
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Settings
import com.studytracker.residency.domain.Subject
import java.time.LocalDate

/**
 * Generic, fictional sample configuration retained for parser/tests and explicit previews.
 * It contains no personal dates, books, page totals, mocks, exams or study logs.
 * Fresh installations do not seed this configuration; they go through onboarding.
 */
object DefaultPlan {
    fun config(): PlanConfig {
        val start = LocalDate.of(2026, 1, 1)
        val exam = LocalDate.of(2026, 6, 1)
        val reviewStart = exam.minusDays(7)
        return PlanConfig(
            settings = Settings(
                anchor = start,
                exam = exam,
                groupOrder = listOf(GroupId.A, GroupId.B, GroupId.C),
                paceRoundId = 1,
                paceMode = PaceMode.UNIFIED
            ),
            groups = listOf(
                GroupCfg(GroupId.A, 300, 100),
                GroupCfg(GroupId.B, 500, 100),
                GroupCfg(GroupId.C, 200, 100)
            ),
            rounds = listOf(
                Round(1, "Round 1", start, reviewStart.minusDays(1)),
                Round(2, "Rapid review", reviewStart, exam.minusDays(1))
            ),
            mockDates = emptyList(),
            segments = emptyList(),
            subjects = listOf(
                Subject("Core Medicine", GroupId.A, 300),
                Subject("Surgery", GroupId.B, 500),
                Subject("Pathology", GroupId.C, null)
            ),
            exams = emptyList(),
            aliases = emptyMap()
        )
    }
}
