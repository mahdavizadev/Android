package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.displayDrugs
import com.mcqbooks.study.data.facts.displayFinal70
import com.mcqbooks.study.data.facts.displayStars
import com.mcqbooks.study.data.facts.displayText
import com.mcqbooks.study.data.importer.MarkdownSearchIndex
import com.mcqbooks.study.engine.DirNames
import java.util.Locale

/** One search result: a single fact line, or a whole table row with all its cells. */
internal data class SearchEntry(val cells: List<FactEntity>, val isRow: Boolean) {
    val first: FactEntity get() = cells.first()
    val key: String get() = "search-${first.id}"
    /** What search reads, one string per cell. Built once, not again for every typed letter. */
    val searchText: List<String> by lazy {
        cells.map { f ->
            MarkdownSearchIndex.normalize(
                listOf(f.displayText(), f.topic, f.book, f.chapterTitle, f.tableName, f.rowName, f.colName, f.displayDrugs())
                    .joinToString(" "),
            )
        }
    }
}

/** Filter on the #n marks. A table row counts the marks of all its cells. */
internal enum class MarkFilter { ANY, NONE, ONE, TWO_PLUS }

/** The highest #n in [text], or 0. "#alg", "#gl", "#tbl" and "#up" are labels, not marks. */
internal fun highestMark(text: String): Int =
    Regex("#([0-9]+)").findAll(text).maxOfOrNull { it.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE } ?: 0

/** Groups table cells into rows the same way the chapter reader does. Order: book, page, import order. */
internal fun searchEntries(facts: List<FactEntity>): List<SearchEntry> {
    val order = compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id })
    val entries = ArrayList<SearchEntry>()
    val rows = LinkedHashMap<List<Any>, MutableList<FactEntity>>()
    facts.forEach { f ->
        if (f.tableName.isBlank()) entries += SearchEntry(listOf(f), false)
        else rows.getOrPut(listOf(f.book, f.chapter, f.tableName.trim().lowercase(Locale.ROOT), f.topic, f.rowName)) { mutableListOf() }.add(f)
    }
    rows.values.forEach { cells -> entries += SearchEntry(cells.sortedWith(order), true) }
    return entries.sortedWith(
        Comparator<SearchEntry> { a, b -> DirNames.naturalCompare(a.first.book, b.first.book) }
            .thenBy { it.first.page }.thenBy { it.first.sortOrder }.thenBy { it.first.id },
    )
}

internal data class SearchCriteria(
    val book: String? = null,
    val query: String = "",
    /** "All", "In 70", "Not in 70", "Hard" or "Hard but not in 70". */
    val filter: String = "All",
    val stars: Int = 0,
    val mark: MarkFilter = MarkFilter.ANY,
) {
    /** [query] written the same way as the text it is compared with (ي as ی, ك as ک). */
    val needle: String by lazy { MarkdownSearchIndex.normalize(query) }
}

internal fun SearchEntry.matches(c: SearchCriteria, hard: Set<String>): Boolean {
    if (c.book != null && first.book != c.book) return false
    if (c.stars != 0 && cells.maxOf { it.displayStars() } != c.stars) return false
    if (c.mark != MarkFilter.ANY) {
        val highest = cells.maxOf { highestMark(it.displayText()) }
        val fits = when (c.mark) {
            MarkFilter.NONE -> cells.none { hasQuestionMark(it.displayText()) }
            MarkFilter.ONE -> highest == 1
            MarkFilter.TWO_PLUS -> highest >= 2
            MarkFilter.ANY -> true
        }
        if (!fits) return false
    }
    if (c.needle.isNotEmpty() && searchText.none { c.needle in it }) return false
    val isHard = cells.any { it.id in hard }
    val in70 = cells.any { it.displayFinal70() }
    return when (c.filter) {
        "Hard" -> isHard
        "In 70" -> in70
        "Not in 70" -> !in70
        "Hard but not in 70" -> isHard && !in70
        else -> true
    }
}

/** The entries "Remove all shown from 70" acts on: table rows only when asked for. */
internal fun removableFrom70(shown: List<SearchEntry>, includeRows: Boolean): List<SearchEntry> =
    shown.filter { entry -> (includeRows || !entry.isRow) && entry.cells.any { it.displayFinal70() } }

/** The ids that are in 70 now inside [entries]; Undo puts back exactly these. */
internal fun idsIn70(entries: List<SearchEntry>): List<String> =
    entries.flatMap { it.cells }.filter { it.displayFinal70() }.map { it.id }
