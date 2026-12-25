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

    @Test fun pdfRemovesAnswerBracesWithoutChangingTheStoredFact() {
        val original = "Before {{the answer}} after"
        assertEquals("Before the answer after", final70PdfText(original))
        assertEquals(original, fact("braces", original).text)
    }

}