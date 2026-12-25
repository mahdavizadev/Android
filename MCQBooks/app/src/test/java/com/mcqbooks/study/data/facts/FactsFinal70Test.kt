package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.junit.Assert.*
import org.junit.Test

class FactsFinal70Test {
    private fun fact(
        id: String,
        text: String,
        final70: Boolean = true,
        deleted: Boolean = false,
        mine: Boolean = false,
        image: String? = null,
        book: String = "Book",
        page: Int = 1,
        overrides: String = "{}",
        table: String = "", row: String = "", col: String = "",
    ) = FactEntity(
        id, book, "Topic", page, text, 2, "other", "", table, row, col,
        final70, mine, null, image, overrides, deleted, page.toLong(), 1L,
    )

    @Test fun exportContainsOnlySelectedNonDeletedFactsInBookAndPageOrder() {
        val source = listOf(
            fact("late", "late", book = "B", page = 2),
            fact("off", "not selected", final70 = false),
            fact("deleted", "deleted", deleted = true),
            fact("early", "early", book = "A", page = 1),
        )
        val root = Json.parseToJsonElement(buildFinal70ExportJson(source)).jsonObject
        assertEquals("mcqbooks-facts", root.getValue("format").jsonPrimitive.contentOrNull!!)
        val ids = root.getValue("facts").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.contentOrNull!! }
        assertEquals(listOf("early", "late"), ids)
    }

    @Test fun exportAppliesPersonalOverridesAndKeepsUserWrittenFacts() {
        val edited = fact("edited", "source", overrides = """{"text":"my wording","stars":3,"type":"drug","drugs":"drug X","final70":true}""")
        val mine = fact("mine-1", "my fact", mine = true)
        val notSelected = fact("not-selected", "not in final", final70 = false)
        val root = Json.parseToJsonElement(buildFinal70ExportJson(listOf(edited, mine, notSelected))).jsonObject
        val rows = root.getValue("facts").jsonArray.map { it.jsonObject }
        assertEquals(2, rows.size)
        val editedRow = rows.first { it.getValue("id").jsonPrimitive.contentOrNull!! == "edited" }
        assertEquals("my wording", editedRow.getValue("text").jsonPrimitive.contentOrNull!!)
        assertEquals(3, editedRow.getValue("stars").jsonPrimitive.contentOrNull!!.toInt())
        assertEquals("drug", editedRow.getValue("type").jsonPrimitive.contentOrNull!!)
        assertEquals("drug X", editedRow.getValue("drugs").jsonPrimitive.contentOrNull!!)
        assertTrue(rows.any { it.getValue("id").jsonPrimitive.contentOrNull!! == "mine-1" })
    }

    @Test fun estimateUses3500CharactersPerPageAnd400PerImage() {
        val rows = listOf(
            fact("a", "x".repeat(3000)),
            fact("b", "y".repeat(1), image = "jpeg"),
            fact("off", "z".repeat(5000), final70 = false),
        )
        assertEquals(1, estimateFinal70Pages(rows))
        assertEquals(2, estimateFinal70Pages(rows + fact("c", "z".repeat(200))))
    }

    @Test fun deletedAndUnselectedFactsDoNotAffectEstimate() {
        assertEquals(0, estimateFinal70Pages(listOf(
            fact("deleted", "x".repeat(9000), deleted = true),
            fact("unselected", "x".repeat(9000), final70 = false),
        )))
    }
    @Test fun exportRetainsChapterNumberAndTitle() {
        val chapterFact = fact("chapter-8", "fact").copy(chapter = 8, chapterTitle = "Respiratory")
        val row = Json.parseToJsonElement(buildFinal70ExportJson(listOf(chapterFact)))
            .jsonObject.getValue("facts").jsonArray.single().jsonObject
        assertEquals(8, row.getValue("chapter").jsonPrimitive.content.toInt())
        assertEquals("Respiratory", row.getValue("chapterTitle").jsonPrimitive.content)
    }

    @Test fun hideAnswerDelimitersDoNotCountTowardPageEstimate() {
        assertEquals(1, estimateFinal70Pages(listOf(fact("braced", "{{" + "x".repeat(3499) + "}}"))))
    }

    @Test fun pdfUsesOnlySelectedActiveFactsInTheEstablishedOrder() {
        val rows = listOf(
            fact("late", "late", book = "B", page = 2),
            fact("off", "not selected", final70 = false),
            fact("deleted", "deleted", deleted = true),
            fact("early", "early", book = "A", page = 1),
        )
        assertEquals(listOf("early", "late"), final70PdfFacts(rows).map { it.id })
    }

    @Test fun markedLinesAndTableCellsAreCountedSeparately() {
        val lines = (1..10).map { fact("line-$it", "line $it") }
        val cells = (1..4).map { fact("cell-$it", "cell $it", table = "Comparison", row = "Row $it", col = "Column") }
        assertEquals(10, final70Facts(lines + cells).size)
        assertEquals(4, final70TableCells(lines + cells).size)
        assertEquals(10, final70PdfFacts(lines + cells).size)
        assertEquals(4, final70PdfTableCells(lines + cells).size)
    }

    @Test fun syntheticPrintFixtureSeparatesPersianLinesAndFourColumnTable() {
        val picture = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDABALDA4MChAODQ4SERATGCgaGBYWGDEjJR0oOjM9PDkzODdASFxOQERXRTc4UG1RV19iZ2hnPk1xeXBkeFxlZ2P/2wBDARESEhgVGC8aGi9jQjhCY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2NjY2P/wAARCAABAAEDASIAAhEBAxEB/8QAHwAAAQUBAQEBAQEAAAAAAAAAAAECAwQFBgcICQoL/8QAtRAAAgEDAwIEAwUFBAQAAAF9AQIDAAQRBRIhMUEGE1FhByJxFDKBkaEII0KxwRVS0fAkM2JyggkKFhcYGRolJicoKSo0NTY3ODk6Q0RFRkdISUpTVFVWV1hZWmNkZWZnaGlqc3R1dnd4eXqDhIWGh4iJipKTlJWWl5iZmqKjpKWmp6ipqrKztLW2t7i5usLDxMXGx8jJytLT1NXW19jZ2uHi4+Tl5ufo6erx8vP09fb3+Pn6/8QAHwEAAwEBAQEBAQEAAAAAAAAECAwQFBgcICQoL/8QAtREAAgECBAQDBAcFBAQAAQJ3AAECAxEEBSExBhJBUQdhcRMiMoEIFEKRobHBCSMzUvAVYnLRChYkNOEl8RcYGRomJygpKjU2Nzg5OkNERUZHSElKU1RVVldYWVpjZGVmZ2hpanN0dXZ3eHl6goOEhYaHiImKkpOUlZaXmJmaoqOkpaanqKmqsrO0tba3uLm6wsPExcbHyMnK0tPU1dbX2Nna4uPk5ebn6Onq8vP09fb3+Pn6/9oADAMBAAIRAxEAPwD0CiiigD//2Q=="
        val sample = listOf(
            fact("short-fa", "تشخیص DVT (deep vein thrombosis) است؛ پاسخ {{آمبولی ریه}}"),
            fact("long-fa", ("در بررسی hypoxemia و A-a gradient، پاسخ {{افزایش گرادیان}} است. ").repeat(8)),
            fact("cell-1", "Mechanism", image = picture, table = "Four-column comparison", row = "Row A", col = "Mechanism"),
            fact("cell-2", "Low", table = "Four-column comparison", row = "Row A", col = "PaCO2"),
            fact("cell-3", "High", table = "Four-column comparison", row = "Row A", col = "A-a gradient"),
            fact("cell-4", "Normal", table = "Four-column comparison", row = "Row A", col = "Oxygen response"),
        )
        assertEquals(2, final70Facts(sample).size)
        assertEquals(4, final70TableCells(sample).size)
        assertTrue(final70TableCells(sample).first().image!!.isNotBlank())
        assertEquals("Before the answer after", final70PdfText("Before {{the answer}} after"))
    }

    @Test fun pdfRemovesAnswerBracesWithoutChangingTheStoredFact() {
        val original = "Before {{the answer}} after"
        assertEquals("Before the answer after", final70PdfText(original))
        assertEquals(original, fact("braces", original).text)
    }

    @Test fun exportIncludesMarkedLinesAndCellsWithEditsButNeverDeletedFacts() {
        val markedLine = fact("marked-line", "line")
        val markedCell = fact("marked-cell", "cell", table = "Table A", row = "Row 1", col = "Column 1")
        val edited = fact(
            "edited", "original",
            overrides = """{"text":"my edit","stars":3,"type":"drug","drugs":"drug A","final70":true}"""
        )
        val deleted = fact("deleted-final70", "deleted", deleted = true)
        val root = Json.parseToJsonElement(
            buildFinal70ExportJson(listOf(markedLine, markedCell, edited, deleted))
        ).jsonObject
        assertEquals("mcqbooks-facts", root.getValue("format").jsonPrimitive.content)
        assertEquals(1, root.getValue("version").jsonPrimitive.content.toInt())
        val rows = root.getValue("facts").jsonArray.map { it.jsonObject }
        assertEquals(setOf("marked-line", "marked-cell", "edited"), rows.map {
            it.getValue("id").jsonPrimitive.content
        }.toSet())
        val cell = rows.single { it.getValue("id").jsonPrimitive.content == "marked-cell" }
        assertEquals("Table A", cell.getValue("table").jsonPrimitive.content)
        assertEquals("Row 1", cell.getValue("row").jsonPrimitive.content)
        assertEquals("Column 1", cell.getValue("col").jsonPrimitive.content)
        val editedRow = rows.single { it.getValue("id").jsonPrimitive.content == "edited" }
        assertEquals("my edit", editedRow.getValue("text").jsonPrimitive.content)
        assertEquals(3, editedRow.getValue("stars").jsonPrimitive.content.toInt())
        assertEquals("drug", editedRow.getValue("type").jsonPrimitive.content)
        assertEquals("drug A", editedRow.getValue("drugs").jsonPrimitive.content)
        assertEquals(true, editedRow.getValue("final70").jsonPrimitive.content.toBoolean())
    }

}
