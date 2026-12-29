package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity

/** What the table-row studied control should do on tap. Prefer mark when possible. */
enum class StudiedRowButtonAction {
    MARK,
    UNMARK,
    NONE,
}

/**
 * Partial rows (new cell after the row was studied) must mark, never unmark.
 * Only unmark when the row cannot be marked and still has studied cells.
 */
fun studiedRowButtonAction(canMark: Boolean, hasAnyStudied: Boolean): StudiedRowButtonAction = when {
    canMark -> StudiedRowButtonAction.MARK
    hasAnyStudied -> StudiedRowButtonAction.UNMARK
    else -> StudiedRowButtonAction.NONE
}

/**
 * A unit (plain fact or whole table row) is markable when at least one id is still
 * unstudied and every earlier unit is fully studied. Units that Focus hides
 * completely (all ids in [hidden]) do not block.
 */
fun canMarkStudiedUnit(
    units: List<List<String>>,
    unitIndex: Int,
    studiedIds: Set<String>,
    hidden: Set<String> = emptySet(),
): Boolean {
    if (unitIndex !in units.indices) return false
    val unit = units[unitIndex]
    if (unit.isEmpty() || unit.all { it in studiedIds }) return false
    for (i in 0 until unitIndex) {
        if (units[i].all { it in hidden }) continue
        if (units[i].any { it !in studiedIds }) return false
    }
    return true
}

fun unitIndexOfFact(units: List<List<String>>, factId: String): Int =
    units.indexOfFirst { factId in it }

/**
 * Screen-order units for one book, matching [buildFactsReaderLines]:
 * one plain fact = one unit; one table row (all cells) = one unit.
 */
fun screenOrderUnitsForBook(facts: List<FactEntity>, book: String): List<List<String>> {
    val bookFacts = facts.filter { !it.deleted && it.book == book }
    val units = mutableListOf<List<String>>()
    val byChapter = bookFacts.groupBy { it.chapter }.toSortedMap()
    for ((_, chFacts) in byChapter) {
        val lines = buildFactsReaderLines(chFacts)
        for (line in lines) {
            when {
                line.fact != null -> units += listOf(line.fact.id)
                line.rowName != null && line.table.isNotEmpty() ->
                    units += line.table.map { it.id }
            }
        }
    }
    return units
}
