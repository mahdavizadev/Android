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
enum class DailyTask { MAIN_BOOK, ANKI, ANKI_REVIEWS, RAPID_REVIEW, TEST }

data class DailyGoalSettings(
    val enabled: Set<DailyTask> = setOf(DailyTask.MAIN_BOOK, DailyTask.ANKI, DailyTask.ANKI_REVIEWS),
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

data class CompensationAllocation(val subject: String, val cards: Int)

data class CompensationTarget(
    /** First selected book that still has compensation cards, following Settings order. */
    val subject: String?,
    /** Suggested compensation workload for today, drawn from the remaining pool. */
    val cards: Int,
    /** Cards not yet kept or suspended across the complete selected compensation pool. */
    val totalEligibleRemaining: Int,
    val remainingDays: Int,
    /** Full card count across every mapped selected compensation subject. */
    val totalCards: Int = totalEligibleRemaining,
    /** Kept plus suspended cards; both count as completed compensation. */
    val completedCards: Int = 0,
    val keptCards: Int = 0,
    val suspendedCards: Int = 0,
    /** Today's cards in the selected book order; continues into the next book when one runs out. */
    val allocations: List<CompensationAllocation> = emptyList()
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
    /** Only cards in the fixed start-of-day due set earn this objective's completion credit. */
    fun reviewedDueCardCount(dueCardIds: Set<Long>, reviewedCardIds: Set<Long>): Int =
        dueCardIds.intersect(reviewedCardIds).size

    /**
     * Recover a missed first-of-day snapshot from the cards still due plus distinct cards
     * answered today that Anki identifies as review-type cards. The caller must exclude
     * first-time learning cards from both input sets. Once recovered, keep the set frozen.
     */
    fun recoverDailyReviewBaseline(
        existingBaseline: Set<Long>?,
        dueNow: Set<Long>,
        reviewedToday: Set<Long>
    ): Set<Long> = when {
        existingBaseline == null -> dueNow + reviewedToday
        reviewedToday.size > existingBaseline.size -> existingBaseline + reviewedToday
        else -> existingBaseline
    }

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
        val total = totalCards.coerceAtLeast(0)
        val kept = studiedCards.coerceIn(0, total)
        val reviewed = maxOf(reviewedCards, kept).coerceIn(0, total)
        val suspended = suspendedCards.coerceIn(0, total)
        // Cards that were reviewed and then suspended are completed work: they stay in the
        // expected total AND in the studied count. Only suspended cards that were never
        // reviewed leave the expected total. (Previously the expected total dropped every
        // suspended card while studied kept the reviewed ones, which understated debt.)
        val reviewedThenSuspended = (reviewed - kept).coerceAtMost(suspended)
        val neverReviewedSuspended = suspended - reviewedThenSuspended
        val eligible = total - neverReviewedSuspended
        val studied = reviewed.coerceAtMost(eligible)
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
     * Every selected, mapped compensation book contributes its complete card pool, whether or
     * not it has already been read in this round. Current reading books stay excluded because
     * their cards are handled by the page-linked tracker. Kept and suspended cards both count as
     * completed; only cards that are neither kept nor suspended remain in the daily workload.
     * The daily quota continues into the next selected book in order when one book runs out.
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
        val selectedProgress = selected.mapNotNull { byName[it.lowercase()] }
        val totalCards = selectedProgress.sumOf { it.totalCards.coerceAtLeast(0) }
        val kept = selectedProgress.sumOf { it.keptCards.coerceAtLeast(0) }
        val suspended = selectedProgress.sumOf { it.suspendedCards.coerceAtLeast(0) }
        val remaining = selectedProgress.sumOf { it.eligibleRemaining }
            .coerceAtMost(totalCards)
        val completed = (totalCards - remaining).coerceAtLeast(0)
        val days = safeDays(remainingDays)
        val remainingBooks = selectedProgress.filter { it.eligibleRemaining > 0 }
        if (remainingBooks.isEmpty()) {
            return CompensationTarget(
                subject = null, cards = 0, totalEligibleRemaining = remaining, remainingDays = days,
                totalCards = totalCards, completedCards = completed, keptCards = kept, suspendedCards = suspended
            )
        }

        val daily = ceil(remaining.toDouble() / days).toInt().coerceAtLeast(1)
        val firstBook = remainingBooks.first()
        // Fill today's quota in the user's book order. When the first book has fewer cards left
        // than the quota, continue into the next selected book instead of dropping the rest
        // (which pushed work onto later days and made targets creep upward).
        var quota = minOf(daily, remaining)
        val allocations = mutableListOf<CompensationAllocation>()
        for (book in remainingBooks) {
            if (quota <= 0) break
            val take = minOf(quota, book.eligibleRemaining)
            allocations += CompensationAllocation(book.subject, take)
            quota -= take
        }
        return CompensationTarget(
            subject = firstBook.subject,
            cards = allocations.sumOf { it.cards },
            totalEligibleRemaining = remaining,
            remainingDays = days,
            totalCards = totalCards,
            completedCards = completed,
            keptCards = kept,
            suspendedCards = suspended,
            allocations = allocations
        )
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
        testDone: Int = 0,
        ankiReviewsTarget: Int = 0,
        ankiReviewsDone: Int = 0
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
            if (DailyTask.ANKI_REVIEWS in settings.enabled) add(result(DailyTask.ANKI_REVIEWS, ankiReviewsTarget, ankiReviewsDone, isMockDay))
            if (DailyTask.RAPID_REVIEW in settings.enabled) add(result(DailyTask.RAPID_REVIEW, rapidReviewTarget, rapidReviewDone, isMockDay))
            if (DailyTask.TEST in settings.enabled) add(result(DailyTask.TEST, testTarget, testDone, isMockDay))
        }
        val complete = if (isMockDay) mockCompleted else goals.filter { it.completion != GoalCompletion.OPTIONAL }
            .all { it.completion == GoalCompletion.COMPLETE }
        return DailyGoalPlan(goals, isMockDay, mockCompleted, complete)
    }
}
