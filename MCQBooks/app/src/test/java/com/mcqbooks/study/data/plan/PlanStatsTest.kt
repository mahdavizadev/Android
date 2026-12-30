package com.mcqbooks.study.data.plan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanStatsTest {
    private val today = 20_000L
    private val settings = PlanSettings(books = listOf(PlanBook(1)))

    private fun starred(id: Int, oldData: Boolean, lastDay: Long) = PlanQuestion(
        1, "q$id", 1, id, id, starred = true, seen = true, lastDay = lastDay, streak = 0, oldData = oldData,
    )

    @Test
    fun oldPileDoesNotPushOutNewlyAnswered() {
        val questions = (1..500).map { starred(it, true, today - 100) } +
            (501..520).map { starred(it, false, today - 1) } +
            (1000..1200).map { PlanQuestion(1, "q$it", 2, it, it, starred = false, seen = false) }
        val review = planDay(questions, settings, today).filter { it.kind == PlanKind.STARRED }
        val old = review.count { it.questionId.drop(1).toInt() <= 500 }
        assertTrue(old > 0)
        assertTrue(review.size - old > old)
    }

    @Test
    fun countsMistakesAndLeeches() {
        val questions = listOf(
            PlanQuestion(1, "a", 1, 1, 1, starred = false, seen = true, lastDay = today, wrong = 6),
            PlanQuestion(1, "b", 1, 2, 2, starred = false, seen = true, lastDay = today, wrong = 1),
            PlanQuestion(1, "c", 1, 3, 3, starred = false, seen = false),
        )
        val stats = planStats(questions, settings, today)
        assertEquals(1, stats.remainingNew)
        assertEquals(listOf(1L to 2), stats.mistakesByBook)
        assertEquals(listOf("a"), stats.leeches.map { it.questionId })
    }
}
