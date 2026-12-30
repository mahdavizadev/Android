package com.mcqbooks.study.data.session

import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.SessionStateEntity

/** Where one-tap Resume goes in a book: the session used last and the question shown last in it. */
data class ResumePoint(val key: String, val chapter: Int, val position: Int, val size: Int)

/** Null when there is nothing left to continue: all answered, or the session is from an older round. */
fun resumePoint(state: SessionStateEntity, questions: List<QuestionEntity>, round: Int): ResumePoint? {
    if (SessionOptions.fromKey(state.mode).roundNumber != round) return null
    val live = questions.filter { !it.removed }.associateBy { it.questionId }
    val ids = decodeIds(state.questionIds)
    val answered = decodeIds(state.answeredIds).toHashSet()
    if (ids.none { it in live && it !in answered }) return null
    val start = resumeIndex(ids, state.questionId, state.index)
    // The question the study screen will show: the saved one, or the next one that still exists.
    val at = (start until ids.size).firstOrNull { ids[it] in live } ?: ids.indexOfLast { it in live }
    return ResumePoint(state.mode, live.getValue(ids[at]).chapter, at + 1, ids.size)
}

suspend fun findResumePoint(database: AppDatabase, bookId: Long): ResumePoint? {
    val state = database.sessionStateDao().latestForBook(bookId) ?: return null
    val round = database.studyRoundDao().latest(bookId)?.roundNumber ?: 1
    return resumePoint(state, database.questionDao().forBook(bookId), round)
}
