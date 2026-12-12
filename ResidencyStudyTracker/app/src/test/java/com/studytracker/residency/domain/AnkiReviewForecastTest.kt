package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnkiReviewForecastTest {
    @Test
    fun fillsSevenDaysAndClampsInvalidCounts() {
        val forecast = AnkiReviewForecast.fromCounts(
            date = LocalDate.of(2026, 12, 12),
            countsByDay = mapOf(1 to 12, 3 to -4, 7 to 5, 9 to 99),
            backlog = -2,
            refreshedAtMillis = 100L
        )

        assertEquals(listOf(12, 0, 0, 0, 0, 0, 5), forecast.dailyCounts)
        assertEquals(0, forecast.backlog)
        assertTrue(forecast.isAvailable)
    }

    @Test
    fun failedOrIncompleteForecastIsNotAvailable() {
        assertFalse(AnkiReviewForecast("", emptyList(), 0, 100L).isAvailable)
        assertFalse(AnkiReviewForecast("2026-12-12", List(7) { 0 }, 0, 100L, "Provider error").isAvailable)
    }
}
