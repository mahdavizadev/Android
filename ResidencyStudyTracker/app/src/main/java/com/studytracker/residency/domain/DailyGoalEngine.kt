package com.studytracker.residency.domain

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Adaptive daily-goal calculations.
 *
 * The engine is deliberately pure: AnkiDroid supplies card counts, the study planner supplies
 * page targets and the UI supplies the activities enabled for the current round. Re-running it
 * after any log or card-state change recalculates every remaining-day target without rewriting
 * historical logs.
 */
enum class DailyTask { MAIN_BOOK, ANKI, RAPID_REVIEW, TEST }

data class DailyGoalSettings(
    val enabled: Set<DailyTask> = setOf(DailyTask.MAIN_BOOK, DailyTask.ANKI),
    /** Previously studied books eligible for Anki compensation, in the user's chosen order. */
    val compensationSubjects: List<String> = emptyList()
)

data class AnkiBookProgress(
    val subject: String,
    val totalCards: Int,
    val keptCards: Int,
    val suspendedCards: Int,
    /** All cards with at least one review, including cards suspended afterwards. */
    val reviewedCards: Int = keptCards
) {
    val eligibleRemaining: Int
        get() = (totalCards - keptCards.coerceAtLeast(0) - suspendedCards.coerceAtLeast(0)).coerceAtLeast(0)
}

data class LinkedAnkiTarget(
    val expected: Int,
    val lowerBound: Int,
    val upperBound: Int,
    val remaining: Int
)

data class LinkedAnkiProgress(
    val expectedByPage: Int,
    val studied: Int,
    val debt: Int,
    val dueToday: Int,
    val tomorrowLoad: Int,
    val eligibleTotal: Int,
    val pagesRead: Int,
    val totalPages: Int
)

data class CompensationTarget(
    val subject: String?,
    val cards: Int,
    val totalEligibleRemaining: Int,
    val remainingDays: Int
)

enum class GoalCompletion { COMPLETE, PARTIAL, NOT_STARTED, OPTIONAL }

data class GoalResult(
    val task: DailyTask,
    val target: Int,
    val completed: Int,
    val remaining: Int,
    val completion: GoalCompletion
)

data class DailyGoalPlan(
    val goals: List<GoalResult>,
    val mockRequired: Boolean,
    val mockCompleted: Boolean,
    val dayComplete: Boolean
)

object DailyGoalEngine {
    private fun safeDays(days: Int) = days.coerceAtLeast(1)

    /**
     * Cumulative book-linked progress. Expected cards follow cumulative pages read, not
     * the remaining-page ratio. Tomorrow's load includes today's live debt.
     */
    fun liveLinkedAnkiProgress(
        totalCards: Int,
        totalPages: Int,
        pagesRead: Int,
        studiedCards: Int,
        suspendedCards: Int,
        tomorrowPages: Int,
        reviewedCards: Int = studiedCards
    ): LinkedAnkiProgress {
        val pages = totalPages.coerceAtLeast(0)
        val eligible = (totalCards.coerceAtLeast(0) - suspendedCards.coerceAtLeast(0)).coerceAtLeast(0)
        // Review work is permanent credit: suspending a reviewed card removes it from
        // the future eligible pool, but must not erase the review already completed.
        val studied = reviewedCards.coerceIn(0, totalCards.coerceAtLeast(0))
        fun expectedAt(page: Int): Int {
            if (pages <= 0) return 0
            val bounded = page.coerceIn(0, pages)
            return ceil(eligible.toDouble() * bounded / pages).toInt().coerceIn(0, eligible)
        }
        val expected = expectedAt(pagesRead)
        val debt = (expected - studied).coerceAtLeast(0)
        val tomorrowExpected = expectedAt(pagesRead.coerceAtLeast(0) + tomorrowPages.coerceAtLeast(0))
        val tomorrowLoad = (tomorrowExpected - studied).coerceAtLeast(0)
        return LinkedAnkiProgress(
            expectedByPage = expected,
            studied = studied,
            debt = debt,
            dueToday = debt,
            tomorrowLoad = tomorrowLoad,
            eligibleTotal = eligible,
            pagesRead = pagesRead.coerceIn(0, pages),
            totalPages = pages
        )
    }

