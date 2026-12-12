package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompensationCreditTest {
    @Test
    fun due_reviews_of_already_studied_cards_earn_no_compensation_credit() {
        val reviewedToday = setOf(1L, 2L, 3L, 4L)
        val firstAnsweredToday = setOf(3L, 4L)
        assertEquals(setOf(3L, 4L), CompensationCredit.firstStudyIds(reviewedToday, firstAnsweredToday, emptySet()))
    }

    @Test
    fun a_card_first_answered_today_is_credited_even_if_answered_several_times() {
        assertEquals(setOf(9L), CompensationCredit.firstStudyIds(setOf(9L), setOf(9L), emptySet()))
    }

    @Test
    fun nothing_is_credited_when_no_card_was_first_answered_today() {
        assertTrue(CompensationCredit.firstStudyIds(setOf(1L, 2L), emptySet(), emptySet()).isEmpty())
    }

    @Test
    fun without_the_introduced_search_cards_in_todays_due_review_list_are_excluded() {
        val result = CompensationCredit.firstStudyIds(setOf(1L, 2L, 3L), null, setOf(1L, 2L))
        assertEquals(setOf(3L), result)
    }
}
