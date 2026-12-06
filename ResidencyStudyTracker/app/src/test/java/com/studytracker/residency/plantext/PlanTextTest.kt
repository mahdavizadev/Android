package com.studytracker.residency.plantext

import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.JDate
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.PaceEngine
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.domain.Segment
import com.studytracker.residency.domain.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

internal const val SAMPLE_PLAN = """PLAN v1
[SETTINGS]
start: 1405-09-09
exam: 1406-02-09
hours_per_day: 6
block_minutes: 30
group_order: A,B,C
placeholder_segments: yes
[ROUNDS]
1 | Round 1 | 1405-09-09 | 1405-11-01 | pace
2 | Round 2 | 1405-11-02 | 1405-12-09
3 | Round 3 | 1405-12-10 | 1406-01-08
4 | Round 4 | 1406-01-09 | 1406-02-01
5 | Quick review | 1406-02-02 | 1406-02-08
[GROUPS]
A | 1228 | 200
B | 5450 | 150
C | 1371 | 130
[SUBJECTS]
Pulmonology | A | 242
Cardiology | A | 470
Rheumatology | A | 243
Endocrine | A | 284
Nephrology | B | 281
Hematology | B | -
Pathology | C | -
Psychiatry | C | -
Ortho | C | -
Neuro | C | -
Urology | C | -
[MOCKS]
1405-09-22, 1405-09-26, 1405-10-02, 1405-10-13, 1405-10-19, 1405-10-25
[EXAMS]
1 | 1 | 1405-09-22 | Kamran | Internal 2 (GI, hematology, endocrine, nephrology) | 100 | after GI
2 | 1 | 1405-09-26 | Kamran | Gynecology | 65 | after Gyn 2
3 | 1 | 1405-10-02 | Kamran | Pediatrics | 100 | after Peds 3
4 | 1 | 1405-10-13 | Kamran | Pathology, Ortho, Eye | 100 | after Pathology
5 | 1 | 1405-10-19 | Kamran | Surgery | 100 | after Surgery 3
6 | 1 | 1405-10-25 | Kamran | Radiology, ENT, Epidemiology, Ethics | 100 | after ENT; active from 29 Azar
7 | 2 | 1405-11-05 | Kamran | Psych, Skin, Pharma | 100 | after end of Round 1
8 | 2 | 1405-11-16 | Kamran | Infectious, Neuro, Uro | 100 | active from 20 Dey
9 | 2 | 1405-11-28 | Kamran | Major comprehensive | 200 | active from 26 Bahman
10 | 3 | 1405-12-12 | Kamran | Major comprehensive mid-term | 200 | -
11 | 3 | 1405-12-26 | Kamran | Minor comprehensive | 200 | reopening day
12 | 3 | 1406-01-07 | Medmoshaver | Mixed | 113 | window 6-13 Farvardin
13 | 4 | 1406-01-13 | Medmoshaver | Mixed | 87 | window 13-20 Farvardin
14 | 4 | 1406-01-16 | Kamran | Comprehensive 1 | 200 | held day
15 | 4 | 1406-01-22 | Medmoshaver | Mixed (first) | 200 | window 20-27 Farvardin
16 | 4 | 1406-01-28 | Medmoshaver | Mixed (second) | 200 | window 27 Farvardin - 3 Ordibehesht
17 | 5 | 1406-02-04 | Kamran | Comprehensive 2 | 200 | quick review
18 | 5 | 1406-02-07 | Medmoshaver | Mixed (third) | 200 | window 3-10 Ordibehesht
[LOG]
Day 1: Pulmonology 178 | anki: 500 | note: estimated even spread
Day 2: Pulmonology 64, Cardiology 114 | sheet: Pulmo rapid sheet | anki: 500 | note: estimated even spread
Day 3: Cardiology 178 | anki: 0 | note: estimated even spread
Day 4: Cardiology 178 | anki: 0 | note: estimated even spread
"""

internal val BLANK_CONFIG = PlanConfig(
    Settings(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 1)),
    emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyMap()
)

internal fun parsedSample(): ParseOutcome = PlanText.parse(SAMPLE_PLAN, BLANK_CONFIG)

class PlanTextTest {

    private fun mod(old: String, new: String): String {
        assertTrue("fixture must contain '$old'", SAMPLE_PLAN.contains(old))
        return SAMPLE_PLAN.replace(old, new)
    }

    @Test
    fun sampleParsesCleanly() {
        val out = parsedSample()
        assertTrue(out.errors.toString(), out.errors.isEmpty())
        val cfg = out.config
        assertNotNull(cfg)
        cfg!!
        assertEquals(LocalDate.of(2026, 11, 30), cfg.settings.anchor)
        val integrity = PaceEngine.integrity(cfg)
        assertTrue(integrity.messages.toString(), integrity.ok)
        assertEquals(47, integrity.readingDays)
        assertEquals(
            listOf(Segment(GroupId.A, 1, 6), Segment(GroupId.B, 7, 42), Segment(GroupId.C, 43, 53)),
            cfg.segments
        )
        assertEquals(4, out.log.size)
        assertEquals(18, cfg.exams.size)
        assertEquals(6, cfg.mockDates.size)
        assertEquals(5, cfg.rounds.size)
        assertEquals(1, cfg.settings.paceRoundId)
    }

    @Test
    fun groupTotalMismatchIsOnlyAWarning() {
        val out = parsedSample()
        assertTrue(out.warnings.any { it.text.contains("Group A") })
    }

