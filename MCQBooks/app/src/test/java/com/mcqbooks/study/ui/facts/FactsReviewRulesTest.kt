package com.mcqbooks.study.ui.facts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsReviewRulesTest {
    private val units = listOf(listOf("a"), listOf("b1", "b2"), listOf("c"))

    @Test fun throughAndFromCoverWholeRows() {
        assertEquals(listOf("a", "b1", "b2"), idsThrough(units, "b2"))
        assertEquals(listOf("b1", "b2", "c"), idsFrom(units, "b1"))
        assertEquals(emptyList<String>(), idsFrom(units, "missing"))
    }

    @Test fun firstOpenUnitFindsPartialRow() {
        assertEquals(1, firstOpenUnit(units, setOf("a", "b1")))
        assertEquals(-1, firstOpenUnit(units, setOf("a", "b1", "b2", "c")))
    }

    @Test fun labelsAreNotQuestionMarks() {
        assertTrue(hasQuestionMark("fever #2"))
        assertFalse(hasQuestionMark("steps #alg #gl #tbl"))
    }

    @Test fun pageCountsReadKitFile() {
        assertEquals(mapOf(1 to 223, 23 to 410), parsePageCounts("\uFEFF# book-number pages\r\n1 223\r\n23 410\r\n99 5\r\n"))
    }

    @Test fun algorithmLinesAreSplitOffInOrder() {
        fun line(id: String, text: String) = com.mcqbooks.study.data.db.FactEntity(
            id, "b", "t", 1, text, 1, "other", "", "", "", "", true, false, null, null, "{}", false, 0L, 0L,
        )
        val (algorithms, others) = splitAlgorithms(listOf(line("a", "x #alg"), line("b", "#algae"), line("c", "y #alg #2")))
        org.junit.Assert.assertEquals(listOf("a", "c"), algorithms.map { it.id })
        org.junit.Assert.assertEquals(listOf("b"), others.map { it.id })
    }
}
