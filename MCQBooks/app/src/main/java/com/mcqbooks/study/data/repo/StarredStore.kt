package com.mcqbooks.study.data.repo

import android.content.Context
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.importer.libraryDir
import java.io.File
import kotlinx.coroutines.flow.first

data class Starred(val book: String, val dir: File, val q: QuestionEntity, val starredAt: Long) {
    val key get() = "${q.bookId}|${q.questionId}"
}

/** The starred questions of every book, and which of them go at the end of the PDF. */
class StarredStore(context: Context) {
    private val app = context.applicationContext as McqApp
    private val db = app.database
    private val prefs = app.getSharedPreferences("starred_deck", Context.MODE_PRIVATE)

    fun picked(): Set<String> = prefs.getStringSet("pdf", emptySet()).orEmpty().toSet()
    fun pick(key: String, on: Boolean) = prefs.edit().putStringSet("pdf", if (on) picked() + key else picked() - key).apply()

    suspend fun load(): List<Starred> = db.bookDao().observeLibraryRows().first().flatMap { row ->
        val book = db.bookDao().findById(row.id) ?: return@flatMap emptyList()
        val at = db.studyRoundDao().allStarEvents(row.id).filter { it.starred }.associate { it.questionId to it.changedAt }
        db.questionDao().allForBook(row.id).filter { it.starred && !it.removed }
            .map { Starred(book.name, File(libraryDir(app), book.dirName), it, at[it.questionId] ?: 0L) }
    }

    private suspend fun round(bookId: Long) = db.studyRoundDao().latest(bookId)?.roundNumber ?: 1

    /** Adds one to the star count, at most once in a round. False when already counted. */
    suspend fun stillHard(item: Starred): Boolean {
        val now = round(item.q.bookId)
        if (prefs.getInt("hard:${item.key}", 0) == now) return false
        db.questionDao().addStarHit(item.q.bookId, item.q.questionId)
        prefs.edit().putInt("hard:${item.key}", now).apply()
        return true
    }

    suspend fun unstar(item: Starred) {
        db.questionDao().clearStar(item.q.bookId, item.q.questionId)
        db.studyRoundDao().insertStarEvent(
            StarEventEntity(bookId = item.q.bookId, questionId = item.q.questionId, roundNumber = round(item.q.bookId),
                starred = false, changedAt = System.currentTimeMillis()),
        )
        pick(item.key, false)
    }
}