    @Test
    fun persianDigitsAreAccepted() {
        val text = mod("start: 1405-09-09", "start: \u06F1\u06F4\u06F0\u06F5-\u06F0\u06F9-\u06F0\u06F9")
        val out = PlanText.parse(text, BLANK_CONFIG)
        assertTrue(out.errors.toString(), out.errors.isEmpty())
        assertEquals(LocalDate.of(2026, 11, 30), out.config!!.settings.anchor)
    }

    @Test
    fun gregorianDatesAreAccepted() {
        val exam = Jalali.toGregorian(JDate(1406, 2, 9))
        val text = mod("start: 1405-09-09", "start: 2026-11-30").replace("exam: 1406-02-09", "exam: $exam")
        val out = PlanText.parse(text, BLANK_CONFIG)
        assertTrue(out.errors.toString(), out.errors.isEmpty())
        assertEquals(LocalDate.of(2026, 11, 30), out.config!!.settings.anchor)
        assertEquals(exam, out.config!!.settings.exam)
    }

    @Test
    fun missingSectionsKeepCurrentValues() {
        val current = parsedSample().config!!
        val currentChanged = current.copy(settings = current.settings.copy(hoursPerDay = 7.0))
        val out = PlanText.parse("PLAN v1\n[MOCKS]\n1405-09-22\n", currentChanged)
        assertTrue(out.errors.isEmpty())
        val cfg = out.config!!
        assertEquals(1, cfg.mockDates.size)
        assertEquals(7.0, cfg.settings.hoursPerDay, 0.0)
        assertEquals(currentChanged.exams, cfg.exams)
        assertEquals(currentChanged.groups, cfg.groups)
        assertEquals(currentChanged.rounds, cfg.rounds)
        assertEquals(currentChanged.subjects, cfg.subjects)
        assertTrue(out.log.isEmpty())
    }

    @Test
    fun badDateIsAnErrorWithLineNumber() {
        val out = PlanText.parse(mod("start: 1405-09-09", "start: 1405-13-40"), BLANK_CONFIG)
        assertNull(out.config)
        assertTrue(out.errors.any { it.line == 3 && it.text.contains("Bad date") })
    }

    @Test
    fun unknownSectionIsAnError() {
        val out = PlanText.parse(mod("[MOCKS]", "[MOCKZ]"), BLANK_CONFIG)
        assertNull(out.config)
        assertTrue(out.errors.any { it.text.contains("Unknown section") && it.line != null })
    }

    @Test
    fun unparsableNumberIsAnError() {
        val out = PlanText.parse(mod("block_minutes: 30", "block_minutes: abc"), BLANK_CONFIG)
        assertNull(out.config)
        assertTrue(out.errors.any { it.line == 6 })
    }

    @Test
    fun examOutsideEveryRoundIsAnError() {
        val out = PlanText.parse(mod("6 | 1 | 1405-10-25", "6 | 1 | 1407-10-25"), BLANK_CONFIG)
        assertNull(out.config)
        assertTrue(out.errors.any { it.text.contains("outside") && it.line != null })
    }

    @Test
    fun missingHeaderIsAnError() {
        val out = PlanText.parse("[SETTINGS]\nstart: 1405-09-09\n", BLANK_CONFIG)
        assertNull(out.config)
        assertEquals(1, out.errors.size)
    }

    @Test
    fun unknownKeyIsOnlyAWarning() {
        val out = PlanText.parse("PLAN v1\n[SETTINGS]\nfoo: 1\n", BLANK_CONFIG)
        assertTrue(out.errors.isEmpty())
        assertTrue(out.warnings.any { it.text.contains("foo") && it.line == 3 })
        assertNotNull(out.config)
    }

    @Test
    fun unknownLogSubjectWarnsAndIsKept() {
        val out = PlanText.parse(SAMPLE_PLAN + "Day 5: Dermatology 20\n", BLANK_CONFIG)
        assertTrue(out.errors.isEmpty())
        assertEquals(5, out.log.size)
        assertTrue(out.warnings.any { it.text.contains("Dermatology") })
    }

    @Test
    fun pastingSamePlanAgainChangesNothing() {
        val first = parsedSample()
        assertTrue(first.changes.isNotEmpty())
        val second = PlanText.parse(SAMPLE_PLAN, first.config!!)
        assertTrue(second.changes.toString(), second.changes.isEmpty())
        assertEquals(first.config, second.config)
        assertEquals(first.log, second.log)
    }

    @Test
    fun writeThenParseRoundTrips() {
        val first = parsedSample()
        val cfg = first.config!!
        val text = PlanText.write(cfg, first.log)
        val back = PlanText.parse(text, cfg)
        assertTrue(back.errors.toString(), back.errors.isEmpty())
        assertEquals(cfg, back.config)
        assertEquals(first.log, back.log)
    }

    @Test
    fun manualSegmentsRoundTrip() {
        val first = parsedSample()
        val cfg = first.config!!
        val manual = cfg.copy(
            settings = cfg.settings.copy(placeholderSegments = false),
            segments = listOf(Segment(GroupId.C, 1, 10), Segment(GroupId.A, 11, 20), Segment(GroupId.B, 21, 53))
        )
        val text = PlanText.write(manual, first.log)
        assertTrue(text.contains("[SEGMENTS]"))
        val back = PlanText.parse(text, manual)
        assertTrue(back.errors.toString(), back.errors.isEmpty())
        assertEquals(manual, back.config)
    }

    @Test
    fun placeholderPlanDoesNotWriteSegments() {
        val first = parsedSample()
        assertTrue(!PlanText.write(first.config!!, first.log).contains("[SEGMENTS]"))
    }
}
