package com.studytracker.residency.data

import com.studytracker.residency.domain.GroupCfg
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.PaceMode
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Settings
import java.time.LocalDate

/**
 * Generic empty plan used only by the explicit "reset plan" action and legacy tests.
 * No personal subjects, page totals, dates, mocks, exams or study logs are bundled.
 */
object DefaultPlan {
    fun config(): PlanConfig {
        val start = LocalDate.now()
        val exam = start.plusDays(180)
        return PlanConfig(
            settings = Settings(
                anchor = start,
                exam = exam,
                groupOrder = listOf(GroupId.A, GroupId.B, GroupId.C),
                paceRoundId = 1,
                paceMode = PaceMode.UNIFIED
            ),
            groups = GroupId.entries.map { GroupCfg(it, 0, 100) },
            rounds = listOf(
                Round(1, "Round 1", start, exam.minusDays(8)),
                Round(2, "Rapid review", exam.minusDays(7), exam.minusDays(1))
            ),
            mockDates = emptyList(),
            segments = emptyList(),
            subjects = emptyList(),
            exams = emptyList(),
            aliases = emptyMap()
        )
    }
}
