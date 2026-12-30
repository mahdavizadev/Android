package com.mcqbooks.study.data.plan

import com.mcqbooks.study.data.db.QuestionStatEntity
import java.util.TimeZone

enum class AnswerResult(val code: Char) { RIGHT('R'), WRONG('W'), GUESSED('G') }

const val DAY_START_HOUR = 4
private const val HOUR_MS = 3_600_000L
private const val DAY_MS = 24 * HOUR_MS
private const val RECENT_LIMIT = 10

/** The study day of a moment: days since 1970 in local time, where a new day starts at 4 a.m. */
fun studyDay(now: Long, zone: TimeZone = TimeZone.getDefault()): Long =
    Math.floorDiv(now + zone.getOffset(now) - DAY_START_HOUR * HOUR_MS, DAY_MS)

/** Today's result of a question, or null when it was not answered today. */
fun QuestionStatEntity.resultOn(day: Long): AnswerResult? =
    if (lastDay != day) null else AnswerResult.entries.firstOrNull { it.code == recent.lastOrNull() }

/**
 * The row to save after an answer, or null when nothing changes. Only the first answer of a study
 * day counts. [correction] is the user's own button (Right, Wrong, I guessed): it replaces today's result.
 */
fun recordAnswer(
    old: QuestionStatEntity?,
    bookId: Long,
    questionId: String,
    result: AnswerResult,
    now: Long,
    day: Long,
    correction: Boolean,
): QuestionStatEntity? {
    val wrong = if (result == AnswerResult.WRONG) 1 else 0
    fun streakAfter(before: Int) = if (result == AnswerResult.RIGHT) before + 1 else 0
    if (old == null || old.lastDay != day) {
        val before = old?.streak ?: 0
        return QuestionStatEntity(
            bookId, questionId,
            answered = (old?.answered ?: 0) + 1,
            wrong = (old?.wrong ?: 0) + wrong,
            recent = (old?.recent.orEmpty() + result.code).takeLast(RECENT_LIMIT),
            lastAt = now, lastDay = day, streak = streakAfter(before), prevStreak = before,
        )
    }
    if (!correction || old.recent.lastOrNull() == result.code) return null
    val wasWrong = if (old.recent.lastOrNull() == AnswerResult.WRONG.code) 1 else 0
    return old.copy(
        wrong = (old.wrong - wasWrong + wrong).coerceAtLeast(0),
        recent = old.recent.dropLast(1) + result.code,
        lastAt = now,
        streak = streakAfter(old.prevStreak),
    )
}

/** Joins a backup row with the row on the phone: the newer answer wins, counts never go down. */
fun mergeStat(current: QuestionStatEntity?, backup: QuestionStatEntity): QuestionStatEntity? {
    if (current == null) return backup
    val newer = if (backup.lastAt > current.lastAt) backup else current
    val merged = newer.copy(
        answered = maxOf(current.answered, backup.answered),
        wrong = maxOf(current.wrong, backup.wrong),
    )
    return merged.takeIf { it != current }
}
