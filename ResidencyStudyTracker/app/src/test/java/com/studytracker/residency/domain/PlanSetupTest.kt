package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class PlanSetupTest {
    @Test
    fun sixRoundsUseAllWeightsAndReserveRapidReview() {
        val start = LocalDate.of(2026, 1, 1)
        val exam = start.plusDays(100)
        val rounds = PlanSetup.buildRounds(start, exam, 6, 7)

        assertEquals(7, rounds.size)
        assertEquals(7, ChronoUnit.DAYS.between(rounds.last().start, rounds.last().end).toInt() + 1)
        assertEquals(start, rounds.first().start)
        assertEquals(exam.minusDays(7), rounds[5].end.plusDays(1))
        assertTrue(rounds.zipWithNext().all { (a, b) -> a.end.plusDays(1) == b.start })
    }

    @Test
    fun fewerRoundsDiscardWeightsFromTheBeginning() {
        val start = LocalDate.of(2026, 1, 1)
        val exam = start.plusDays(100)
        val two = PlanSetup.buildRounds(start, exam, 2, 7).take(2)
        val durations = two.map { ChronoUnit.DAYS.between(it.start, it.end).toInt() + 1 }
        assertTrue(kotlin.math.abs(durations[0] - durations[1]) <= 1)
    }

    @Test
    fun customRoundDurationsOverrideTheSuggestedRatio() {
        val start = LocalDate.of(2026, 1, 1)
        val exam = start.plusDays(100)
        val rounds = PlanSetup.buildRounds(start, exam, 3, 7, listOf(20, 30, 43))
        val durations = rounds.take(3).map { ChronoUnit.DAYS.between(it.start, it.end).toInt() + 1 }
        assertEquals(listOf(20, 30, 43), durations)
    }

    @Test(expected = IllegalArgumentException::class)
    fun customRoundDurationsMustCoverAllReadingDays() {
        PlanSetup.buildRounds(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 4, 11),
            3,
            7,
            listOf(20, 30, 40)
        )
    }

    @Test
    fun zeroRapidReviewDaysDoesNotCreateAnEmptyReviewRound() {
        val start = LocalDate.of(2026, 1, 1)
        val exam = start.plusDays(100)
        val rounds = PlanSetup.buildRounds(start, exam, 1, 0)
        assertEquals(1, rounds.size)
        assertEquals(exam.minusDays(1), rounds.single().end)
    }

    @Test
    fun futureRecalculationPreservesCompletedRoundAndCurrentRoundStart() {
        val today = LocalDate.of(2026, 2, 1)
        val original = listOf(
            Round(1, "Round 1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 20)),
            Round(2, "Round 2", LocalDate.of(2026, 1, 21), LocalDate.of(2026, 2, 20)),
            Round(3, "Round 3", LocalDate.of(2026, 2, 21), LocalDate.of(2026, 3, 10)),
            Round(4, "Rapid review", LocalDate.of(2026, 3, 11), LocalDate.of(2026, 3, 17))
        )
        val updated = PlanSetup.recalculateFutureRounds(original, today, LocalDate.of(2026, 3, 18), 7)

        assertEquals(original.first(), updated.first())
        assertEquals(original[1].start, updated[1].start)
        assertEquals(updated[1].end.plusDays(1), updated[2].start)
        assertEquals("Rapid review", updated.last().name)
    }

    @Test
    fun futureRecalculationPreservesCustomRoundDurationProportions() {
        val today = LocalDate.of(2026, 1, 20)
        val original = listOf(
            Round(1, "Round 1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 10)),
            Round(2, "Round 2", LocalDate.of(2026, 1, 11), LocalDate.of(2026, 2, 9)),
            Round(3, "Round 3", LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 19)),
            Round(4, "Rapid review", LocalDate.of(2026, 2, 20), LocalDate.of(2026, 2, 26))
        )

        val updated = PlanSetup.recalculateFutureRounds(
            original, today, LocalDate.of(2026, 2, 16), rapidReviewDays = 7
        )
        val reading = updated.filterNot { it.name.contains("review", ignoreCase = true) }
        val remainingDurations = reading.mapIndexed { index, round ->
            val start = if (index == 1) today else round.start
            ChronoUnit.DAYS.between(start, round.end).toInt() + 1
        }

        assertEquals(original.first(), reading.first())
        assertEquals(original[1].start, reading[1].start)
        assertEquals(15, remainingDurations[1])
        assertEquals(5, remainingDurations[2])
    }

    @Test
    fun subjectsAreParsedWithOptionalGroup() {
        val subjects = PlanSetup.parseSubjects(
            "Cardiology | 470 | A\nSurgery | 850",
            grouped = true
        )
        assertEquals(GroupId.A, subjects[0].group)
        assertEquals(GroupId.B, subjects[1].group)
        assertEquals(1320, subjects.sumOf { it.pages ?: 0 })
    }
}
