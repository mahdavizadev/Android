package com.studytracker.residency.data

import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.GroupCfg
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.Settings
import com.studytracker.residency.domain.Subject
import java.time.LocalDate

/**
 * Hard-coded safe defaults (the seed values of the Brief). Used when assets/default_plan.txt is
 * missing or does not parse, as the "current" config handed to PlanText.parse, and by tests.
 * Segments are left empty on purpose: they are auto-built.
 */
object DefaultPlan {

    private val MONTH_DAYS = intArrayOf(31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29)

    /** Jalali date -> Gregorian, for the two years the default plan needs (1405 and 1406, neither leap). */
    private fun j(y: Int, m: Int, d: Int): LocalDate {
        val base = when (y) {
            1405 -> LocalDate.of(2026, 3, 21) // 1 Farvardin 1405
            1406 -> LocalDate.of(2027, 3, 21) // 1 Farvardin 1406
            else -> throw IllegalArgumentException("Unsupported year $y")
        }
        var offset = d - 1
        for (i in 0 until m - 1) offset += MONTH_DAYS[i]
        return base.plusDays(offset.toLong())
    }

    private fun exam(
        id: Int, round: Int, y: Int, m: Int, d: Int,
        institute: Institute, subjects: String, questions: Int, note: String
    ) = Exam(id, round, j(y, m, d), institute, subjects, questions, note)

    fun config(): PlanConfig {
        val k = Institute.KAMRAN
        val mm = Institute.MEDMOSHAVER
        return PlanConfig(
            settings = Settings(
                anchor = j(1405, 9, 9),
                exam = j(1406, 2, 9),
                hoursPerDay = 6.0,
                blockMinutes = 30,
                groupOrder = listOf(GroupId.A, GroupId.B, GroupId.C),
                placeholderSegments = true,
                paceRoundId = 1,
                reminder = null
            ),
            groups = listOf(
                GroupCfg(GroupId.A, 1228, 200),
                GroupCfg(GroupId.B, 5450, 150),
                GroupCfg(GroupId.C, 1371, 130)
            ),
            rounds = listOf(
                Round(1, "Round 1", j(1405, 9, 9), j(1405, 11, 1)),
                Round(2, "Round 2", j(1405, 11, 2), j(1405, 12, 9)),
                Round(3, "Round 3", j(1405, 12, 10), j(1406, 1, 8)),
                Round(4, "Round 4", j(1406, 1, 9), j(1406, 2, 1)),
                Round(5, "Quick review", j(1406, 2, 2), j(1406, 2, 8))
            ),
            mockDates = listOf(
                j(1405, 9, 22), j(1405, 9, 26), j(1405, 10, 2),
                j(1405, 10, 13), j(1405, 10, 19), j(1405, 10, 25)
            ),
            segments = emptyList(),
            subjects = listOf(
                Subject("Pulmonology", GroupId.A, 242),
                Subject("Cardiology", GroupId.A, 470),
                Subject("Rheumatology", GroupId.A, 243),
                Subject("Endocrine", GroupId.A, 284),

                Subject("Nephrology", GroupId.B, 281),
                Subject("Hematology", GroupId.B, null),
                Subject("Gyneco 1", GroupId.B, null),
                Subject("Gyneco 2", GroupId.B, null),
                Subject("Pediatrics 1", GroupId.B, null),
                Subject("Pediatrics 2", GroupId.B, null),
                Subject("Pediatrics 3", GroupId.B, null),
                Subject("Radiology", GroupId.B, null),
                Subject("Pharmacology", GroupId.B, null),
                Subject("Ophthalmology", GroupId.B, null),
                Subject("Epidemiology", GroupId.B, null),
                Subject("ENT", GroupId.B, null),
                Subject("Dermatology", GroupId.B, null),
                Subject("Surgery 1", GroupId.B, null),
                Subject("Surgery 2", GroupId.B, null),
                Subject("Surgery 3", GroupId.B, null),
                Subject("GI", GroupId.B, null),
                Subject("Infectious Diseases", GroupId.B, null),

                Subject("Psychiatry", GroupId.C, null),
                Subject("Pathology", GroupId.C, null),
                Subject("Orthopedics", GroupId.C, null),
                Subject("Urology", GroupId.C, null),
                Subject("Neurology", GroupId.C, null)
            ),
            exams = listOf(
                exam(1, 1, 1405, 9, 22, k, "Internal 2 (GI, hematology, endocrine, nephrology)", 100, "after GI"),
                exam(2, 1, 1405, 9, 26, k, "Gynecology", 65, "after Gyn 2"),
                exam(3, 1, 1405, 10, 2, k, "Pediatrics", 100, "after Peds 3"),
                exam(4, 1, 1405, 10, 13, k, "Pathology, Ortho, Eye", 100, "after Pathology"),
                exam(5, 1, 1405, 10, 19, k, "Surgery", 100, "after Surgery 3"),
                exam(6, 1, 1405, 10, 25, k, "Radiology, ENT, Epidemiology, Ethics", 100, "after ENT; active from 29 Azar"),
                exam(7, 2, 1405, 11, 5, k, "Psych, Skin, Pharma", 100, "after end of Round 1"),
                exam(8, 2, 1405, 11, 16, k, "Infectious, Neuro, Uro", 100, "active from 20 Dey"),
                exam(9, 2, 1405, 11, 28, k, "Major comprehensive", 200, "active from 26 Bahman"),
                exam(10, 3, 1405, 12, 12, k, "Major comprehensive mid-term", 200, ""),
                exam(11, 3, 1405, 12, 26, k, "Minor comprehensive", 200, "reopening day"),
                exam(12, 3, 1406, 1, 7, mm, "Mixed", 113, "window 6-13 Farvardin"),
                exam(13, 4, 1406, 1, 13, mm, "Mixed", 87, "window 13-20 Farvardin"),
                exam(14, 4, 1406, 1, 16, k, "Comprehensive 1", 200, "held day"),
                exam(15, 4, 1406, 1, 22, mm, "Mixed (first)", 200, "window 20-27 Farvardin"),
                exam(16, 4, 1406, 1, 28, mm, "Mixed (second)", 200, "window 27 Farvardin - 3 Ordibehesht"),
                exam(17, 5, 1406, 2, 4, k, "Comprehensive 2", 200, "quick review"),
                exam(18, 5, 1406, 2, 7, mm, "Mixed (third)", 200, "window 3-10 Ordibehesht")
            ),
            aliases = mapOf("Ortho" to "Orthopedics", "Neuro" to "Neurology")
        )
    }
}
