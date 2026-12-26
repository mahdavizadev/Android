package com.mcqbooks.study.data.session

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity

/** Default scope policy for a book's repeat-study cycle. */
data class RoundStudySettings(
    val includeStarredInRoundsTwoAndThree: Boolean = true,
    val roundFourPlusMode: RoundFourPlusMode = RoundFourPlusMode.STARRED_FIRST,
    val roundFourPlusLimitPercent: Int = 50,
)

enum class RoundFourPlusMode { CURRENTLY_STARRED, EVER_STARRED, STARRED_FIRST }

data class RoundChapterCoverage(
    val chapter: Int,
    val selected: Int,
    val visited: Int,
    val total: Int,
) {
    val percent: Int get() = if (selected == 0) 100 else (visited * 100 / selected)
}

/**
 * Selects a stable, chapter-balanced scope. Rounds 2 and 3 are complementary halves
 * inside every chapter, not a global alternating sequence. Starred questions can be
 * added to both halves. Later rounds prioritize star history without changing IDs.
 */
fun selectRoundQuestionIds(
    questions: List<QuestionEntity>,
    roundNumber: Int,
    settings: RoundStudySettings = RoundStudySettings(),
): List<String> {
    val live = questions.filterNot { it.removed }
    if (roundNumber <= 1) return live.sortedWith(questionOrder).map { it.questionId }

    val selected = when (roundNumber) {
        2, 3 -> live.groupBy { it.chapter }.values.flatMap { chapter ->
            val ordered = chapter.sortedWith(questionOrder)
            ordered.filterIndexed { index, _ -> index % 2 == if (roundNumber == 2) 0 else 1 }
        }.toMutableList().apply {
            if (settings.includeStarredInRoundsTwoAndThree) {
                val selectedIds = mapTo(HashSet()) { it.questionId }
                addAll(live.filter { it.starred && it.questionId !in selectedIds })
            }
        }
        else -> {
            val priority = live.filter { question ->
                when (settings.roundFourPlusMode) {
                    RoundFourPlusMode.CURRENTLY_STARRED -> question.starred
                    RoundFourPlusMode.EVER_STARRED -> question.starHits > 0 || question.starred
                    RoundFourPlusMode.STARRED_FIRST -> true
                }
            }.sortedWith(
                compareByDescending<QuestionEntity> { it.starred }
                    .thenByDescending { it.starHits }
                    .thenBy { it.seenCount }
                    .thenBy { it.chapter }
                    .thenBy { it.number }
                    .thenBy { it.position }
                    .thenBy { it.questionId },
            )
            val limit = (live.size * settings.roundFourPlusLimitPercent.coerceIn(1, 100) / 100.0)
                .toInt().coerceAtLeast(1)
            (priority.take(limit) + live.filter { it.starred }).distinctBy { it.questionId }
        }
    }
    return selected.distinctBy { it.questionId }.sortedWith(questionOrder).map { it.questionId }
}

private val questionOrder = compareBy<QuestionEntity>({ it.chapter }, { it.number }, { it.position }, { it.questionId })

fun roundCoverage(
    questions: List<QuestionEntity>,
    selectedIds: Collection<String>,
    visitedIds: Collection<String>,
): List<RoundChapterCoverage> {
    val selected = selectedIds.toSet()
    val visited = visitedIds.toSet()
    return questions.filterNot { it.removed }.groupBy { it.chapter }.toSortedMap().map { (chapter, rows) ->
        val ids = rows.map { it.questionId }.filter { it in selected }
        RoundChapterCoverage(
            chapter = chapter,
            selected = ids.size,
            visited = ids.count { it in visited },
            total = rows.size,
        )
    }
}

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
