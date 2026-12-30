package com.mcqbooks.study.data.plan

import androidx.room.withTransaction
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.PlanMetaEntity
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.QuestionStatEntity
import com.mcqbooks.study.data.session.answeredCount

private const val DAY_KEY = "day"
private const val POSITION_KEY = "position"

fun planQuestionOf(q: QuestionEntity, stat: QuestionStatEntity?): PlanQuestion = PlanQuestion(
    bookId = q.bookId,
    questionId = q.questionId,
    chapter = q.chapter,
    number = q.number,
    position = q.position,
    starred = q.starred,
    seen = q.answeredCount > 0,
    lastDay = stat?.lastDay ?: q.lastSeenAt?.let { studyDay(it) },
    wrong = stat?.wrong ?: 0,
    streak = stat?.streak ?: 0,
    lastGuessed = stat?.recent?.lastOrNull() == AnswerResult.GUESSED.code,
)

/** Reads and writes the daily plan. The rules themselves are in Planner.kt. */
class PlanRepository(private val database: AppDatabase) {

    /** Every book in name order, until the user's own settings are saved. */
    suspend fun settings(): PlanSettings = PlanSettings(
        database.bookDao().all().sortedWith(compareBy(bookNameOrder) { it.name }).map { PlanBook(it.id) },
    )

    /** Today's saved list; a new one on a new study day. An empty list is not saved. */
    suspend fun today(now: Long = System.currentTimeMillis()): DayList = database.withTransaction {
        val day = studyDay(now)
        val saved = decodeDay(database.planDao().get(DAY_KEY))
        if (saved != null && saved.day == day) return@withTransaction saved
        build(day, extra = 0, skipped = emptySet())
    }

    private suspend fun build(day: Long, extra: Int, skipped: Set<Long>): DayList {
        val stats = database.questionStatDao().all().associateBy { it.bookId to it.questionId }
        val questions = database.planDao().liveQuestions().map { planQuestionOf(it, stats[it.bookId to it.questionId]) }
        val list = DayList(day, planDay(questions, settings(), day, extra, skipped), extra, skipped)
        if (list.items.isNotEmpty()) database.planDao().put(PlanMetaEntity(DAY_KEY, encodeDay(list)))
        return list
    }

    /** Where the user was today, or null. */
    suspend fun position(day: Long): String? =
        database.planDao().get(POSITION_KEY)?.takeIf { it.substringBefore('|') == day.toString() }?.substringAfter('|')

    suspend fun savePosition(day: Long, key: String) =
        database.planDao().put(PlanMetaEntity(POSITION_KEY, "$day|$key"))
}
