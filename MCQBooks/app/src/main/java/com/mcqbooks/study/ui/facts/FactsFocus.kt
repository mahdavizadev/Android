package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.displayFinal70

/** Focus hides a fact that was ticked in an earlier round, unless it is in 70 or Hard. */
internal fun isFocusHidden(fact: FactEntity, hard: Set<String>, earlier: Set<String>): Boolean =
    fact.id in earlier && !fact.displayFinal70() && fact.id !in hard

/** Ids of the units (lines or table rows) that Focus hides. A row stays while any cell stays. */
internal fun hiddenUnitIds(units: Collection<List<String>>, hiddenFacts: Set<String>): Set<String> =
    units.asSequence().filter { unit -> unit.all { it in hiddenFacts } }.flatten().toHashSet()

/** Focus view of one chapter. A table row is kept whole. */
internal fun focusLines(lines: List<ReaderLine>, hard: Set<String>, earlier: Set<String>): List<ReaderLine> {
    fun keep(f: FactEntity) = !isFocusHidden(f, hard, earlier)
    val rows = lines.filter { it.tableTitle == null && (it.fact?.let(::keep) ?: it.table.any(::keep)) }
    val keys = rows.mapTo(HashSet()) { it.key }
    val tables = rows.filter { it.fact == null }.mapTo(HashSet()) { it.tableKey }
    return lines.filter { if (it.tableTitle != null) it.tableKey in tables else it.key in keys }
}

/** Share of the 70 pages for one book, by its size (27 books, about 8,200 pages). */
internal fun bookPageLimit(bookPages: Int): Int = ((70 * bookPages + 8199) / 8200).coerceAtLeast(1)
