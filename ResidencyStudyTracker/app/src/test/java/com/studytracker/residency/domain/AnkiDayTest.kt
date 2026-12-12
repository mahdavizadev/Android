package com.studytracker.residency.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class AnkiDayTest {
    private val zone = ZoneId.of("Asia/Tehran")

    private fun at(date: String, h: Int, m: Int = 0) =
        ZonedDateTime.of(LocalDate.parse(date).atTime(h, m), zone)

    @Test fun studying_at_1_30_am_still_belongs_to_the_previous_anki_day() {
        assertEquals(LocalDate.parse("2026-12-12"), AnkiDay.today(at("2026-12-13", 1, 30), 4))
    }

    @Test fun the_new_anki_day_starts_exactly_at_the_rollover_hour() {
        assertEquals(LocalDate.parse("2026-12-12"), AnkiDay.today(at("2026-12-13", 3, 59), 4))
        assertEquals(LocalDate.parse("2026-12-13"), AnkiDay.today(at("2026-12-13", 4, 0), 4))
    }

    @Test fun rollover_hour_zero_matches_the_calendar_day() {
        assertEquals(LocalDate.parse("2026-12-13"), AnkiDay.today(at("2026-12-13", 0, 5), 0))
    }

    @Test fun day_window_runs_from_rollover_to_the_next_rollover() {
        val day = LocalDate.parse("2026-12-12")
        assertEquals(at("2026-12-12", 4).toEpochSecond(), AnkiDay.startEpochSecond(day, zone, 4))
        assertEquals(at("2026-12-13", 4).toEpochSecond(), AnkiDay.endEpochSecond(day, zone, 4))
    }

    @Test fun rollover_uses_local_clock_across_daylight_saving_transition() {
        val london = ZoneId.of("Europe/London")
        val afterSpringForward = ZonedDateTime.of(LocalDate.parse("2026-03-29").atTime(4, 0), london)
        assertEquals(LocalDate.parse("2026-03-29"), AnkiDay.today(afterSpringForward, 4))
    }

    @Test fun out_of_range_rollover_hours_are_clamped_to_23() {
        // 99 -> 23: at 12:00 on the 13th the Anki day is still the 12th; at 23:00 it flips.
        assertEquals(LocalDate.parse("2026-12-12"), AnkiDay.today(at("2026-12-13", 12), 99))
        assertEquals(LocalDate.parse("2026-12-13"), AnkiDay.today(at("2026-12-13", 23), 99))
    }
}
