package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.displayFinal70

/**
 * Focus view: keep 70 and Hard items. Items not yet studied stay too, so nothing is
 * missed and the screen-order studied rule keeps working. A table row is kept whole.
 */
internal fun focusLines(lines: List<ReaderLine>, hard: Set<String>, studied: Set<String>): List<ReaderLine> {
    fun keep(f: FactEntity) = f.displayFinal70() || f.id in hard || f.id !in studied
    val rows = lines.filter { it.tableTitle == null && (it.fact?.let(::keep) ?: it.table.any(::keep)) }
    val keys = rows.mapTo(HashSet()) { it.key }
    val tables = rows.filter { it.fact == null }.mapTo(HashSet()) { it.tableKey }
    return lines.filter { if (it.tableTitle != null) it.tableKey in tables else it.key in keys }
}

/** Share of the 70 pages for one book, by its size (27 books, about 8,200 pages). */
internal fun bookPageLimit(bookPages: Int): Int = ((70 * bookPages + 8199) / 8200).coerceAtLeast(1)
