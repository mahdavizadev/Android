package com.mcqbooks.study.data.plan

import androidx.room.withTransaction
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.PlanMetaEntity
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.QuestionStatEntity
import com.mcqbooks.study.data.session.answeredCount

private const val DAY_KEY = "day"
private const val SETTINGS_KEY = "settings"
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
    oldData = stat == null,
)

/** Done and total for each part of today's list, and the books in it. */
data class TodaySummary(
    val new: Pair<Int, Int>,
    val mistakes: Pair<Int, Int>,
    val review: Pair<Int, Int>,
    val books: List<Pair<Long, String>>,
) {
    val done: Int get() = new.first + mistakes.first + review.first
    val total: Int get() = new.second + mistakes.second + review.second
}

/** Reads and writes the daily plan. The rules themselves are in Planner.kt. */
class PlanRepository(private val database: AppDatabase) {

    suspend fun settings(): PlanSettings {
        val ids = database.bookDao().all().sortedWith(compareBy(bookNameOrder) { it.name }).map { it.id }
        return decodeSettings(database.planDao().get(SETTINGS_KEY), ids) { it.toLongOrNull() }
    }

    /** Saves the settings and makes today's list again. */
    suspend fun saveSettings(settings: PlanSettings) = database.withTransaction {
        database.planDao().put(PlanMetaEntity(SETTINGS_KEY, encodeSettings(settings) { it.toString() }))
        change()
    }

    /** The settings for a backup file, with book names; null while the user has not saved any. */
    suspend fun settingsForBackup(): String? {
        if (database.planDao().get(SETTINGS_KEY) == null) return null
        val names = database.bookDao().all().associate { it.id to it.name }
        return encodeSettings(settings()) { names[it] }
    }

    suspend fun hasSettings(): Boolean = database.planDao().get(SETTINGS_KEY) != null

    suspend fun restoreSettings(text: String) {
        val books = database.bookDao().all().sortedWith(compareBy(bookNameOrder) { it.name })
        val byName = books.associate { it.name to it.id }
        saveSettings(decodeSettings(text, books.map { it.id }) { byName[it] })
    }

    /** Today's saved list; a new one on a new study day. */
    suspend fun today(now: Long = System.currentTimeMillis()): DayList = database.withTransaction {
        val day = studyDay(now)
        decodeDay(database.planDao().get(DAY_KEY))?.takeIf { it.day == day } ?: build(day, null, 0, emptySet())
    }

    /** "More" and "fewer" ([more] may be negative), or "skip this book today". */
    suspend fun change(more: Int = 0, skip: Long? = null) = database.withTransaction {
        val saved = today()
        build(saved.day, saved, saved.extra + more, saved.skipped + listOfNotNull(skip))
    }

    /** "Rebuild today": forgets "more", "fewer" and skipped books. */
    suspend fun rebuild() = database.withTransaction {
        val saved = today()
        build(saved.day, saved, 0, emptySet())
    }

    /** What is already answered today stays; the rest of the day is planned again. */
    private suspend fun build(day: Long, saved: DayList?, extra: Int, skipped: Set<Long>): DayList {
        val stats = database.questionStatDao().all().associateBy { it.bookId to it.questionId }
        val rows = database.planDao().liveQuestions()
        val answeredToday = rows.filter { row -> row.lastSeenAt?.let { studyDay(it) } == day }
            .map { planKey(it.bookId, it.questionId) }.toSet()
        val done = saved?.items.orEmpty().filter { planKey(it.bookId, it.questionId) in answeredToday }
        val questions = rows.map { planQuestionOf(it, stats[it.bookId to it.questionId]) }
        val rest = planDay(questions, settings(), day, extra - done.size, skipped)
            .filter { planKey(it.bookId, it.questionId) !in answeredToday }
        val list = DayList(day, done + rest, extra, skipped)
        // An empty first list is not kept, so books added later today are still picked up.
        if (list.items.isNotEmpty() || saved != null) database.planDao().put(PlanMetaEntity(DAY_KEY, encodeDay(list)))
        return list
    }

    /** Numbers for the Today card. */
    suspend fun summary(): TodaySummary {
        val list = today()
        val rows = database.planDao().liveQuestions().associateBy { planKey(it.bookId, it.questionId) }
        val items = list.items.filter { planKey(it.bookId, it.questionId) in rows }
        fun count(vararg kinds: PlanKind): Pair<Int, Int> {
            val mine = items.filter { it.kind in kinds }
            val done = mine.count { item ->
                rows.getValue(planKey(item.bookId, item.questionId)).lastSeenAt?.let { studyDay(it) } == list.day
            }
            return done to mine.size
        }
        val names = database.bookDao().all().associate { it.id to it.name }
        return TodaySummary(
            new = count(PlanKind.NEW),
            mistakes = count(PlanKind.MISTAKE),
            review = count(PlanKind.STARRED, PlanKind.OLD),
            books = items.map { it.bookId }.distinct().mapNotNull { id -> names[id]?.let { id to it } },
        )
    }

    suspend fun stats(now: Long = System.currentTimeMillis()): PlanStats {
        val saved = database.questionStatDao().all().associateBy { it.bookId to it.questionId }
        val questions = database.planDao().liveQuestions().map { planQuestionOf(it, saved[it.bookId to it.questionId]) }
        return planStats(questions, settings(), studyDay(now))
    }

    /** Where the user was today, or null. */
    suspend fun position(day: Long): String? =
        database.planDao().get(POSITION_KEY)?.takeIf { it.substringBefore('|') == day.toString() }?.substringAfter('|')

    suspend fun savePosition(day: Long, key: String) =
        database.planDao().put(PlanMetaEntity(POSITION_KEY, "$day|$key"))
}
