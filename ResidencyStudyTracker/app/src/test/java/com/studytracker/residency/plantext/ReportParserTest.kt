package com.studytracker.residency.plantext

import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Entry
import com.studytracker.residency.domain.Mock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportParserTest {
    private val cfg = parsedSample().config!!

    @Test
    fun readingExample() {
        val out = ReportParser.parse(
            "Day 6 (14 Azar): Cardiology 120, Rheumatology 90 | sheet: yes | anki: 60", cfg, emptyList()
        )
        assertNull(out.question)
        assertEquals(1, out.days.size)
        val d = out.days[0]
        assertEquals(cfg.dateOf(6), d.date)
        assertEquals(listOf(Entry("Cardiology", 120), Entry("Rheumatology", 90)), d.entries)
        assertEquals("yes", d.sheet)
        assertEquals(60, d.anki)
        assertNull(d.mock)
    }

    @Test
    fun mockExample() {
        val out = ReportParser.parse(
            "Day 14: mock 1, score 62% | sheet review: GI, hematology | anki: 40", cfg, emptyList()
        )
        assertNull(out.question)
        val d = out.days.single()
        assertEquals(cfg.dateOf(14), d.date)
        assertEquals(Mock(1, "62%"), d.mock)
        assertEquals("GI, hematology", d.sheet)
        assertEquals(40, d.anki)
        assertTrue(d.entries.isEmpty())
    }

    @Test
    fun jalaliDateWithoutYearUsesPlanYear() {
        val out = ReportParser.parse("14 Azar: cardiology 10", cfg, emptyList())
        assertNull(out.question)
        assertEquals(cfg.dateOf(6), out.days.single().date)
        assertEquals("Cardiology", out.days.single().entries.single().subject)
    }

    @Test
    fun missingPagesAsksOneQuestionAndSavesNothing() {
        val out = ReportParser.parse("Day 6: Cardiology", cfg, emptyList())
        assertNotNull(out.question)
        assertTrue(out.days.isEmpty())
    }

    @Test
    fun conflictingDayAndDateAsksQuestion() {
        val out = ReportParser.parse("Day 6 (15 Azar): Cardiology 10", cfg, emptyList())
        assertNotNull(out.question)
        assertTrue(out.days.isEmpty())
    }

    @Test
    fun multiLineBackfillAndReplacement() {
        val existing = listOf(DayLog(cfg.dateOf(2), emptyList(), null, null, null, ""))
        val out = ReportParser.parse(
            "Day 2: Cardiology 50\nDay 3: Pulmonology 40, Mystery 5", cfg, existing
        )
        assertNull(out.question)
        assertEquals(2, out.days.size)
        assertTrue(out.warnings.any { it.text.contains("Replaces") })
        assertTrue(out.warnings.any { it.text.contains("Mystery") })
    }

    @Test
    fun persianDigitsInReport() {
        val out = ReportParser.parse("Day \u06F6: Cardiology \u06F1\u06F2\u06F0", cfg, emptyList())
        assertNull(out.question)
        assertEquals(120, out.days.single().entries.single().pages)
    }

    @Test
    fun emptyTextAsksQuestion() {
        assertNotNull(ReportParser.parse("  \n ", cfg, emptyList()).question)
    }
}
