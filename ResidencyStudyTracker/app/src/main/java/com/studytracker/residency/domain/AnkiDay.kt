package com.studytracker.residency.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Anki's study day does not end at midnight: it rolls over at the collection's
 * "next day starts at" hour (4 AM by default). Anki's own searches (is:due, rated:1,
 * introduced:1) follow that cutoff, so every Anki-based daily goal must use the same day.
 * The reading plan keeps using the calendar day; only Anki goals use this.
 */
object AnkiDay {
    const val DEFAULT_ROLLOVER_HOUR = 4

    private fun hour(rolloverHour: Int) = rolloverHour.coerceIn(0, 23)

    /** The Anki study day that [now] belongs to. At 01:30 with a 4 AM rollover it is still yesterday. */
    fun today(now: ZonedDateTime, rolloverHour: Int = DEFAULT_ROLLOVER_HOUR): LocalDate {
        // Compare local wall-clock time: subtracting elapsed hours can cross a DST boundary
        // and incorrectly keep the previous Anki day after the configured rollover.
        val local = now.toLocalDateTime()
        return if (local.hour < hour(rolloverHour)) local.toLocalDate().minusDays(1) else local.toLocalDate()
    }

    /** Epoch second at which [day] starts in Anki's terms (local wall-clock rollover hour). */
    fun startEpochSecond(day: LocalDate, zone: ZoneId, rolloverHour: Int = DEFAULT_ROLLOVER_HOUR): Long =
        day.atTime(hour(rolloverHour), 0).atZone(zone).toEpochSecond()

    fun endEpochSecond(day: LocalDate, zone: ZoneId, rolloverHour: Int = DEFAULT_ROLLOVER_HOUR): Long =
        startEpochSecond(day.plusDays(1), zone, rolloverHour)
}
