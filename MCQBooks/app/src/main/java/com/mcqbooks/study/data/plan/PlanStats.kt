package com.mcqbooks.study.data.plan

/** Numbers for the stats screen. */
data class PlanStats(
    val remainingNew: Int,
    /** Null when the plan never finishes, for example when every day is a rest day. */
    val finishDay: Long?,
    /** Book id and number of mistakes, most first. */
    val mistakesByBook: List<Pair<Long, Int>>,
    /** Most wrong first. */
    val leeches: List<PlanQuestion>,
    /** Old starred questions that have not had a first review yet. */
    val oldStarred: Int,
)

fun planStats(questions: List<PlanQuestion>, s: PlanSettings, today: Long): PlanStats {
    val remaining = newQueues(questions, s).sumOf { it.second.size }
    return PlanStats(
        remainingNew = remaining,
        finishDay = forecastFinishDay(remaining, s, today),
        mistakesByBook = questions.filter { isMistake(it) }.groupingBy { it.bookId }.eachCount()
            .toList().sortedByDescending { it.second },
        leeches = questions.filter { isLeech(it) }.sortedByDescending { it.wrong },
        oldStarred = questions.count { it.starred && it.oldData && (it.seen || it.lastDay != null || it.chapter == 999) },
    )
}
