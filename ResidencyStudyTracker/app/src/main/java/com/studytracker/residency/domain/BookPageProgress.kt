package com.studytracker.residency.domain

import kotlin.math.roundToInt

/**
 * A point on the user's ordered book/page sequence. cumulativePages is the
 * number of pages completed from the beginning of that sequence.
 */
data class BookPagePosition(
    val book: String,
    val page: Int,
    val bookPages: Int,
    val cumulativePages: Int
)

data class BookPageProgress(
    val totalPages: Int,
    val planned: BookPagePosition?,
    val studied: BookPagePosition?,
    val missingBook: String?,
    val pagesToday: Int = 0
) {
    val plannedFraction: Float
        get() = if (totalPages > 0) (planned?.cumulativePages ?: 0).toFloat() / totalPages else 0f

    val studiedFraction: Float
        get() = if (totalPages > 0) (studied?.cumulativePages ?: 0).toFloat() / totalPages else 0f
}

/**
 * Converts the current round's cumulative plan and per-book logs into positions
 * on the configured group/book order. Actual progress stops at the first
 * unfinished book so later out-of-order logs cannot falsely move the frontier.
 */
object BookPageProgressCalculator {
    fun calculate(
        config: PlanConfig,
        log: List<DayLog>,
        throughDay: Int,
        plannedPages: Double,
        today: java.time.LocalDate? = null
    ): BookPageProgress {
        val groupOrder = (config.settings.groupOrder + GroupId.entries).distinct()
        val books = groupOrder.flatMap { group -> config.subjects.filter { it.group == group } }
        val pagesToday = today?.let { date ->
            log.filter { it.date == date }.sumOf { day -> day.entries.sumOf { it.pages.coerceAtLeast(0) } }
        } ?: 0
        if (books.isEmpty()) return BookPageProgress(0, null, null, "No books configured", pagesToday)

        val missing = books.firstOrNull { (it.pages ?: 0) <= 0 }?.name
        if (missing != null) return BookPageProgress(0, null, null, missing, pagesToday)

        val totalPages = books.sumOf { it.pages ?: 0 }
        val plannedCount = plannedPages.coerceAtLeast(0.0).roundToInt().coerceAtMost(totalPages)
        val planned = positionAt(books, plannedCount)

        val range = PaceEngine.roundDayRange(config)
        val readByBook = HashMap<String, Int>()
        if (range != null && throughDay >= range.first) {
            for (day in log) {
                val dayNumber = config.dayOf(day.date)
                if (dayNumber !in range.first..minOf(range.last, throughDay)) continue
                for (entry in day.entries) {
                    val subject = PaceEngine.resolveSubject(config, entry.subject) ?: continue
                    readByBook[subject.name] = (readByBook[subject.name] ?: 0) + entry.pages.coerceAtLeast(0)
                }
            }
        }

        var studiedCount = 0
        for (book in books) {
            val total = book.pages ?: 0
            val read = (readByBook[book.name] ?: 0).coerceIn(0, total)
            studiedCount += read
            if (read < total) break
        }
        val studied = positionAt(books, studiedCount)
        return BookPageProgress(totalPages, planned, studied, null, pagesToday)
    }

    private fun positionAt(books: List<Subject>, cumulativePages: Int): BookPagePosition? {
        if (cumulativePages <= 0) return null
        var offset = 0
        for (book in books) {
            val pages = book.pages ?: return null
            val end = offset + pages
            if (cumulativePages <= end) {
                return BookPagePosition(
                    book = book.name,
                    page = cumulativePages - offset,
                    bookPages = pages,
                    cumulativePages = cumulativePages
                )
            }
            offset = end
        }
        val last = books.lastOrNull() ?: return null
        val total = last.pages ?: return null
        return BookPagePosition(last.name, total, total, offset)
    }
}
