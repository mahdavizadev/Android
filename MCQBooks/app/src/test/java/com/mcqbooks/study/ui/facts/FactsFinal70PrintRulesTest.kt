package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.final70PdfFacts
import com.mcqbooks.study.data.facts.final70PdfTableCells
import com.mcqbooks.study.data.facts.final70PdfText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsFinal70PrintRulesTest {
    private fun fact(
        id: String,
        text: String,
        order: Long,
        table: String = "",
        row: String = "",
        col: String = "",
    ) = FactEntity(
        id, "Test book", "Test topic", 1, text, 2, "other", "",
        table, row, col, true, false, null, null, "{}", false, order, 1L,
    ).copy(chapter = 1, chapterTitle = "Respiratory")

    @Test
    fun final70KeepsAnswersAndSeparatesCompleteTableCellsFromLines() {
        val line = fact("line", "The treatment is {{heparin}}.", 1)
        val tableCell = fact("cell", "Mechanism", 2, "Comparison", "Row A", "Mechanism")
        val partialCoordinates = fact("partial", "A note with {{important text}}.", 3, "Legacy table label")

        val selected = listOf(line, tableCell, partialCoordinates)

        assertEquals(setOf("line", "partial"), final70PdfFacts(selected).map { it.id }.toSet())
        assertEquals(listOf("cell"), final70PdfTableCells(selected).map { it.id })
        assertEquals("The treatment is heparin.", final70PdfText(line.text))
        assertEquals("A note with important text.", final70PdfText(partialCoordinates.text))
    }
    @Test
    fun activePrintRendererKeepsPersianArrowsAndIsolatesSignedNumberRuns() {
        val stored = "COPD: ائوزینوفیل ≥100 → افزودن ICS"
        assertEquals("COPD: ائوزینوفیل ≥100 ← افزودن ICS", pdfDisplayText(stored))
        assertEquals(stored, fact("stored", stored, 8).text)

        val numeric = "شدت ARDS: خفیف 200-300، شدید <100"
        val bidi = readerBidiText(numeric, true)
        assertTrue(bidi.contains("\u2066" + "200-300" + "\u2069"))
        assertTrue(bidi.contains("\u2066" + "<100" + "\u2069"))
        assertEquals(numeric, bidi.replace("\u2066", "").replace("\u2069", ""))
    }

}
