package com.mcqbooks.study.data.session

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity

/** Default scope policy for a book's repeat-study cycle. */
data class RoundStudySettings(
    val includeStarredInRoundsTwoAndThree: Boolean = true,
    val roundFourPlusMode: RoundFourPlusMode = RoundFourPlusMode.STARRED_FIRST,
    val roundFourPlusLimitPercent: Int = 25,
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
    // Round 1: every live question (star while studying).
    if (roundNumber <= 1) return live.sortedWith(questionOrder).map { it.questionId }

    // Rounds 2+: focus on stars first; optional spare-time sample of non-starred.
    val currentlyStarred = live.filter { it.starred }
    val everStarred = live.filter { it.starred || it.starHits > 0 }
    val core = when (settings.roundFourPlusMode) {
        RoundFourPlusMode.CURRENTLY_STARRED -> currentlyStarred
        RoundFourPlusMode.EVER_STARRED -> everStarred
        RoundFourPlusMode.STARRED_FIRST -> currentlyStarred
    }

    val selected = core.toMutableList()
    // STARRED_FIRST (default): after stars, add a stable random fraction of non-starred
    // for spare time. Percent is the non-starred sample size (0 = stars only).
    if (settings.roundFourPlusMode == RoundFourPlusMode.STARRED_FIRST) {
        val coreIds = selected.mapTo(HashSet()) { it.questionId }
        val nonStarred = live.filter { it.questionId !in coreIds }
        val pct = settings.roundFourPlusLimitPercent.coerceIn(0, 100)
        if (pct > 0 && nonStarred.isNotEmpty()) {
            val want = (nonStarred.size * pct / 100.0).toInt()
                .coerceAtLeast(1)
                .coerceAtMost(nonStarred.size)
            // Stable order by questionId hash so the sample does not reshuffle every open.
            val sample = nonStarred.sortedBy { it.questionId.hashCode() xor (roundNumber * 31) }.take(want)
            selected.addAll(sample)
        }
    }

    // Rounds 2–3 legacy toggle: still force currently starred in if user left it on.
    if (roundNumber in 2..3 && settings.includeStarredInRoundsTwoAndThree) {
        val selectedIds = selected.mapTo(HashSet()) { it.questionId }
        selected.addAll(live.filter { it.starred && it.questionId !in selectedIds })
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
