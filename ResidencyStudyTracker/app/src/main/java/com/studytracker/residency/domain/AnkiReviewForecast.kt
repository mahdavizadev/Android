package com.studytracker.residency.domain

import java.time.LocalDate

/**
 * Collection-wide snapshot of Anki's already-scheduled review load.
 * Day 1 is tomorrow; backlog is overdue before the current Anki study day.
 */
data class AnkiReviewForecast(
    val date: String,
    val dailyCounts: List<Int>,
    val backlog: Int,
    val refreshedAtMillis: Long,
    val error: String? = null
) {
    val isAvailable: Boolean
        get() = refreshedAtMillis > 0L && error == null && dailyCounts.size == FORECAST_DAYS

    companion object {
        const val FORECAST_DAYS = 7

        fun fromCounts(
            date: LocalDate,
            countsByDay: Map<Int, Int>,
            backlog: Int,
            refreshedAtMillis: Long
        ) = AnkiReviewForecast(
            date = date.toString(),
            dailyCounts = (1..FORECAST_DAYS).map { day -> (countsByDay[day] ?: 0).coerceAtLeast(0) },
            backlog = backlog.coerceAtLeast(0),
            refreshedAtMillis = refreshedAtMillis
        )
    }
}
