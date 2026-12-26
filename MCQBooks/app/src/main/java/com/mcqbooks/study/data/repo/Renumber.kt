package com.mcqbooks.study.data.repo

import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity

/**
 * Recomputes number and position of every row of a book. Call it inside a transaction,
 * after every import, add, remove and restore. Only rows whose values change are written.
 *
 * A book that is still purely format 1 (no page info, nothing removed, nothing manual)
 * keeps the numbers from its book.json; only positions are refreshed.
 */
internal suspend fun renumberBook(database: AppDatabase, bookId: Long) {
    val dao = database.questionDao()
    val rows = dao.allForBook(bookId)
    val book = database.bookDao().findById(bookId)
    if (book?.style == "text") {
        val counters = HashMap<Int, Int>()
        for (row in rows.sortedWith(compareBy<QuestionEntity>({ it.chapter }, { if (it.removed) Int.MAX_VALUE else it.number }, { it.position }))) {
            val number = if (row.removed) 0 else (counters[row.chapter] ?: 0) + 1
            if (!row.removed) counters[row.chapter] = number
            if (row.number != number) dao.setNumbering(bookId, row.questionId, number, row.position)
        }
        return
    }
    val legacyOnly = rows.none { it.removed || it.page != null || it.origin == ORIGIN_MANUAL }
    val numbering = computeNumbers(rows.map { NumberingRow(it.questionId, it.chapter, it.sortKey, it.removed) })
    for (row in rows) {
        val computed = numbering.getValue(row.questionId)
        val number = if (legacyOnly) row.number else computed.number
        if (number != row.number || computed.position != row.position) {
            dao.setNumbering(bookId, row.questionId, number, computed.position)
        }
    }
}
