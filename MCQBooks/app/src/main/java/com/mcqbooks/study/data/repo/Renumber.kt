package com.mcqbooks.study.data.repo

import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.importer.TextRow
import com.mcqbooks.study.data.importer.missingTextNumbers

/**
 * Recomputes number and position of every row of a book. Call it inside a transaction,
 * after every import, add, remove and restore. Only rows whose values change are written.
 *
 * A book that is still purely format 1 (no page info, nothing removed, nothing manual)
 * keeps the numbers from its book.json; only positions are refreshed.
 * A text book always keeps its numbers.
 */
internal suspend fun renumberBook(database: AppDatabase, bookId: Long) {
    val dao = database.questionDao()
    val rows = dao.allForBook(bookId)
    val book = database.bookDao().findById(bookId)
    if (book?.style == "text") {
        val missing = missingTextNumbers(rows.map { TextRow(it.questionId, it.chapter, it.number, it.position, it.removed) })
        for (row in rows) missing[row.questionId]?.let { dao.setNumbering(bookId, row.questionId, it, row.position) }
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
