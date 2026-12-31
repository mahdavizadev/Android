package com.mcqbooks.study.data.importer

import org.junit.Assert.assertEquals
import org.junit.Test

class CardNumbersTest {
    @Test fun missingNumbersStayMissing() {
        val rows = listOf(TextRow("a", 1, 4, 0, false), TextRow("b", 1, 6, 1, false))
        assertEquals(emptyMap<String, Int>(), missingTextNumbers(rows))
    }

    @Test fun rowsWithoutNumberGoAfterTheLast() {
        val rows = listOf(TextRow("a", 1, 6, 0, false), TextRow("new", 1, 1_000_000, 2, false), TextRow("zero", 1, 0, 1, false))
        assertEquals(mapOf("zero" to 7, "new" to 8), missingTextNumbers(rows))
    }

    private fun row(qid: String, number: Int, sortKey: Long, card: Int?, manual: Boolean = false) =
        CardRow(qid, 1, number, sortKey, false, manual, card)

    @Test fun closedGapsGetTheCardNumbersBack() {
        val rows = listOf(row("a", 1, 0, 4), row("b", 2, 1, 6), row("exam_x", 1, 2, 1))
        assertEquals(mapOf("a" to 4, "b" to 6), numbersFromCards(rows))
    }

    @Test fun oldRecoveredQuestionLeavesTheStart() {
        val rows = listOf(
            row("r_1", 1, 300_000, null, manual = true), row("a", 2, 100_000, 3), row("b", 3, 200_000, 4),
            row("c", 4, 400_000, 6),
        )
        assertEquals(mapOf("r_1" to 5, "a" to 3, "b" to 4, "c" to 6), numbersFromCards(rows))
    }

    @Test fun oldRecoveredQuestionAfterImportingAgain() {
        val rows = listOf(row("a", 2, 0, 3), row("b", 3, 1, 4), row("c", 4, 2, 6), row("r_1", 1, 300_000, null, manual = true))
        assertEquals(5, numbersFromCards(rows)["r_1"])
    }
}
