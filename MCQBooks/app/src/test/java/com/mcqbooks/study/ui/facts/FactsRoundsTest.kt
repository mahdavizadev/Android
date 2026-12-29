package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.db.FactStudiedEntity
import com.mcqbooks.study.data.facts.parseStudiedBackup
import com.mcqbooks.study.data.facts.studiedToBackupJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsRoundsTest {
    private var order = 0L

    private fun fact(id: String, text: String = "x", in70: Boolean = false, table: String = "", row: String = "", col: String = "") =
        FactEntity(
            id, "1 Book", "Topic", 1, text, 1, "other", "", table, row, col,
            in70, false, null, null, "{}", false, order++, 0L,
        )

    @Test fun oldBackupMarksBecomeRoundTwo() {
        val old = Json.parseToJsonElement("""[{"factId":"a","markedAt":5}]""").jsonArray
        assertEquals(listOf(FactStudiedEntity("a", 5L, 2)), parseStudiedBackup(old))
    }

    @Test fun backupKeepsTheRoundOfEachMark() {
        val rows = listOf(FactStudiedEntity("a", 1L, 2), FactStudiedEntity("a", 2L, 3))
        val array = buildJsonArray { rows.forEach { add(studiedToBackupJson(it)) } }
        assertEquals(rows, parseStudiedBackup(array))
    }

    @Test fun focusHidesEarlierRoundFactsUnlessIn70OrHard() {
        val earlier = setOf("plain", "kept70", "hard")
        assertTrue(isFocusHidden(fact("plain"), setOf("hard"), earlier))
        assertFalse(isFocusHidden(fact("kept70", in70 = true), setOf("hard"), earlier))
        assertFalse(isFocusHidden(fact("hard"), setOf("hard"), earlier))
        assertFalse(isFocusHidden(fact("never"), setOf("hard"), earlier))
    }

    @Test fun aRowIsHiddenOnlyWhenEveryCellIs() {
        val units = listOf(listOf("a"), listOf("b1", "b2"), listOf("c1", "c2"))
        assertEquals(setOf("a", "c1", "c2"), hiddenUnitIds(units, setOf("a", "b1", "c1", "c2")))
    }

    @Test fun hiddenFactsDoNotBlockAndAreSkippedByContinue() {
        val units = listOf(listOf("a"), listOf("b"), listOf("c"))
        val hidden = setOf("a")
        // Nothing is ticked yet in this round: "a" is hidden, so "b" is next.
        assertEquals(1, firstOpenUnit(units, emptySet(), hidden))
        assertTrue(canMarkStudiedUnit(units, 1, emptySet(), hidden))
        assertFalse(canMarkStudiedUnit(units, 2, emptySet(), hidden))
        assertEquals(0, firstOpenUnit(units, emptySet()))
        assertFalse(canMarkStudiedUnit(units, 1, emptySet()))
    }

    @Test fun highestMarkIgnoresLabels() {
        assertEquals(0, highestMark("steps #alg #gl #tbl #up"))
        assertEquals(3, highestMark("a #1 and b #3 #alg"))
        assertEquals(12, highestMark("#12"))
    }

    @Test fun aTableRowIsOneEntryAndAnyCellGivesItAMark() {
        val facts = listOf(
            fact("line1", "one #1"),
            fact("c1", "cell", table = "T", row = "r", col = "a"),
            fact("c2", "cell #2", table = "T", row = "r", col = "b"),
        )
        val entries = searchEntries(facts)
        assertEquals(listOf(listOf("line1"), listOf("c1", "c2")), entries.map { e -> e.cells.map { it.id } })
        fun ids(mark: MarkFilter) = entries.filter { it.matches(SearchCriteria(mark = mark), emptySet()) }.map { it.first.id }
        assertEquals(listOf("line1"), ids(MarkFilter.ONE))
        assertEquals(listOf("c1"), ids(MarkFilter.TWO_PLUS))
        assertEquals(emptyList<String>(), ids(MarkFilter.NONE))
    }

    @Test fun removeAllShownSkipsTableRowsAndRemembersExactlyWhatWasIn70() {
        val facts = listOf(
            fact("in", in70 = true),
            fact("out"),
            fact("c1", in70 = true, table = "T", row = "r", col = "a"),
            fact("c2", table = "T", row = "r", col = "b"),
        )
        val shown = searchEntries(facts).filter { it.matches(SearchCriteria(filter = "In 70"), emptySet()) }
        assertEquals(listOf("in"), idsIn70(removableFrom70(shown, includeRows = false)))
        // With table rows: only the cell that was in 70 is removed, so Undo cannot add the other one.
        assertEquals(listOf("in", "c1"), idsIn70(removableFrom70(shown, includeRows = true)))
    }

    @Test fun studiedUpToLeavesHiddenEarlierUnitsAlone() {
        val units = listOf(listOf("a"), listOf("b"), listOf("c"))
        assertEquals(listOf("b", "c"), idsThrough(units, "c", setOf("a")))
    }
}
