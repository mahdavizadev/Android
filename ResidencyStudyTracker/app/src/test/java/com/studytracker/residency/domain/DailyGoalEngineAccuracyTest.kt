package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DailyGoalEngineAccuracyTest {

    @Test
    fun suspended_after_review_cards_stay_in_the_expected_total_as_completed_work() {
        // 50 cards were reviewed; 20 of them were suspended afterwards. At the last page all
        // 100 cards are expected, 50 are done, so 50 remain (not 30).
        val p = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 100, totalPages = 100, pagesRead = 100,
            studiedCards = 30, suspendedCards = 20, tomorrowPages = 0, reviewedCards = 50
        )
        assertEquals(100, p.eligibleTotal)
        assertEquals(100, p.expectedByPage)
        assertEquals(50, p.studied)
        assertEquals(50, p.debt)
    }

    @Test
    fun never_reviewed_suspended_cards_still_remain_in_the_expected_total() {
        val p = DailyGoalEngine.liveLinkedAnkiProgress(
            totalCards = 100, totalPages = 100, pagesRead = 50,
            studiedCards = 20, suspendedCards = 10, tomorrowPages = 0
        )
        assertEquals(100, p.eligibleTotal)
        assertEquals(50, p.expectedByPage)
        assertEquals(30, p.studied)
        assertEquals(20, p.debt)
    }

    @Test
    fun compensation_quota_spills_into_the_next_selected_book_in_order() {
        val t = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Pulmonology", "Nephrology"),
            progress = listOf(
                AnkiBookProgress("Pulmonology", 3, 0, 0),
                AnkiBookProgress("Nephrology", 100, 0, 0)
            ),
            remainingDays = 5
        )
        // 103 cards over 5 days = 21 today: the last 3 of Pulmonology, then 18 of Nephrology.
        assertEquals("Pulmonology", t.subject)
        assertEquals(21, t.cards)
        assertEquals(103, t.totalEligibleRemaining)
        assertEquals(
            listOf(CompensationAllocation("Pulmonology", 3), CompensationAllocation("Nephrology", 18)),
            t.allocations
        )
    }

    @Test
    fun compensation_quota_can_span_three_books() {
        val t = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("A", "B", "C"),
            progress = listOf(
                AnkiBookProgress("A", 2, 0, 0),
                AnkiBookProgress("B", 3, 0, 0),
                AnkiBookProgress("C", 100, 0, 0)
            ),
            remainingDays = 4
        )
        assertEquals(27, t.cards)
        assertEquals(
            listOf(
                CompensationAllocation("A", 2),
                CompensationAllocation("B", 3),
                CompensationAllocation("C", 22)
            ),
            t.allocations
        )
    }

    @Test
    fun compensation_stays_in_one_book_when_it_has_enough_cards() {
        val t = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Pulmonology"),
            progress = listOf(AnkiBookProgress("Pulmonology", 100, 0, 0)),
            remainingDays = 10
        )
        assertEquals(10, t.cards)
        assertEquals(listOf(CompensationAllocation("Pulmonology", 10)), t.allocations)
    }

    private fun pool(kept: Int) = listOf(AnkiBookProgress("Pulmonology", 300, kept, 0))

    @Test
    fun compensation_target_stays_fixed_while_cards_are_studied_today() {
        // Pool of 300, 10 days left: 30 cards today, no matter how many are already done.
        for (done in listOf(0, 10, 29, 30)) {
            val t = DailyGoalEngine.compensationTarget(
                selectedSubjects = listOf("Pulmonology"),
                progress = pool(kept = done),
                remainingDays = 10,
                creditedToday = done
            )
            assertEquals("done=$done", 30, t.cards)
        }
    }

    @Test
    fun compensation_allocation_covers_only_what_is_left_of_todays_target() {
        val t = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Pulmonology"),
            progress = pool(kept = 10),
            remainingDays = 10,
            creditedToday = 10
        )
        assertEquals(30, t.cards)
        assertEquals(listOf(CompensationAllocation("Pulmonology", 20)), t.allocations)
    }

    @Test
    fun compensation_last_day_does_not_report_done_at_half_the_workload() {
        val t = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Pulmonology"),
            progress = pool(kept = 150),
            remainingDays = 1,
            creditedToday = 150
        )
        assertEquals(300, t.cards)
    }

    @Test
    fun compensation_target_survives_finishing_the_whole_pool_today() {
        val t = DailyGoalEngine.compensationTarget(
            selectedSubjects = listOf("Pulmonology"),
            progress = pool(kept = 300),
            remainingDays = 1,
            creditedToday = 300
        )
        assertEquals(300, t.cards)
        assertEquals(null, t.subject)
        assertEquals(emptyList<CompensationAllocation>(), t.allocations)
    }
}
