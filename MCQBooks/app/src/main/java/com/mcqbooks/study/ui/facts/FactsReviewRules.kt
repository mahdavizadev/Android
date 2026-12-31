package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.facts.displayText
import com.mcqbooks.study.data.db.FactEntity

/**
 * Index of the first unit that is not fully studied; -1 when everything is studied.
 * Units that Focus hides completely (all ids in [hidden]) are skipped.
 */
internal fun firstOpenUnit(units: List<List<String>>, studied: Set<String>, hidden: Set<String> = emptySet()): Int =
    units.indexOfFirst { unit -> unit.any { it !in studied } && unit.any { it !in hidden } }

/**
 * Every id from the start of the book up to and including the unit of [factId].
 * Earlier units that Focus hides are left alone; the chosen unit is always included.
 */
internal fun idsThrough(units: List<List<String>>, factId: String, hidden: Set<String> = emptySet()): List<String> {
    val index = unitIndexOfFact(units, factId)
    return if (index < 0) emptyList()
    else units.take(index + 1).filterIndexed { i, unit -> i == index || unit.any { it !in hidden } }.flatten()
}

/** Every id from the unit of [factId] to the end of the book. */
internal fun idsFrom(units: List<List<String>>, factId: String): List<String> {
    val index = unitIndexOfFact(units, factId)
    return if (index < 0) emptyList() else units.drop(index).flatten()
}

/** "#3" means three exam questions need the line. "#alg", "#gl" and "#tbl" are labels, not marks. */
internal fun hasQuestionMark(text: String): Boolean = Regex("#[0-9]").containsMatchIn(text)

/** PAGES.txt from the review kit: one "book-number pages" line per book. */
internal fun parsePageCounts(text: String): Map<Int, Int> =
    Regex("(?m)^\\s*(\\d+)[ \\t]+(\\d+)\\s*$").findAll(text.removePrefix("\uFEFF"))
        .mapNotNull { m ->
            val book = m.groupValues[1].toIntOrNull()
            val pages = m.groupValues[2].toIntOrNull()
            if (book != null && book in 1..27 && pages != null && pages > 0) book to pages else null
        }.toMap()

/** Keys of the lazy items of a chapter, in the order the reader draws them. */
internal fun readerItemKeys(lines: List<ReaderLine>, keptKeys: Set<String>?, openTopics: Set<String>): List<Pair<String, ReaderLine?>> {
    val items = ArrayList<Pair<String, ReaderLine?>>(lines.size + 8)
    var lastTopic = ""
    val hiddenTopics = if (keptKeys == null) emptySet() else
        lines.filter { it.tableTitle == null && it.key !in keptKeys }.mapTo(HashSet()) { it.topic }
    lines.forEach { line ->
        if (line.topic != lastTopic) {
            items += "topic-${line.key}" to null
            if (line.topic in hiddenTopics) items += "hidden-${line.key}" to null
            lastTopic = line.topic
        }
        if (keptKeys == null || line.key in keptKeys || line.topic in openTopics) items += line.key to line
    }
    return items
}

/** Changes only when something that affects screen order changes (not on 70, stars or text edits). */
internal fun screenOrderKey(facts: List<FactEntity>): Long {
    var key = facts.size.toLong()
    facts.forEach { f ->
        var one = f.id.hashCode()
        one = 31 * one + f.book.hashCode()
        one = 31 * one + f.chapter
        one = 31 * one + f.page
        one = 31 * one + f.sortOrder.hashCode()
        one = 31 * one + f.tableName.hashCode()
        one = 31 * one + f.rowName.hashCode()
        one = 31 * one + f.topic.hashCode()
        key = key * 1000003 + one
    }
    return key
}

private val algorithmLabel = Regex("#alg(?![A-Za-z0-9_])")

/** The #alg lines first, then all other lines. Both keep their order. */
internal fun splitAlgorithms(facts: List<FactEntity>): Pair<List<FactEntity>, List<FactEntity>> =
    facts.partition { algorithmLabel.containsMatchIn(it.displayText()) }