    /**
     * Page-linked Anki target that keeps card progress on track to finish with the book.
     *
     * The estimate uses only cards still needing work and pages still unread in the current
     * round. If Anki is behind, the remaining cards are spread over fewer remaining pages and
     * today's target rises. If Anki is ahead, it falls. Once the final page is reached, every
     * outstanding linked card becomes due so the book cannot finish with Anki work left behind.
     */
    fun linkedAnkiTarget(
        totalCards: Int,
        totalPages: Int,
        recommendedPages: Int,
        pagesAlreadyRead: Int,
        alreadyKept: Int,
        alreadySuspended: Int
    ): LinkedAnkiTarget {
        val pages = totalPages.coerceAtLeast(0)
        val pagesToday = recommendedPages.coerceAtLeast(0)
        val pagesRemaining = (pages - pagesAlreadyRead.coerceAtLeast(0)).coerceAtLeast(0)
        val remaining = (totalCards.coerceAtLeast(0) -
            alreadyKept.coerceAtLeast(0) - alreadySuspended.coerceAtLeast(0)).coerceAtLeast(0)
        if (remaining == 0 || pages == 0) return LinkedAnkiTarget(0, 0, 0, remaining)

        // Reaching the final page is the hard deadline for all remaining linked cards.
        if (pagesRemaining == 0) return LinkedAnkiTarget(remaining, remaining, remaining, remaining)
        if (pagesToday == 0) return LinkedAnkiTarget(0, 0, 0, remaining)

        val raw = remaining.toDouble() * minOf(pagesToday, pagesRemaining) / pagesRemaining
        val expected = ceil(raw).toInt().coerceIn(0, remaining)
        val lower = (raw * 0.8).roundToInt().coerceIn(0, remaining)
        val upper = ceil(raw * 1.2).toInt().coerceIn(0, remaining)
        return LinkedAnkiTarget(expected, minOf(lower, expected), maxOf(upper, expected), remaining)
    }

    /**
     * Compensation includes only selected, previously studied books. The current reading book
     * is always excluded. Kept and suspended cards are both terminal and never recommended again.
     * Work is allocated in book order; the current book is completed before the next is introduced.
     */
    fun compensationTarget(
        selectedSubjects: List<String>,
        currentBook: String? = null,
        progress: List<AnkiBookProgress>,
        currentBooks: Set<String> = emptySet(),
        remainingDays: Int
    ): CompensationTarget {
        val current = (currentBooks + listOfNotNull(currentBook)).map { it.trim().lowercase() }.toSet()
        val selected = selectedSubjects.map { it.trim() }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .filterNot { it.lowercase() in current }
        val byName = progress.associateBy { it.subject.trim().lowercase() }
        val eligible = selected.mapNotNull { byName[it.lowercase()] }
            .filter { it.eligibleRemaining > 0 }
        val total = eligible.sumOf { it.eligibleRemaining }
        val days = safeDays(remainingDays)
        if (eligible.isEmpty()) return CompensationTarget(null, 0, 0, days)

        val daily = ceil(total.toDouble() / days).toInt().coerceAtLeast(1)
        val firstBook = eligible.first()
        return CompensationTarget(firstBook.subject, minOf(daily, firstBook.eligibleRemaining), total, days)
    }

    /**
     * A user's actual positive-page log takes precedence over the suggested book sequence.
     * If no book has been logged yet, use the planned books as the provisional task.
     */
    fun activeBookSubjects(
        plannedSubjects: List<String>,
        loggedPagesBySubject: Map<String, Int>
    ): List<String> {
        val actuallyStudied = loggedPagesBySubject.entries
            .filter { it.value > 0 }
            .map { it.key.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
        return actuallyStudied.ifEmpty {
            plannedSubjects.map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
        }
    }

    /** Recompute tomorrow onward from the live remaining workload and remaining days. */
    fun futureDailyTarget(remainingWork: Int, remainingDays: Int): Int =
        if (remainingWork <= 0) 0 else ceil(remainingWork.toDouble() / safeDays(remainingDays)).toInt()

    /**
     * A mock day is complete when the mock is complete. Other enabled activities remain visible
     * and their progress is recorded, but they cannot make the mock day fail.
     */
    fun completion(
        settings: DailyGoalSettings,
        isMockDay: Boolean,
        mockCompleted: Boolean,
        mainBookTarget: Int,
        mainBookDone: Int,
        ankiTarget: Int,
        ankiDone: Int,
        rapidReviewTarget: Int = 0,
        rapidReviewDone: Int = 0,
        testTarget: Int = 0,
        testDone: Int = 0
    ): DailyGoalPlan {
        fun result(task: DailyTask, target: Int, done: Int, optional: Boolean = false): GoalResult {
            val t = target.coerceAtLeast(0)
            val d = done.coerceAtLeast(0)
            val status = when {
                optional -> GoalCompletion.OPTIONAL
                t == 0 -> GoalCompletion.COMPLETE
                d <= 0 -> GoalCompletion.NOT_STARTED
                d >= t -> GoalCompletion.COMPLETE
                else -> GoalCompletion.PARTIAL
            }
            return GoalResult(task, t, d, (t - d).coerceAtLeast(0), status)
        }
        val goals = buildList {
            if (DailyTask.MAIN_BOOK in settings.enabled) add(result(DailyTask.MAIN_BOOK, mainBookTarget, mainBookDone, isMockDay))
            if (DailyTask.ANKI in settings.enabled) add(result(DailyTask.ANKI, ankiTarget, ankiDone, isMockDay))
            if (DailyTask.RAPID_REVIEW in settings.enabled) add(result(DailyTask.RAPID_REVIEW, rapidReviewTarget, rapidReviewDone, isMockDay))
            if (DailyTask.TEST in settings.enabled) add(result(DailyTask.TEST, testTarget, testDone, isMockDay))
        }
        val complete = if (isMockDay) mockCompleted else goals.filter { it.completion != GoalCompletion.OPTIONAL }
            .all { it.completion == GoalCompletion.COMPLETE }
        return DailyGoalPlan(goals, isMockDay, mockCompleted, complete)
    }
}
