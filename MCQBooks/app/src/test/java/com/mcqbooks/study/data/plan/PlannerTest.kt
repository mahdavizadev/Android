package com.mcqbooks.study.data.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerTest {
    private val today = 20_000L
    private val settings = PlanSettings(listOf(PlanBook(1), PlanBook(2)))

    private fun q(
        id: Int, book: Long = 1, chapter: Int = 1, starred: Boolean = false, seen: Boolean = false,
        lastDay: Long? = null, wrong: Int = 0, streak: Int = 0,
    ) = PlanQuestion(book, "q$book-$id", chapter, id, id, starred, seen, lastDay, wrong, streak)

    private fun fresh(count: Int, book: Long = 1) = (1..count).map { q(it, book) }
    private fun starred(count: Int) = (1..count).map { q(1000 + it, starred = true, seen = true, lastDay = today - 40) }
    private fun mistakes(count: Int) = (1..count).map { q(2000 + it, seen = true, lastDay = today - 2, wrong = 1) }
    private fun old(count: Int) = (1..count).map { q(3000 + it, seen = true, lastDay = today - 60, streak = 1) }
    private fun List<PlanItem>.of(kind: PlanKind) = count { it.kind == kind }

    @Test fun defaultDayIsSeventyNewAndThirtyReview() {
        val day = planDay(fresh(500) + starred(50) + mistakes(50) + old(50), settings, today)
        assertEquals(100, day.size)
        assertEquals(70, day.of(PlanKind.NEW))
        assertEquals(15, day.of(PlanKind.MISTAKE))
        assertEquals(12, day.of(PlanKind.STARRED))
        assertEquals(3, day.of(PlanKind.OLD))
    }

    @Test fun unusedReviewPlacesGoToNew() {
        val day = planDay(fresh(500) + starred(2), settings, today)
        assertEquals(98, day.of(PlanKind.NEW))
    }

    @Test fun reviewNeverReachesHalf() {
        val day = planDay(fresh(500) + starred(200) + mistakes(200) + old(200), settings.copy(reviewPercent = 90), today)
        assertEquals(49, day.size - day.of(PlanKind.NEW))
        val nearEnd = planDay(fresh(4) + starred(50), settings, today)
        assertEquals(4, nearEnd.of(PlanKind.STARRED))
    }

    @Test fun newFollowsBookThenChapterThenNumber() {
        val questions = fresh(3, book = 2) + q(1, chapter = 2) + q(2, chapter = 1) + q(9, chapter = 1)
        val day = planDay(questions, settings.copy(perDay = 4), today)
        assertEquals(listOf("q1-2", "q1-9", "q1-1", "q2-1"), day.map { it.questionId })
    }

    @Test fun booksTogetherFollowTheirShares() {
        val s = settings.copy(books = listOf(PlanBook(1, share = 3), PlanBook(2, share = 1)), booksAtOnce = 2, perDay = 40)
        val day = planDay(fresh(100, 1) + fresh(100, 2), s, today)
        assertEquals(30, day.count { it.bookId == 1L })
        assertEquals(10, day.count { it.bookId == 2L })
    }

    @Test fun filtersAndFinishChapter() {
        val questions = (1..10).map { q(it) } + (11..20).map { q(it, chapter = 2) }
        assertEquals(10, planDay(questions, settings.copy(perDay = 3, finishChapter = true), today).size)
        assertTrue(planDay(questions, settings.copy(parity = PlanParity.ODD), today).all { it.questionId.substringAfter('-').toInt() % 2 == 1 })
    }

    @Test fun missedDaysDoNotPileUp() {
        val questions = fresh(500) + starred(300) + mistakes(300)
        assertEquals(planDay(questions, settings, today).size, planDay(questions, settings, today + 30).size)
        assertEquals(100, planDay(questions, settings, today + 30).size)
    }

    @Test fun starredSpacingAndStarChange() {
        val base = q(1, starred = true, seen = true, lastDay = today)
        assertEquals(listOf(1L, 3L, 7L, 16L, 35L, 35L), (0..5).map { dueDay(base.copy(streak = it), today, null) - today })
        assertEquals(30L, dueDay(base.copy(starred = false, streak = 1), today, null) - today)
        assertEquals(90L, dueDay(base.copy(starred = false, streak = 3), today, null) - today)
        assertEquals(10L, dueDay(base.copy(streak = 4), today, today + 30) - today)
    }

    @Test fun oneLeechDoesNotComeEveryDay() {
        val leech = q(1, seen = true, lastDay = today, wrong = 6)
        assertTrue(isLeech(leech))
        assertEquals(today + 7, dueDay(leech, today, null))
        assertEquals(today + 7, dueDay(leech, today, today + 3))
    }

    @Test fun oftenWrongStarredComesFirst() {
        val questions = fresh(50) + q(60, seen = true, lastDay = today - 9, wrong = 4) +
            q(61, starred = true, seen = true, lastDay = today - 9, wrong = 2)
        val day = planDay(questions, settings.copy(perDay = 20, order = PlanOrder.REVIEW_FIRST), today)
        assertEquals("q1-61", day.first().questionId)
    }

    @Test fun examCopiesAreNeverNewButJoinStarredReview() {
        val questions = fresh(20) + q(1, chapter = 999, starred = true).copy(questionId = "exam")
        val day = planDay(questions, settings, today)
        assertEquals(PlanKind.STARRED, day.single { it.questionId == "exam" }.kind)
    }

    @Test fun restDaysLightDaysMoreAndSkip() {
        val weekDay = java.time.LocalDate.ofEpochDay(today).dayOfWeek.value
        val questions = fresh(500) + fresh(500, 2)
        assertTrue(planDay(questions, settings.copy(restDays = setOf(weekDay)), today).isEmpty())
        assertEquals(20, planDay(questions, settings.copy(restDays = setOf(weekDay)), today, extra = 20).size)
        assertEquals(50, planDay(questions, settings.copy(lightDays = setOf(weekDay)), today).size)
        assertEquals(120, planDay(questions, settings, today, extra = 20).size)
        assertTrue(planDay(questions, settings, today, skipped = setOf(1L)).all { it.bookId == 2L })
    }

    @Test fun passedFinishDateUsesTheNumberPerDay() {
        val s = settings.copy(finishDay = today - 1)
        assertEquals(100, planDay(fresh(700), s, today).size)
        assertEquals(today + 9, forecastFinishDay(700, s, today))
    }

    @Test fun finishDateSetsTheNumber() {
        val s = settings.copy(finishDay = today + 9)
        assertEquals(70, planDay(fresh(700), s, today).size * 70 / 100)
        assertEquals(today + 9, forecastFinishDay(700, s, today))
        assertEquals(today + 9, forecastFinishDay(700, settings, today))
    }
}
