package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.*

/** Suggested share of the 70 pages per book number. Same formula as the Review Kit: half by the
 *  subject's exam questions (shared by book size), half by book size. A recommendation only. */
internal fun bookShares(pages: Map<Int, Int>): Map<Int, Double> {
    val subjects = listOf((1..7) to 45, (8..9) to 18, (10..12) to 26, (13..13) to 6, (14..14) to 6,
        (15..15) to 6, (16..16) to 6, (17..17) to 6, (18..18) to 9, (19..19) to 8, (20..20) to 8,
        (21..21) to 6, (22..22) to 6, (23..23) to 10, (24..24) to 8, (25..27) to 24)
    val usual = if (pages.isEmpty()) 300 else pages.values.average().toInt()
    val size = (1..27).associateWith { pages[it] ?: usual }
    val exam = subjects.sumOf { it.second }.toDouble()
    val all = size.values.sum().toDouble()
    return subjects.flatMap { (books, q) ->
        val subject = books.sumOf { size.getValue(it) }.toDouble()
        books.map { it to 69 * 0.5 * (q / exam * size.getValue(it) / subject + size.getValue(it) / all) }
    }.toMap()
}

internal fun bookNumber(name: String): Int? = name.trim().takeWhile { it.isDigit() }.toIntOrNull()?.takeIf { it in 1..27 }

/** Fast estimate of printed pages for 70 lines plus marked table cells. */
internal fun estimatePages(facts: List<FactEntity>, withImage: Set<String>): Double =
    facts.sumOf { if (!it.displayFinal70()) 0 else it.displayText().length + if (it.id in withImage) 400 else 0 } /
        FINAL_70_CHARS_PER_PAGE.toDouble()
