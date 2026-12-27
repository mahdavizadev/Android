package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsStudiedOrderTest {
    private fun fact(
        id: String,
        page: Int = 1,
        sort: Long = 1,
        table: String = "",
        row: String = "",
        col: String = "",
        topic: String = "Topic",
        book: String = "Book",
        chapter: Int = 1,
    ) = FactEntity(
        id = id, book = book, topic = topic, page = page, text = id, stars = 1,
        type = "other", drugs = "", tableName = table, rowName = row, colName = col,
        final70 = false, mine = false, q = null, image = null, overridesJson = "{}",
        deleted = false, sortOrder = sort, importedAt = 1L, chapter = chapter,
    )

    @Test fun screenOrderFollowsPageNotImportSortOrder() {
        val rows = listOf(
            fact("late", page = 20, sort = 1),
            fact("early", page = 2, sort = 2),
            fact("mid", page = 10, sort = 3),
        )
        assertEquals(
            listOf(listOf("early"), listOf("mid"), listOf("late")),
            screenOrderUnitsForBook(rows, "Book"),
        )
    }

    @Test fun tableRowIsOneUnitIncludingNewlyImportedCell() {
        val base = listOf(
            fact("c1", page = 1, sort = 1, table = "T", row = "R1", col = "A"),
            fact("c2", page = 1, sort = 2, table = "T", row = "R1", col = "B"),
            fact("after", page = 2, sort = 3),
        )
        assertEquals(listOf(listOf("c1", "c2"), listOf("after")), screenOrderUnitsForBook(base, "Book"))

        val withNew = base + fact("c3", page = 1, sort = 4, table = "T", row = "R1", col = "C")
        val units = screenOrderUnitsForBook(withNew, "Book")
        assertTrue(units.any { it.toSet() == setOf("c1", "c2", "c3") })
        assertEquals(listOf("after"), units.last())
    }

    @Test fun canMarkPartialRowWhenPriorUnitsStudied() {
        val units = listOf(listOf("a"), listOf("c1", "c2", "c3"), listOf("z"))
        val partial = setOf("a", "c1", "c2")
        assertTrue(canMarkStudiedUnit(units, 1, partial))
        assertFalse(canMarkStudiedUnit(units, 2, partial))
        val full = partial + "c3"
        assertFalse(canMarkStudiedUnit(units, 1, full))
        assertTrue(canMarkStudiedUnit(units, 2, full))
    }

    @Test fun partialRowButtonActionIsMarkNeverUnmark() {
        // New cell imported: can still mark the row → must MARK, not UNMARK.
        assertEquals(
            StudiedRowButtonAction.MARK,
            studiedRowButtonAction(canMark = true, hasAnyStudied = true),
        )
        assertEquals(
            StudiedRowButtonAction.UNMARK,
            studiedRowButtonAction(canMark = false, hasAnyStudied = true),
        )
        assertEquals(
            StudiedRowButtonAction.MARK,
            studiedRowButtonAction(canMark = true, hasAnyStudied = false),
        )
        assertEquals(
            StudiedRowButtonAction.NONE,
            studiedRowButtonAction(canMark = false, hasAnyStudied = false),
        )
    }
}
