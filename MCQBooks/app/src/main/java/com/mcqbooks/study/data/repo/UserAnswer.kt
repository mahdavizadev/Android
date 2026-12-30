package com.mcqbooks.study.data.repo

import com.mcqbooks.study.data.db.QuestionDao
import com.mcqbooks.study.data.db.QuestionEntity
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive

/** [row] with the answer the user chose (null when they cleared it). */
fun withUserAnswer(row: QuestionEntity, label: String?): QuestionEntity {
    val kept = flagsFromJson(row.flagsJson).filter { it != USER_ANSWER_FLAG && (label == null || it != "answer_missing") }
    return row.copy(answerLabel = label, flagsJson = JsonArray((kept + USER_ANSWER_FLAG).map { JsonPrimitive(it) }).toString())
}

suspend fun QuestionDao.setUserAnswer(bookId: Long, questionId: String, label: String?) {
    val row = find(bookId, questionId) ?: return
    val changed = withUserAnswer(row, label)
    setAnswerAndFlags(bookId, questionId, changed.answerLabel, changed.flagsJson)
}
