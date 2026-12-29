package com.mcqbooks.study.data.session

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity

private val questionOrder = compareBy<QuestionEntity>({ it.chapter }, { it.number }, { it.position }, { it.questionId })

/** True when the latest star action for this question in the specified round was ON. */
fun isStarredInRound(events: List<Pair<Int, Boolean>>, roundNumber: Int): Boolean =
    events.filter { it.first == roundNumber }.lastOrNull()?.second == true

/** Starred in at least one round at or before [throughRound], and not in any later round. */
fun starredThroughButNotAfter(events: List<Pair<Int, Boolean>>, throughRound: Int): Boolean {
    val byRound = events.groupBy({ it.first }, { it.second })
    val wasStarred = byRound.any { (round, changes) -> round <= throughRound && changes.lastOrNull() == true }
    val laterStarred = byRound.any { (round, changes) -> round > throughRound && changes.lastOrNull() == true }
    return wasStarred && !laterStarred
}


enum class StarHistoryFilter { ALL, CURRENTLY_STARRED, EVER_STARRED, NEVER_STARRED, ALL_STARS_REMOVED, REPEATEDLY_STARRED, STARRED_IN_ROUND, STARRED_THROUGH_NOT_AFTER }
enum class StarHistorySort { BOOK_ORDER, STAR_COUNT_ASC, STAR_COUNT_DESC }

/** Applies historical star semantics without confusing a later unstar with never-starred. */
fun filterAndSortByStarHistory(
    questions: List<QuestionEntity>,
    events: List<StarEventEntity>,
    filter: StarHistoryFilter,
    roundNumber: Int,
    sort: StarHistorySort,
): List<QuestionEntity> {
    val byQuestion = events.groupBy { it.questionId }
    val filtered = questions.filter { q ->
        val history = byQuestion[q.questionId].orEmpty().sortedWith(compareBy<StarEventEntity>({ it.changedAt }, { it.id }))
        val ever = q.starHits > 0 || history.any { it.starred }
        val current = history.lastOrNull()?.starred ?: q.starred
        val roundHistory = history.filter { it.roundNumber == roundNumber }.sortedWith(compareBy<StarEventEntity>({ it.changedAt }, { it.id }))
        val starredInRound = roundHistory.lastOrNull()?.starred == true
        val starredThrough = history.groupBy { it.roundNumber }.any { (round, rows) ->
            round <= roundNumber && rows.maxWithOrNull(compareBy<StarEventEntity>({ it.changedAt }, { it.id }))?.starred == true
        }
        val starredLater = history.groupBy { it.roundNumber }.any { (round, rows) ->
            round > roundNumber && rows.maxWithOrNull(compareBy<StarEventEntity>({ it.changedAt }, { it.id }))?.starred == true
        }
        when (filter) {
            StarHistoryFilter.ALL -> true
            StarHistoryFilter.CURRENTLY_STARRED -> current
            StarHistoryFilter.EVER_STARRED -> ever
            StarHistoryFilter.NEVER_STARRED -> !ever
            StarHistoryFilter.ALL_STARS_REMOVED -> ever && !current
            StarHistoryFilter.REPEATEDLY_STARRED -> q.starHits > 1 || history.count { it.starred } > 1
            StarHistoryFilter.STARRED_IN_ROUND -> starredInRound
            StarHistoryFilter.STARRED_THROUGH_NOT_AFTER -> starredThrough && !starredLater
        }
    }
    return when (sort) {
        StarHistorySort.BOOK_ORDER -> filtered.sortedWith(questionOrder)
        StarHistorySort.STAR_COUNT_ASC -> filtered.sortedWith(compareBy<QuestionEntity>({ it.starHits }, { it.chapter }, { it.number }, { it.position }))
        StarHistorySort.STAR_COUNT_DESC -> filtered.sortedWith(compareByDescending<QuestionEntity> { it.starHits }.thenBy { it.chapter }.thenBy { it.number }.thenBy { it.position })
    }
}
