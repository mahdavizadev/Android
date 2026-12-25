package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsReaderModelTest {
    private fun fact(
        id: String,
        page: Int = 1,
        sort: Long = 1,
        table: String = "",
        row: String = "",
        col: String = "",
        topic: String = "Topic",
        text: String = "value",
    ) = FactEntity(
        id = id, book = "Book", topic = topic, page = page, text = text, stars = 1,
        type = "other", drugs = "", tableName = table, rowName = row, colName = col,
        final70 = false, mine = false, q = null, image = null, overridesJson = "{}",
        deleted = false, sortOrder = sort, importedAt = 1L,
    )

    @Test fun tableRowsShareTheirColumnHeaderOrder() {
        val rows = listOf(
            fact("a", sort = 1, table = "Hypoxemia mechanisms", row = "Low FiO2", col = "PaCO2"),
            fact("b", sort = 2, table = "Hypoxemia mechanisms", row = "Low FiO2", col = "A-a gradient"),
            fact("c", sort = 3, table = "Hypoxemia mechanisms", row = "Shunt", col = "PaCO2"),
            fact("d", sort = 4, table = "Hypoxemia mechanisms", row = "Shunt", col = "A-a gradient"),
        )
        val lines = buildFactsReaderLines(rows)
        val tableRows = lines.filter { it.rowName != null }
        assertEquals(listOf("PaCO2", "A-a gradient"), tableRows.first().tableColumns)
        assertEquals(tableRows.first().tableColumns, tableRows.last().tableColumns)
        assertEquals(2, tableRows.size)
    }

    @Test fun headerAndRowsOfOneTableShareOneScrollKey() {
        val lines = buildFactsReaderLines(listOf(
            fact("a", sort = 1, table = "T", row = "r1", col = "c"),
            fact("b", sort = 2, table = "t", row = "r2", col = "c"),
        ))
        assertEquals(3, lines.size)
        assertEquals(1, lines.map { it.tableKey }.distinct().size)
    }

    @Test fun emptyChapterProducesNoItems() {
        assertTrue(buildFactsReaderLines(emptyList()).isEmpty())
    }

    @Test fun tableRowsWithMissingAndExtraCellsRemainSeparateAndSafe() {
        val rows = listOf(
            fact("a", sort = 1, table = "Dose Table", row = "Adult", col = "Dose"),
            fact("b", sort = 2, table = "Dose Table", row = "Adult", col = "Route"),
            fact("c", sort = 3, table = "Dose Table", row = "Child", col = "Dose"),
            fact("d", sort = 4, table = "Dose Table", row = "Neonate", col = "Dose"),
            fact("e", sort = 5, table = "Dose Table", row = "Neonate", col = "Route"),
            fact("f", sort = 6, table = "Dose Table", row = "Neonate", col = "Notes"),
        )
        val lines = buildFactsReaderLines(rows)
        val header = lines.single { it.tableTitle != null }
        val tableRows = lines.filter { it.rowName != null }

        assertEquals(6, header.table.size)
        assertEquals(listOf(2, 1, 3), tableRows.map { it.table.size })
        assertEquals(lines.size, lines.map { it.key }.distinct().size)
    }

    @Test fun specialCharactersAndRepeatedTableNamesDoNotCreateDuplicateKeys() {
        val rows = listOf(
            fact("id:α/1?[]", sort = 1, table = "Table / A", row = "r1", col = "c1", topic = "Topic A"),
            fact("id:α/2?[]", sort = 2, table = "table / a", row = "r2", col = "c1", topic = "Topic A"),
            fact("id:β/1?[]", sort = 3, table = "Table / A", row = "r1", col = "c1", topic = "Topic B"),
            fact("plain:<chapter>#1", sort = 4, text = "Long text " + "x".repeat(100_000)),
        )
        val lines = buildFactsReaderLines(rows)
        assertEquals(lines.size, lines.map { it.key }.distinct().size)
        assertEquals(2, lines.count { it.tableTitle != null })
        assertTrue(lines.any { it.fact?.id == "plain:<chapter>#1" })
        assertEquals(100_010, lines.single { it.fact?.id == "plain:<chapter>#1" }.fact?.text?.length)
    }

    @Test fun hugeTableIsSplitIntoBoundedRowItems() {
        val rows = (1..1500).map { row ->
            fact("cell-$row-a", sort = row.toLong() * 2, table = "Large", row = "row-$row", col = "A")
        } + (1..1500).map { row ->
            fact("cell-$row-b", sort = row.toLong() * 2 + 1, table = "Large", row = "row-$row", col = "B")
        }
        val lines = buildFactsReaderLines(rows)
        assertEquals(1501, lines.size) // one title plus one lazy item per row
        assertTrue(lines.filter { it.rowName != null }.all { it.table.size == 2 })
        assertEquals(lines.size, lines.map { it.key }.distinct().size)
    }

    @Test fun savedScrollIndexIsClampedForEmptyAndShortChapters() {
        assertEquals(0, safeReaderStartIndex(100, 0))
        assertEquals(0, safeReaderStartIndex(100, 1))
        assertEquals(2, safeReaderStartIndex(100, 3))
        assertEquals(0, safeReaderStartIndex(-5, 3))
    }
}
