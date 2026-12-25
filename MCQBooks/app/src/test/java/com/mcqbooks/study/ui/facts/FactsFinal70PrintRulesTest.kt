package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.final70PdfFacts
import com.mcqbooks.study.data.facts.final70PdfTableCells
import com.mcqbooks.study.data.facts.final70PdfText
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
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
    fun persianPdfArrowsAreReversedForDisplayWithoutChangingStoredTextOrEnglishArrows() {
        val stored = "جهت جریان → و نتیجه ⇒"
        assertEquals("جهت جریان ← و نتیجه ⇐", factsPdfDisplayText(stored))
        val storedFact = fact("arrows", stored, 7)
        assertEquals(stored, storedFact.text)
        assertEquals("A → B ⇒ C", factsPdfDisplayText("A → B ⇒ C"))
        assertEquals("متن 200-300 و <100", factsPdfDisplayText("متن 200-300 و <100"))
    }

}
