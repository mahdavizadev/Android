package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyGoalEngineTest {
    @Test fun daily_goal_completion_includes_the_anki_due_reviews_objective() {
        val plan = DailyGoalEngine.completion(
            settings = DailyGoalSettings(enabled = setOf(DailyTask.ANKI_REVIEWS)),
            isMockDay = false,
            mockCompleted = false,
            mainBookTarget = 0,
            mainBookDone = 0,
            ankiTarget = 0,
            ankiDone = 0,
            ankiReviewsTarget = 8,
            ankiReviewsDone = 5
        )
        val goal = plan.goals.single()
        assertEquals(DailyTask.ANKI_REVIEWS, goal.task)
        assertEquals(8, goal.target)
        assertEquals(5, goal.completed)
        assertEquals(3, goal.remaining)
        assertFalse(plan.dayComplete)
    }

    @Test fun daily_anki_review_baseline_recovers_green_reviews_without_new_learning_cards() {
        val remainingGreenReviews = (1L..7L).toSet()
        val alreadyAnsweredGreenReviews = (8L..167L).toSet()
        // Newly introduced cards that entered learning are intentionally absent from the
        // rated:1 is:review result supplied by AnkiDroid.
        val newlyLearningCards = (168L..637L).toSet()
        val recovered = DailyGoalEngine.recoverDailyReviewBaseline(
            existingBaseline = null,
            dueNow = remainingGreenReviews,
            reviewedToday = alreadyAnsweredGreenReviews
        )
        assertEquals(167, recovered.size)
        assertEquals(160, DailyGoalEngine.reviewedDueCardCount(recovered, alreadyAnsweredGreenReviews))
        assertTrue(recovered.intersect(newlyLearningCards).isEmpty())
    }

    @Test fun daily_anki_review_baseline_is_never_grown_once_captured() {
        // Morning capture: 7 + 160 due reviews. Later, a new card that graduated today and a
        // few extra cards show up as "reviewed today"; none of them may enter the baseline.
        val morning = (1L..167L).toSet()
        val reviewedToday = (8L..167L).toSet() + (900L..960L).toSet()
        assertEquals(
            morning,
            DailyGoalEngine.recoverDailyReviewBaseline(morning, setOf(1L), reviewedToday, setOf(900L))
        )
    }

    @Test fun late_recovery_leaves_out_cards_first_learned_today_even_after_they_graduate() {
        val stillDue = (1L..7L).toSet()
        val answeredGreen = (8L..167L).toSet()
        val graduatedNewCards = (700L..739L).toSet() // new today, graduated to review today
        val recovered = DailyGoalEngine.recoverDailyReviewBaseline(
            existingBaseline = null,
            dueNow = stillDue,
            reviewedToday = answeredGreen + graduatedNewCards,
            introducedToday = graduatedNewCards
        )
        assertEquals(167, recovered.size)
        assertTrue(recovered.intersect(graduatedNewCards).isEmpty())
    }

    @Test fun late_recovery_without_introduced_search_still_returns_due_plus_reviewed() {
        val recovered = DailyGoalEngine.recoverDailyReviewBaseline(null, setOf(1L, 2L), setOf(3L), null)
        assertEquals(setOf(1L, 2L, 3L), recovered)
    }

    @Test fun review_cap_limits_target_and_completed() {
        assertEquals(200 to 120, DailyGoalEngine.applyReviewCap(500, 120, 200))
        assertEquals(200 to 200, DailyGoalEngine.applyReviewCap(500, 300, 200))
        assertEquals(150 to 90, DailyGoalEngine.applyReviewCap(150, 90, 200))
        assertEquals(500 to 120, DailyGoalEngine.applyReviewCap(500, 120, 0))
    }

    @Test fun daily_anki_review_baseline_stays_frozen_after_recovery() {
        val frozen = (1L..167L).toSet()
        val reviewedToday = (8L..167L).toSet()
        assertEquals(
            frozen,
            DailyGoalEngine.recoverDailyReviewBaseline(frozen, setOf(168L, 169L), reviewedToday)
        )
    }

    @Test fun daily_anki_review_goal_credits_only_distinct_cards_from_the_start_of_day_due_set() {
        val dueAtStart = setOf(10L, 20L, 30L, 40L)
        val reviewedToday = setOf(10L, 30L, 50L, 60L)
        assertEquals(2, DailyGoalEngine.reviewedDueCardCount(dueAtStart, reviewedToday))
        assertEquals(0, DailyGoalEngine.reviewedDueCardCount(emptySet(), reviewedToday))
    }

    @Test fun live_anki_progress_uses_cumulative_page_ratio_and_reports_debt_and_tomorrow_load() {
        val progress = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 3000,
            totalPages = 300,
            pagesRead = 100,
            studiedCards = 800,
            suspendedCards = 0,
            tomorrowPages = 200
        )
        assertEquals(1000, progress.expectedByPage)
        assertEquals(800, progress.studied)
        assertEquals(200, progress.debt)
        assertEquals(200, progress.dueToday)
        assertEquals(2200, progress.tomorrowLoad)
        assertEquals(3000, progress.eligibleTotal)
    }

    @Test fun suspending_cards_never_reduces_the_page_based_expected_total() {
        val progress = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 3000, totalPages = 300, pagesRead = 100,
            studiedCards = 800, suspendedCards = 300, tomorrowPages = 200
        )
        assertEquals(1000, progress.expectedByPage)
        assertEquals(1100, progress.studied)
        assertEquals(0, progress.debt)
        assertEquals(1900, progress.tomorrowLoad)
        assertEquals(3000, progress.eligibleTotal)
    }

    @Test fun linked_progress_credits_kept_and_suspended_against_fixed_page_expectation() {
        val initial = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 100, totalPages = 100, pagesRead = 40,
            studiedCards = 10, suspendedCards = 20, tomorrowPages = 0
        )
        assertEquals(40, initial.expectedByPage)
        assertEquals(30, initial.studied)
        assertEquals(10, initial.debt)

        val afterMoreSuspensions = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 100, totalPages = 100, pagesRead = 40,
            studiedCards = 10, suspendedCards = 30, tomorrowPages = 0
        )
        assertEquals(40, afterMoreSuspensions.expectedByPage)
        assertEquals(40, afterMoreSuspensions.studied)
        assertEquals(0, afterMoreSuspensions.debt)
    }

    @Test fun reviewed_cards_still_count_as_work_after_being_suspended() {
        // 250 cards were reviewed; 100 were then suspended. All 250 reviews remain credited,
        // while only 150 reviewed cards remain in the kept/active pool.
        val progress = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 1000,
            totalPages = 100,
            pagesRead = 25,
            studiedCards = 150,
            suspendedCards = 100,
            tomorrowPages = 0,
            reviewedCards = 250
        )
        assertEquals(250, progress.studied)
        assertEquals(0, progress.debt)
        assertEquals(250, progress.expectedByPage)
        assertEquals(1000, progress.eligibleTotal)
    }

    @Test fun live_anki_progress_caps_pages_at_book_end_and_uses_remaining_cards() {
        val progress = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 3000,
            totalPages = 300,
            pagesRead = 250,
            studiedCards = 2200,
            suspendedCards = 0,
            tomorrowPages = 100
        )
        assertEquals(2500, progress.expectedByPage)
        assertEquals(300, progress.debt)
        assertEquals(800, progress.tomorrowLoad)
    }

    @Test fun linked_anki_target_uses_remaining_cards_and_remaining_pages() {
        val target = DailyGoalEngine.linkedAnkiTarget(
            totalCards = 1200, totalPages = 600, recommendedPages = 100,
            pagesAlreadyRead = 0, alreadyKept = 300, alreadySuspended = 100
        )
        assertEquals(134, target.expected)
        assertEquals(107, target.lowerBound)
        assertEquals(160, target.upperBound)
        assertEquals(800, target.remaining)
    }

    @Test fun linked_anki_catches_up_when_card_progress_lags_behind_reading() {
        val target = DailyGoalEngine.linkedAnkiTarget(
            totalCards = 1000, totalPages = 1000, recommendedPages = 50,
            pagesAlreadyRead = 500, alreadyKept = 200, alreadySuspended = 0
        )
        // 800 cards remain for 500 unread pages: 80 cards for the next 50 pages.
        assertEquals(80, target.expected)
        assertEquals(800, target.remaining)
    }

    @Test fun linked_anki_target_drops_when_cards_are_ahead_of_reading() {
        val target = DailyGoalEngine.linkedAnkiTarget(
            totalCards = 1000, totalPages = 1000, recommendedPages = 50,
            pagesAlreadyRead = 500, alreadyKept = 700, alreadySuspended = 100
        )
        assertEquals(20, target.expected)
        assertEquals(200, target.remaining)
    }

    @Test fun finishing_the_book_requires_all_remaining_linked_cards() {
        val target = DailyGoalEngine.linkedAnkiTarget(
            totalCards = 1000, totalPages = 1000, recommendedPages = 0,
            pagesAlreadyRead = 1000, alreadyKept = 600, alreadySuspended = 100
        )
        assertEquals(300, target.expected)
        assertEquals(300, target.remaining)
    }

    @Test fun linked_anki_is_capped_by_cards_not_yet_kept_or_suspended() {
        val target = DailyGoalEngine.linkedAnkiTarget(
            totalCards = 100, totalPages = 100, recommendedPages = 80,
            pagesAlreadyRead = 0, alreadyKept = 75, alreadySuspended = 20
        )
        assertEquals(4, target.expected)
        assertEquals(5, target.upperBound)
    }

    @Test fun compensation_excludes_current_book_and_terminal_cards() {
        val target = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Cardiology", "Pulmonology"),
            currentBook = "Cardiology",
            progress = listOf(
                AnkiBookProgress("Cardiology", 500, 100, 0),
                AnkiBookProgress("Pulmonology", 400, 100, 100)
            ),
            remainingDays = 10
        )
        assertEquals("Pulmonology", target.subject)
        assertEquals(20, target.cards)
        assertEquals(200, target.totalEligibleRemaining)
        assertEquals(400, target.totalCards)
        assertEquals(200, target.completedCards)
        assertEquals(100, target.keptCards)
        assertEquals(100, target.suspendedCards)
    }

    @Test fun compensation_obeys_selected_subject_order() {
        val target = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Nephrology", "Pulmonology"),
            currentBook = "Cardiology",
            progress = listOf(
                AnkiBookProgress("Pulmonology", 100, 0, 0),
                AnkiBookProgress("Nephrology", 100, 0, 0)
            ),
            remainingDays = 10
        )
        assertEquals("Nephrology", target.subject)
        assertEquals(20, target.cards)
    }

    @Test fun compensation_excludes_every_book_in_todays_plan_and_never_crosses_book_order() {
        val target = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Cardiology", "Pulmonology", "Nephrology"),
            currentBook = null,
            progress = listOf(
                AnkiBookProgress("Cardiology", 100, 0, 0),
                AnkiBookProgress("Pulmonology", 100, 0, 0),
                AnkiBookProgress("Nephrology", 5, 0, 0)
            ),
            currentBooks = setOf("Cardiology", "Pulmonology"),
            remainingDays = 10
        )
        assertEquals("Nephrology", target.subject)
        assertEquals(1, target.cards)
        assertEquals(5, target.totalEligibleRemaining)
    }

    @Test fun actually_logged_book_overrides_suggested_order_for_todays_tasks() {
        val active = DailyGoalEngine.activeBookSubjects(
            plannedSubjects = listOf("Pulmonology", "Cardiology"),
            loggedPagesBySubject = mapOf("Endocrine" to 45)
        )
        assertEquals(listOf("Endocrine"), active)
        val compensation = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Pulmonology", "Endocrine"),
            currentBooks = active.toSet(),
            progress = listOf(
                AnkiBookProgress("Pulmonology", 100, 0, 0),
                AnkiBookProgress("Endocrine", 100, 0, 0)
            ),
            remainingDays = 10
        )
        assertEquals("Pulmonology", compensation.subject)
        assertEquals(
            listOf("Pulmonology", "Cardiology"),
            DailyGoalEngine.activeBookSubjects(
                plannedSubjects = listOf("Pulmonology", "Cardiology"),
                loggedPagesBySubject = emptyMap()
            )
        )
    }

    @Test fun every_future_target_rebalances_from_remaining_work_and_days() {
        assertEquals(25, DailyGoalEngine.futureDailyTarget(100, 4))
        assertEquals(34, DailyGoalEngine.futureDailyTarget(100, 3))
        assertEquals(0, DailyGoalEngine.futureDailyTarget(0, 3))
    }

    @Test fun mock_day_requires_only_mock_and_extra_work_remains_visible() {
        val plan = DailyGoalEngine.completion(
            settings = DailyGoalSettings(setOf(DailyTask.MAIN_BOOK, DailyTask.ANKI)),
            isMockDay = true, mockCompleted = true,
            mainBookTarget = 100, mainBookDone = 0,
            ankiTarget = 50, ankiDone = 10
        )
        assertTrue(plan.dayComplete)
        assertEquals(2, plan.goals.size)
        assertTrue(plan.goals.all { it.completion == GoalCompletion.OPTIONAL })
    }

    @Test fun ordinary_day_is_complete_only_when_all_enabled_goals_are_met() {
        val partial = DailyGoalEngine.completion(
            DailyGoalSettings(setOf(DailyTask.MAIN_BOOK, DailyTask.ANKI)),
            false, false, 100, 100, 50, 49
        )
        assertFalse(partial.dayComplete)
        val complete = DailyGoalEngine.completion(
            DailyGoalSettings(setOf(DailyTask.MAIN_BOOK, DailyTask.ANKI)),
            false, false, 100, 120, 50, 60
        )
        assertTrue(complete.dayComplete)
    }
}
