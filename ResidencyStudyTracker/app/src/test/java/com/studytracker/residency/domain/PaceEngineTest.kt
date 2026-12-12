package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaceEngineTest {

    private val anchor: LocalDate = LocalDate.of(2026, 11, 30)

    private fun jd(y: Int, m: Int, d: Int): LocalDate = Jalali.toGregorian(JDate(y, m, d))

    private fun defaultMocks(): List<LocalDate> = listOf(
        jd(1405, 9, 22), jd(1405, 9, 26), jd(1405, 10, 2),
        jd(1405, 10, 13), jd(1405, 10, 19), jd(1405, 10, 25)
    )

    private fun cfg(): PlanConfig = PlanConfig(
        settings = Settings(anchor = anchor, exam = jd(1406, 2, 9)),
        groups = listOf(
            GroupCfg(GroupId.A, 1228, 200),
            GroupCfg(GroupId.B, 5450, 150),
            GroupCfg(GroupId.C, 1371, 130)
        ),
        rounds = listOf(
            Round(1, "Round 1", jd(1405, 9, 9), jd(1405, 11, 1)),
            Round(2, "Round 2", jd(1405, 11, 2), jd(1405, 12, 9)),
            Round(3, "Round 3", jd(1405, 12, 10), jd(1406, 1, 8)),
            Round(4, "Round 4", jd(1406, 1, 9), jd(1406, 2, 1)),
            Round(5, "Quick review", jd(1406, 2, 2), jd(1406, 2, 8))
        ),
        mockDates = defaultMocks(),
        segments = emptyList(),
        subjects = listOf(
            Subject("Pulmonology", GroupId.A, 242),
            Subject("Cardiology", GroupId.A, 470),
            Subject("Rheumatology", GroupId.A, 243),
            Subject("Endocrine", GroupId.A, null),
            Subject("Nephrology", GroupId.B, 281),
            Subject("Hematology", GroupId.B, null),
            Subject("Pathology", GroupId.C, null),
            Subject("Psychiatry", GroupId.C, null),
            Subject("Ortho", GroupId.C, null),
            Subject("Neuro", GroupId.C, null),
            Subject("Urology", GroupId.C, null)
        ),
        exams = emptyList(),
        aliases = mapOf("pulmo" to "Pulmonology")
    )

    private fun day(c: PlanConfig, n: Int, vararg e: Pair<String, Int>) =
        DayLog(c.dateOf(n), e.map { Entry(it.first, it.second) }, null, null, null, "")

    private fun sampleLog(c: PlanConfig): List<DayLog> = listOf(
        day(c, 1, "Pulmonology" to 178),
        day(c, 2, "Pulmonology" to 64, "Cardiology" to 114),
        day(c, 3, "Cardiology" to 178),
        day(c, 4, "Cardiology" to 178)
    )

    // ---------- config helpers ----------

    @Test
    fun dayOf_and_dateOf() {
        val c = cfg()
        assertEquals(1, c.dayOf(anchor))
        assertEquals(14, c.dayOf(jd(1405, 9, 22)))
        assertEquals(53, c.dayOf(jd(1405, 11, 1)))
        assertEquals(anchor, c.dateOf(1))
        assertEquals(jd(1405, 9, 22), c.dateOf(14))
        assertEquals(0, c.dayOf(anchor.minusDays(1)))
    }

    @Test
    fun mock_days_are_14_18_24_35_41_47() {
        val c = cfg()
        val mocks = (1..53).filter { PaceEngine.isMock(c, it) }
        assertEquals(listOf(14, 18, 24, 35, 41, 47), mocks)
    }

    // ---------- segments and integrity ----------

    @Test
    fun default_segments() {
        assertEquals(
            listOf(
                Segment(GroupId.A, 1, 6),
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.C, 43, 53)
            ),
            PaceEngine.buildSegments(cfg())
        )
    }

    @Test
    fun segments_follow_group_order() {
        val c = cfg().let { it.copy(settings = it.settings.copy(groupOrder = listOf(GroupId.C, GroupId.B, GroupId.A))) }
        assertEquals(
            listOf(
                Segment(GroupId.C, 1, 11),
                Segment(GroupId.B, 12, 47),
                Segment(GroupId.A, 48, 53)
            ),
            PaceEngine.buildSegments(c)
        )
    }

    @Test
    fun reading_days_6_31_10_total_47_and_integrity_ok() {
        val c = cfg()
        assertEquals(6, PaceEngine.readingDays(c, GroupId.A).size)
        assertEquals(31, PaceEngine.readingDays(c, GroupId.B).size)
        assertEquals(10, PaceEngine.readingDays(c, GroupId.C).size)
        val integrity = PaceEngine.integrity(c)
        assertTrue(integrity.messages.toString(), integrity.ok)
        assertEquals(47, integrity.readingDays)
        assertEquals(47, integrity.expectedReadingDays)
    }

    @Test
    fun groupOf_follows_segments() {
        val c = cfg()
        assertEquals(GroupId.A, PaceEngine.groupOf(c, 1))
        assertEquals(GroupId.A, PaceEngine.groupOf(c, 6))
        assertEquals(GroupId.B, PaceEngine.groupOf(c, 7))
        assertEquals(GroupId.B, PaceEngine.groupOf(c, 42))
        assertEquals(GroupId.C, PaceEngine.groupOf(c, 43))
        assertEquals(GroupId.C, PaceEngine.groupOf(c, 53))
        assertNull(PaceEngine.groupOf(c, 0))
        assertNull(PaceEngine.groupOf(c, 54))
    }

    @Test
    fun manual_segments_override_auto_segments() {
        val c = cfg().copy(
            segments = listOf(
                Segment(GroupId.A, 1, 10),
                Segment(GroupId.B, 11, 40),
                Segment(GroupId.C, 41, 53)
            )
        )
        assertEquals(GroupId.A, PaceEngine.groupOf(c, 10))
        assertEquals(GroupId.B, PaceEngine.groupOf(c, 11))
        val integrity = PaceEngine.integrity(c)
        assertTrue(integrity.messages.toString(), integrity.ok)
        assertEquals(10, PaceEngine.readingDays(c, GroupId.A).size)
        assertEquals(26, PaceEngine.readingDays(c, GroupId.B).size)
        assertEquals(11, PaceEngine.readingDays(c, GroupId.C).size)
    }

    @Test
    fun integrity_detects_gap_in_segments() {
        val c = cfg().copy(
            segments = listOf(
                Segment(GroupId.A, 1, 5),
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.C, 43, 53)
            )
        )
        val i = PaceEngine.integrity(c)
        assertFalse(i.ok)
        assertTrue(i.messages.toString(), i.messages.any { it.contains("Not covered") })
    }

    @Test
    fun integrity_detects_overlap_and_unsorted() {
        val overlap = cfg().copy(
            segments = listOf(
                Segment(GroupId.A, 1, 8),
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.C, 43, 53)
            )
        )
        val i1 = PaceEngine.integrity(overlap)
        assertFalse(i1.ok)
        assertTrue(i1.messages.toString(), i1.messages.any { it.contains("more than one") })

        val unsorted = cfg().copy(
            segments = listOf(
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.A, 1, 6),
                Segment(GroupId.C, 43, 53)
            )
        )
        val i2 = PaceEngine.integrity(unsorted)
        assertFalse(i2.ok)
        assertTrue(i2.messages.toString(), i2.messages.any { it.contains("not sorted") })
    }

    @Test
    fun integrity_detects_mock_outside_round() {
        val c = cfg().let { it.copy(mockDates = it.mockDates + anchor.plusDays(60)) }
        val i = PaceEngine.integrity(c)
        assertFalse(i.ok)
        assertTrue(i.messages.toString(), i.messages.any { it.contains("outside") })
    }

    @Test
    fun later_round_can_use_the_same_A_B_C_pace_logic() {
        val c = cfg().copy(
            settings = cfg().settings.copy(paceRoundId = 2),
            mockDates = emptyList(),
            segments = emptyList()
        )
        val range = PaceEngine.roundDayRange(c)!!
        assertEquals(54, range.first)
        assertEquals(GroupId.A, PaceEngine.groupOf(c, range.first))
        assertTrue(PaceEngine.integrity(c).messages.toString(), PaceEngine.integrity(c).ok)
        assertTrue(PaceEngine.dayTarget(c, emptyList(), range.first) is DayTarget.Reading)
    }

    @Test
    fun completed_subject_page_counts_override_the_group_fallback_total() {
        val c = cfg().copy(subjects = cfg().subjects.map {
            if (it.group == GroupId.A && it.name == "Endocrine") it.copy(pages = 300) else it
        })
        assertEquals(1255, PaceEngine.effectiveGroupTotal(c, GroupId.A))
        assertEquals(1255, PaceEngine.groupState(c, emptyList(), GroupId.A, 1).total)
    }

    @Test
    fun half_day_mock_adds_half_a_day_to_remaining_pace_capacity() {
        val c = cfg().copy(mockDayExclusions = mapOf(anchor.plusDays(13) to 0.5))
        val b = PaceEngine.groupState(c, emptyList(), GroupId.B, 7)
        assertEquals(25.5, b.effectiveDaysLeft, 1e-9)
        assertEquals(5450.0 / 25.5, b.livePace, 1e-9)
    }

    @Test
    fun unified_mode_uses_one_target_for_all_groups() {
        val c = cfg().copy(settings = cfg().settings.copy(paceMode = PaceMode.UNIFIED))
        val t = PaceEngine.dayTarget(c, emptyList(), 1) as DayTarget.Reading
        assertEquals(8049.0 / 47.0, t.pages, 1e-9)
        assertEquals(47, t.daysLeft)
        assertEquals(8049, t.pagesLeft)
    }

    @Test
    fun integrity_when_pace_round_missing() {
        val c = cfg().let { it.copy(settings = it.settings.copy(paceRoundId = 99)) }
        val i = PaceEngine.integrity(c)
        assertFalse(i.ok)
        assertEquals(DayTarget.Outside, PaceEngine.dayTarget(c, emptyList(), 1))
        assertTrue(PaceEngine.baselineCumulative(c).isEmpty())
        assertEquals(0.0, PaceEngine.aheadBehind(c, emptyList(), 4), 0.0)
    }

    // ---------- targets ----------

    @Test
    fun day1_target_for_A() {
        val c = cfg()
        val t = PaceEngine.dayTarget(c, emptyList(), 1) as DayTarget.Reading
        assertEquals(GroupId.A, t.group)
        assertEquals(1228.0 / 6, t.pages, 0.01)
        assertEquals(204.67, t.pages, 0.01)
        assertEquals(1228, t.pagesLeft)
        assertEquals(6, t.daysLeft)
        assertEquals(t.pages / 12.0, t.perBlock, 1e-9)
    }

    @Test
    fun day5_target_after_sample_log() {
        val c = cfg()
        val t = PaceEngine.dayTarget(c, sampleLog(c), 5) as DayTarget.Reading
        assertEquals(GroupId.A, t.group)
        assertEquals(516, t.pagesLeft)
        assertEquals(2, t.daysLeft)
        assertEquals(258.0, t.pages, 1e-9)
        assertEquals(21.5, t.perBlock, 1e-9)
    }

    @Test
    fun target_is_frozen_at_start_of_day() {
        val c = cfg()
        val log = listOf(day(c, 3, "Pulmonology" to 500))
        val t = PaceEngine.dayTarget(c, log, 3) as DayTarget.Reading
        // Today's pages do not change the frozen target, but they reduce the live balance.
        assertEquals(1228.0 / 4, t.pages, 1e-9)
        assertEquals(728, t.pagesLeft)
    }

    @Test
    fun today_pages_reduce_hero_balance_without_changing_daily_target() {
        val c = cfg()
        val log = sampleLog(c) + day(c, 5, "Rheumatology" to 243)
        val t = PaceEngine.dayTarget(c, log, 5) as DayTarget.Reading
        assertEquals(258.0, t.pages, 1e-9)
        assertEquals(273, t.pagesLeft)
        assertEquals(2, t.daysLeft)
    }

    @Test
    fun missed_days_raise_the_pace() {
        val c = cfg()
        val t = PaceEngine.dayTarget(c, emptyList(), 3) as DayTarget.Reading
        assertEquals(4, t.daysLeft)
        assertEquals(307.0, t.pages, 1e-9)
    }

    @Test
    fun required_pace_per_group_with_baseline() {
        val c = cfg()
        val none = emptyList<DayLog>()
        assertEquals(205.0, PaceEngine.groupState(c, none, GroupId.A, 1).livePace, 0.5)
        val b = PaceEngine.groupState(c, none, GroupId.B, 7)
        assertEquals(218.0, b.livePace, 1e-9) // A reserves all 6 equivalent days in B's schedule.
        assertEquals(25.0, b.effectiveDaysLeft, 1e-9)
        val cState = PaceEngine.groupState(c, none, GroupId.C, 43)
        assertEquals(0.0, cState.livePace, 0.0)
        assertEquals(0.0, cState.effectiveDaysLeft, 0.0)
    }

    @Test
    fun unfinished_A_pages_use_actual_average_study_pace_without_moving_group_days() {
        val c = cfg().copy(
            groups = cfg().groups.map {
                if (it.id == GroupId.A) it.copy(total = 284) else it
            },
            // Keep the original calendar allocation fixed while changing A's page total.
            segments = listOf(
                Segment(GroupId.A, 1, 6),
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.C, 43, 53)
            )
        )
        // 250 A pages were studied over 3 distinct days. Two subjects on day 1
        // still count as one study day when calculating A's actual average pace.
        val log = listOf(
            day(c, 1, "Pulmonology" to 60, "Cardiology" to 40),
            day(c, 3, "Cardiology" to 100),
            day(c, 6, "Rheumatology" to 50)
        )

        val a = PaceEngine.groupState(c, log, GroupId.A, 7)
        assertEquals(34, a.overrunPages)

        val b = PaceEngine.groupState(c, log, GroupId.B, 7)
        assertEquals(34, b.carryoverPages)
        assertEquals(5484, b.pagesLeft)
        assertEquals(31, b.daysLeft)
        val actualAPace = 250.0 / 3.0
        val carryoverDays = 34.0 / actualAPace
        val expectedBPace = 5450.0 / (31.0 - carryoverDays)
        assertEquals(expectedBPace, b.livePace, 1e-9)

        val tomorrow = PaceEngine.dayTarget(c, log, 7) as DayTarget.Reading
        assertEquals(GroupId.B, tomorrow.group)
        assertEquals(34, tomorrow.carryoverPages)
        assertEquals(expectedBPace, tomorrow.pages, 1e-9)

        // The fixed segment boundaries remain unchanged.
        assertEquals(GroupId.A, PaceEngine.groupOf(c, 6))
        assertEquals(GroupId.B, PaceEngine.groupOf(c, 7))
        assertEquals(31, PaceEngine.readingDays(c, GroupId.B).size)
    }

    @Test
    fun mock_days_have_no_target() {
        val c = cfg()
        assertEquals(DayTarget.MockDay(1), PaceEngine.dayTarget(c, emptyList(), 14))
        assertEquals(DayTarget.MockDay(2), PaceEngine.dayTarget(c, emptyList(), 18))
        assertEquals(DayTarget.MockDay(6), PaceEngine.dayTarget(c, emptyList(), 47))
        assertNull(PaceEngine.vsTarget(c, emptyList(), 14))
    }

    @Test
    fun outside_the_round() {
        val c = cfg()
        assertEquals(DayTarget.Outside, PaceEngine.dayTarget(c, emptyList(), 0))
        assertEquals(DayTarget.Outside, PaceEngine.dayTarget(c, emptyList(), 54))
        assertEquals(DayTarget.Outside, PaceEngine.dayTarget(c, emptyList(), -5))
        assertNull(PaceEngine.vsTarget(c, emptyList(), 60))
    }

    @Test
    fun fully_read_group_shows_buffer() {
        val c = cfg()
        val log = listOf(
            day(c, 1, "Pulmonology" to 700),
            day(c, 2, "Cardiology" to 600)
        )
        assertEquals(DayTarget.Buffer(GroupId.A, 4), PaceEngine.dayTarget(c, log, 3))
        val st = PaceEngine.groupState(c, log, GroupId.A, 3)
        assertEquals(1300, st.done)
        assertEquals(0, st.pagesLeft)
        assertEquals(4, st.bufferDays)
        assertEquals(0, st.overrunPages)
        assertEquals(0.0, st.livePace, 0.0)
        // vsTarget on a buffer day is the pages read that day
        val withToday = log + day(c, 3, "Cardiology" to 40)
        assertEquals(40.0, PaceEngine.vsTarget(c, withToday, 3)!!, 1e-9)
    }

    @Test
    fun group_with_no_days_left_and_missing_pages_is_overrun() {
        val c = cfg()
        val log = (1..6).map { day(c, it, "Pulmonology" to 100) }
        val st = PaceEngine.groupState(c, log, GroupId.A, 7)
        assertEquals(600, st.done)
        assertEquals(628, st.pagesLeft)
        assertEquals(0, st.daysLeft)
        assertEquals(628, st.overrunPages)
        assertEquals(0, st.bufferDays)
        assertEquals(0.0, st.livePace, 0.0)
        // B's day 7 is still a normal reading day
        assertTrue(PaceEngine.dayTarget(c, log, 7) is DayTarget.Reading)
    }

    @Test
    fun pages_greater_than_total_do_not_go_negative() {
        val c = cfg()
        val log = listOf(day(c, 1, "Pulmonology" to 5000))
        val st = PaceEngine.groupState(c, log, GroupId.A, 2)
        assertEquals(5000, st.done)
        assertEquals(0, st.pagesLeft)
        assertTrue(PaceEngine.dayTarget(c, log, 2) is DayTarget.Buffer)
    }

    @Test
    fun live_group_balance_includes_today_without_changing_frozen_daily_target() {
        val c = cfg()
        val log = listOf(day(c, 1, "Pulmonology" to 178))

        val frozen = PaceEngine.groupState(c, log, GroupId.A, 1)
        val live = PaceEngine.groupState(c, log, GroupId.A, 1, includeCurrentDay = true)

        assertEquals(0, frozen.done)
        assertEquals(1228, frozen.pagesLeft)
        assertEquals(178, live.done)
        assertEquals(1050, live.pagesLeft)

        val target = PaceEngine.dayTarget(c, log, 1) as DayTarget.Reading
        assertEquals(1228.0 / 6, target.pages, 1e-9)
    }

    @Test
    fun reading_ahead_in_B_lowers_B_pace_but_moves_no_days() {
        val c = cfg()
        val before = PaceEngine.groupState(c, emptyList(), GroupId.B, 7)
        val log = listOf(day(c, 1, "Nephrology" to 300))
        val after = PaceEngine.groupState(c, log, GroupId.B, 7)
        assertTrue(after.livePace < before.livePace)
        assertEquals(6378, after.pagesLeft)
        assertEquals(1228, after.carryoverPages)
        assertEquals(31, after.daysLeft)
        assertEquals(206.0, after.livePace, 1e-9)
        assertEquals(25.0, after.effectiveDaysLeft, 1e-9)
        // A's day 1 target is unchanged and the days did not move
        val t = PaceEngine.dayTarget(c, log, 1) as DayTarget.Reading
        assertEquals(1228.0 / 6, t.pages, 1e-9)
        assertEquals(GroupId.A, PaceEngine.groupOf(c, 1))
        assertEquals(31, PaceEngine.readingDays(c, GroupId.B).size)
        assertEquals(6, PaceEngine.readingDays(c, GroupId.A).size)
    }

    @Test
    fun unknown_subject_counts_in_B_and_aliases_resolve() {
        val c = cfg()
        val log = listOf(
            day(c, 1, "Mystery book" to 100, "pulmo" to 50, "CARDIOLOGY" to 10)
        )
        assertEquals(GroupId.B, PaceEngine.groupOfSubject(c, "Mystery book"))
        assertEquals(GroupId.A, PaceEngine.groupOfSubject(c, "PULMO"))
        assertEquals(60, PaceEngine.groupState(c, log, GroupId.A, 2).done)
        assertEquals(100, PaceEngine.groupState(c, log, GroupId.B, 7).done)
        assertEquals(0, PaceEngine.groupState(c, log, GroupId.C, 43).done)
    }

    @Test
    fun vsTarget_on_reading_day() {
        val c = cfg()
        val log = sampleLog(c)
        assertEquals(178 - 1228.0 / 6, PaceEngine.vsTarget(c, log, 1)!!, 1e-9)
        assertEquals(-26.67, PaceEngine.vsTarget(c, log, 1)!!, 0.01)
    }

    @Test
    fun pagesOnDay_sums_all_groups() {
        val c = cfg()
        val log = sampleLog(c)
        assertEquals(178, PaceEngine.pagesOnDay(log, c, 2))
        assertEquals(0, PaceEngine.pagesOnDay(log, c, 5))
    }

    // ---------- baseline and ahead / behind ----------

    @Test
    fun baseline_cumulative() {
        val c = cfg()
        val base = PaceEngine.baselineCumulative(c)
        assertEquals(53, base.size)
        assertEquals(1228.0 / 6, base[0], 1e-9)
        assertEquals(818.67, base[3], 0.01)
        assertEquals(1228.0, base[5], 1e-9)
        // a mock day adds nothing
        assertEquals(base[12], base[13], 1e-9)
        assertEquals(8049.0, base[52], 1e-6)
    }

    @Test
    fun studied_cumulative_and_ahead_behind() {
        val c = cfg()
        val log = sampleLog(c)
        val studied = PaceEngine.studiedCumulative(c, log)
        assertEquals(53, studied.size)
        assertEquals(712.0, studied[3], 1e-9)
        assertEquals(712.0, studied[52], 1e-9)
        assertEquals(-106.67, PaceEngine.aheadBehind(c, log, 4), 0.01)
    }

    @Test
    fun studied_cumulative_is_scoped_to_the_selected_round() {
        val base = cfg()
        val roundTwo = base.rounds.first { it.id == 2 }
        val c = base.copy(settings = base.settings.copy(paceRoundId = 2))
        val previous = DayLog(roundTwo.start.minusDays(1), listOf(Entry("Pulmonology", 900)), null, null, null, "")
        val current = DayLog(roundTwo.start, listOf(Entry("Pulmonology", 120)), null, null, null, "")
        val studied = PaceEngine.studiedCumulative(c, listOf(previous, current))
        val firstDay = c.dayOf(roundTwo.start)
        assertEquals(0.0, studied[firstDay - 2], 0.0)
        assertEquals(120.0, studied[firstDay - 1], 0.0)
        assertEquals(120.0, studied.last(), 0.0)
        assertEquals(120.0 - PaceEngine.baselineCumulative(c)[firstDay - 1],
            PaceEngine.aheadBehind(c, listOf(previous, current), firstDay), 1e-6)
    }

    @Test
    fun ahead_behind_edge_cases() {
        val c = cfg()
        assertEquals(0.0, PaceEngine.aheadBehind(c, emptyList(), 0), 0.0)
        assertEquals(-8049.0, PaceEngine.aheadBehind(c, emptyList(), 500), 1e-6)
        assertEquals(-1228.0 / 6, PaceEngine.aheadBehind(c, emptyList(), 1), 1e-9)
    }

    // ---------- degenerate input ----------

    @Test
    fun zero_reading_days_does_not_divide_by_zero() {
        val allA = (1..6).map { anchor.plusDays((it - 1).toLong()) }
        val c = cfg().let { it.copy(mockDates = it.mockDates + allA) }
        assertTrue(PaceEngine.readingDays(c, GroupId.A).isEmpty())
        val st = PaceEngine.groupState(c, emptyList(), GroupId.A, 1)
        assertEquals(0, st.daysLeft)
        assertEquals(1228, st.overrunPages)
        assertEquals(0.0, st.livePace, 0.0)
        assertEquals(DayTarget.MockDay(1), PaceEngine.dayTarget(c, emptyList(), 1))
        val base = PaceEngine.baselineCumulative(c)
        assertEquals(5450.0 + 1371.0, base.last(), 1e-6)
        val i = PaceEngine.integrity(c)
        assertFalse(i.ok)
        assertTrue(i.messages.toString(), i.messages.any { it.contains("Group A") })
    }

    @Test
    fun empty_groups_and_no_config_do_not_crash() {
        val c = cfg().copy(groups = emptyList())
        assertTrue(PaceEngine.buildSegments(c).isEmpty())
        val st = PaceEngine.groupState(c, emptyList(), GroupId.A, 1)
        assertEquals(0, st.total)
        assertEquals(0, st.pagesLeft)
    }

    @Test
    fun logs_before_round_start_and_far_in_future_are_ignored_for_the_round() {
        val c = cfg()
        val log = listOf(
            DayLog(anchor.minusDays(5), listOf(Entry("Pulmonology", 99)), null, null, null, ""),
            DayLog(anchor.plusDays(200), listOf(Entry("Pulmonology", 77)), null, null, null, "")
        )
        assertEquals(0, PaceEngine.groupState(c, log, GroupId.A, 2).done)
        assertEquals(0.0, PaceEngine.studiedCumulative(c, log).last(), 0.0)
    }


    @Test
    fun dashboard_live_stats_use_latest_saved_today_log_but_today_target_stays_frozen() {
        val c = cfg()
        val today = 7 // First scheduled Group B day.
        val before = PaceEngine.groupState(c, emptyList(), GroupId.B, today, includeCurrentDay = true)
        val log = listOf(day(c, today, "Nephrology" to 100))
        val after = PaceEngine.groupState(c, log, GroupId.B, today, includeCurrentDay = true)

        assertEquals(0, before.done)
        assertEquals(100, after.done)
        // B's balance also includes any A carryover, so assert the saved-log delta.
        assertEquals(100, before.pagesLeft - after.pagesLeft)
        assertTrue(after.livePace < before.livePace)

        val frozenBefore = PaceEngine.dayTarget(c, emptyList(), today) as DayTarget.Reading
        val frozenAfter = PaceEngine.dayTarget(c, log, today) as DayTarget.Reading
        assertEquals(frozenBefore.pages, frozenAfter.pages, 1e-9)

        val tomorrowBefore = PaceEngine.dayTarget(c, emptyList(), today + 1) as DayTarget.Reading
        val tomorrowAfter = PaceEngine.dayTarget(c, log, today + 1) as DayTarget.Reading
        assertTrue("A saved 100-page log must lower tomorrow's required target",
            tomorrowAfter.pages < tomorrowBefore.pages)
    }

    @Test
    fun dashboard_reclassifies_existing_logs_when_a_book_group_is_changed() {
        val original = cfg()
        val log = listOf(day(original, 7, "Nephrology" to 120))
        val reassigned = original.copy(
            subjects = original.subjects.map {
                if (it.name == "Nephrology") it.copy(group = GroupId.C) else it
            },
            // Keep the already-confirmed calendar boundaries fixed for this assertion.
            segments = listOf(
                Segment(GroupId.A, 1, 6),
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.C, 43, 53)
            )
        )

        val beforeB = PaceEngine.groupState(original, log, GroupId.B, 7, includeCurrentDay = true)
        val afterB = PaceEngine.groupState(reassigned, log, GroupId.B, 7, includeCurrentDay = true)
        val afterC = PaceEngine.groupState(reassigned, log, GroupId.C, 7, includeCurrentDay = true)

        assertEquals(120, beforeB.done)
        assertEquals(0, afterB.done)
        assertEquals(120, afterC.done)
    }

    @Test
    fun dashboard_uses_latest_confirmed_book_page_counts_for_group_totals() {
        val original = cfg()
        val updated = original.copy(
            subjects = original.subjects.map {
                if (it.name == "Endocrine") it.copy(pages = 300) else it
            }
        )

        assertEquals(1228, PaceEngine.effectiveGroupTotal(original, GroupId.A))
        assertEquals(1255, PaceEngine.effectiveGroupTotal(updated, GroupId.A))
        assertEquals(1255,
            PaceEngine.groupState(updated, emptyList(), GroupId.A, 1).total)
    }


    @Test
    fun studied_cumulative_ignores_day_zero_when_round_starts_before_anchor() {
        val base = cfg()
        val c = base.copy(
            rounds = base.rounds.map {
                if (it.id == 1) it.copy(start = anchor.minusDays(2)) else it
            },
            segments = emptyList()
        )
        val log = listOf(
            DayLog(anchor.minusDays(1), listOf(Entry("Pulmonology", 40)), null, null, null, "")
        )

        val cumulative = PaceEngine.studiedCumulative(c, log)
        assertEquals(PaceEngine.roundDayRange(c)!!.last, cumulative.size)
        assertEquals(0.0, cumulative.first(), 0.0)
    }

    @Test
    fun baseline_cumulative_weights_half_excluded_mock_day_as_half_reading_day() {
        val c = cfg().copy(
            segments = listOf(
                Segment(GroupId.A, 1, 6),
                Segment(GroupId.B, 7, 42),
                Segment(GroupId.C, 43, 53)
            ),
            mockDayExclusions = mapOf(anchor.plusDays(13) to 0.5)
        )

        val baseline = PaceEngine.baselineCumulative(c)
        val expectedDay14 = 5450.0 * 0.5 / 31.5 // 36 B days less 4 full mocks and half a mock.

        assertEquals(expectedDay14, baseline[13] - baseline[12], 1e-9)
    }

    @Test
    fun unmatched_subjects_reports_unknown_names_once_without_changing_group_fallback() {
        val c = cfg()
        val log = listOf(day(c, 1,
            "Mystery book" to 10,
            " mystery BOOK " to 5,
            "pulmo" to 3
        ))

        assertEquals(listOf("Mystery book"), PaceEngine.unmatchedSubjects(c, log))
        assertEquals(GroupId.B, PaceEngine.groupOfSubject(c, "Mystery book"))
    }
}
