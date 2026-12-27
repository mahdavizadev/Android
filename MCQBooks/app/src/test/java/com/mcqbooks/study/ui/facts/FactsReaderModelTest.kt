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

    @Test fun wholeBookTableJoinsTopicsAndSortsPersianWeeksNumerically() {
        val rows = listOf(
            fact("week10", page = 2, sort = 1, table = "Summary: weeks", row = "Week 10", col = "Week", topic = "Later", text = "۱۰"),
            fact("week2-a", page = 8, sort = 2, table = "Summary: weeks", row = "Week 2", col = "Week", topic = "Early", text = "۲"),
            fact("week2-b", page = 9, sort = 3, table = "summary: WEEKS ", row = " week 2 ", col = " Topic ", topic = "Other", text = "Growth"),
        )
        val lines = buildWholeBookTableLines(rows, " SUMMARY: WEEKS ")
        assertEquals(1, lines.count { it.tableTitle != null })
        val tableRows = lines.filter { it.rowName != null }
        assertEquals(listOf("Week 2", "Week 10"), tableRows.map { it.rowName })
        assertEquals(2, tableRows.first().table.size)
        assertEquals(listOf("Week", "Topic"), tableRows.first().tableColumns)
    }

    @Test fun allBooksTableKeepsBookAndPageOnEachJoinedRow() {
        val rows = listOf(
            fact("a", page = 2, table = "Pathology: Heart", row = "Function", col = "Finding", topic = "A").copy(book = "Book A", text = "Normal"),
            fact("b", page = 8, table = "pathology: heart", row = "Function", col = "Finding", topic = "B").copy(book = "Book B", text = "Reduced"),
        )
        val lines = buildAllBooksTableLines(rows, "Pathology: Heart")
        assertEquals(1, lines.count { it.tableTitle != null })
        val joinedRows = lines.filter { it.rowName != null }
        assertEquals(2, joinedRows.size)
        assertTrue(joinedRows.any { it.rowName!!.contains("Book A") && it.rowName!!.contains("p.2") })
        assertTrue(joinedRows.any { it.rowName!!.contains("Book B") && it.rowName!!.contains("p.8") })
        assertEquals(setOf("Normal", "Reduced"), joinedRows.map { it.table.single().text }.toSet())
    }

    @Test fun wholeBookTableMatchesColumnAndRowNamesIgnoringCaseAndOuterSpaces() {
        val rows = listOf(
            fact("a", page = 1, table = "Pathology: Heart", row = " Left ventricle ", col = " Function ", topic = "Chapter 1"),
            fact("b", page = 3, table = "pathology: heart", row = "left VENTRICLE", col = "function", topic = "Chapter 4"),
        )
        val lines = buildWholeBookTableLines(rows, "PATHOLOGY: HEART")
        val row = lines.single { it.rowName != null }
        assertEquals(2, row.table.size)
        assertEquals(listOf("Function"), row.tableColumns)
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

    /** Mirrors FactsRepository.screenOrderUnits for pure unit testing. */
    private fun screenOrderUnits(facts: List<FactEntity>, book: String): List<List<String>> {
        val bookFacts = facts.filter { !it.deleted && it.book == book }
        val units = mutableListOf<List<String>>()
        val byChapter = bookFacts.groupBy { it.chapter }.toSortedMap()
        for ((_, chFacts) in byChapter) {
            val lines = buildFactsReaderLines(chFacts)
            for (line in lines) {
                when {
                    line.fact != null -> units += listOf(line.fact.id)
                    line.rowName != null && line.table.isNotEmpty() -> units += line.table.map { it.id }
                }
            }
        }
        return units
    }

    @Test fun screenOrderFollowsPageNotImportSortOrder() {
        // Later pages imported first (lower sortOrder) must not reorder the screen.
        val rows = listOf(
            fact("late", page = 20, sort = 1, text = "late page"),
            fact("early", page = 2, sort = 2, text = "early page"),
            fact("mid", page = 10, sort = 3, text = "mid page"),
        )
        val units = screenOrderUnits(rows, "Book")
        assertEquals(listOf(listOf("early"), listOf("mid"), listOf("late")), units)
    }

    @Test fun tableRowIsOneUnitAndPartialNewCellKeepsSameUnit() {
        val base = listOf(
            fact("c1", page = 1, sort = 1, table = "T", row = "R1", col = "A"),
            fact("c2", page = 1, sort = 2, table = "T", row = "R1", col = "B"),
            fact("after", page = 2, sort = 3, text = "after table"),
        )
        val units = screenOrderUnits(base, "Book")
        assertEquals(listOf(listOf("c1", "c2"), listOf("after")), units)

        // New cell imported onto an already-studied row joins the same unit.
        val withNew = base + fact("c3", page = 1, sort = 4, table = "T", row = "R1", col = "C")
        val units2 = screenOrderUnits(withNew, "Book")
        assertEquals(1, units2.count { "c1" in it })
        assertTrue(units2.any { it.toSet() == setOf("c1", "c2", "c3") })
        // After-row fact stays after the table unit.
        assertEquals(listOf("after"), units2.last())
    }

    @Test fun canMarkPartialRowWhenPriorUnitsStudied() {
        val units = listOf(listOf("a"), listOf("c1", "c2", "c3"), listOf("z"))
        val studied = setOf("a", "c1", "c2") // c3 is a new unstudied cell
        fun canMark(id: String): Boolean {
            val idx = units.indexOfFirst { id in it }
            if (idx < 0) return false
            if (units[idx].all { it in studied }) return false
            for (i in 0 until idx) if (units[i].any { it !in studied }) return false
            return true
        }
        assertTrue(canMark("c3"))
        assertTrue(canMark("c1")) // still markable until whole unit done
        assertTrue(!canMark("z")) // blocked by partial table unit
        // After completing the row, later facts unlock
        val studiedFull = studied + "c3"
        fun canMark2(id: String): Boolean {
            val idx = units.indexOfFirst { id in it }
            if (idx < 0) return false
            if (units[idx].all { it in studiedFull }) return false
            for (i in 0 until idx) if (units[i].any { it !in studiedFull }) return false
            return true
        }
        assertTrue(canMark2("z"))
        assertTrue(!canMark2("c1"))
    }
}
