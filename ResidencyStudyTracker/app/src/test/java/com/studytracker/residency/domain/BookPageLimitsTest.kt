package com.studytracker.residency.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookPageLimitsTest {
    private val date = LocalDate.of(2026, 12, 1)
    private fun config(pages: Int? = 300): PlanConfig = PlanConfig(
        settings = Settings(anchor = date, exam = date.plusDays(30)),
        groups = listOf(
            GroupCfg(GroupId.A, 300, 100),
            GroupCfg(GroupId.B, 0, 100),
            GroupCfg(GroupId.C, 0, 100)
        ),
        rounds = listOf(Round(1, "Round 1", date, date.plusDays(30))),
        mockDates = emptyList(),
        segments = emptyList(),
        subjects = listOf(Subject("Cardiology", GroupId.A, pages)),
        exams = emptyList(),
        aliases = mapOf("cardio" to "Cardiology")
    )
    private fun day(offset: Long, vararg entries: Entry) =
        DayLog(date.plusDays(offset), entries.toList(), null, null, null, "")

    @Test fun logsAcrossDifferentDaysCannotExceedConfiguredTotal() {
        val c = config()
        val old = listOf(day(0, Entry("Cardiology", 180)))
        val next = old + day(1, Entry("Cardiology", 121))
        val violations = BookPageLimits.findNewViolations(c, old, c, next)
        assertEquals(1, violations.size)
        assertEquals(301, violations.single().loggedPages)
        assertEquals(300, violations.single().pageLimit)
    }

    @Test fun aliasesAndDuplicateRowsAreCountedAsTheSameBook() {
        val c = config()
        val log = listOf(day(0, Entry("Cardiology", 150), Entry("cardio", 151)))
        val violations = BookPageLimits.findNewViolations(c, emptyList(), c, log)
        assertEquals("Cardiology", violations.single().subject)
        assertEquals(301, violations.single().loggedPages)
    }

    @Test fun editingADayReplacesItsOldPagesInsteadOfDoubleCountingThem() {
        val c = config()
        val previous = listOf(day(0, Entry("Cardiology", 250)), day(1, Entry("Cardiology", 50)))
        val edited = listOf(day(0, Entry("Cardiology", 200)), day(1, Entry("Cardiology", 50)))
        assertTrue(BookPageLimits.findNewViolations(c, previous, c, edited).isEmpty())
    }

    @Test fun reducingAnAlreadyOverLimitHistoryIsAllowedButIncreasingItIsNot() {
        val c = config()
        val previous = listOf(day(0, Entry("Cardiology", 320)))
        val reduced = listOf(day(0, Entry("Cardiology", 310)))
        val increased = listOf(day(0, Entry("Cardiology", 321)))
        assertTrue(BookPageLimits.findNewViolations(c, previous, c, reduced).isEmpty())
        assertEquals(1, BookPageLimits.findNewViolations(c, previous, c, increased).size)
    }

    @Test fun loweringConfiguredTotalBelowAlreadyLoggedPagesIsRejected() {
        val previousConfig = config(350)
        val nextConfig = config(300)
        val log = listOf(day(0, Entry("Cardiology", 320)))
        assertEquals(1, BookPageLimits.findNewViolations(previousConfig, log, nextConfig, log).size)
    }

    @Test fun booksWithoutConfiguredPageCountsHaveNoCeiling() {
        val c = config(null)
        val log = listOf(day(0, Entry("Cardiology", 1000)))
        assertTrue(BookPageLimits.findNewViolations(c, emptyList(), c, log).isEmpty())
    }

    @Test fun pageTotalsCanExcludeTheDateBeingEdited() {
        val c = config()
        val log = listOf(day(0, Entry("Cardiology", 250)), day(1, Entry("cardio", 40)))
        assertEquals(250, BookPageLimits.pagesLogged(c, log, "Cardiology", date.plusDays(1)))
    }
    @Test fun eachRoundHasItsOwnPageLimit() {
        val first = config()
        val twoRounds = first.copy(
            settings = first.settings.copy(exam = date.plusDays(60)),
            rounds = listOf(
                Round(1, "Round 1", date, date.plusDays(30)),
                Round(2, "Round 2", date.plusDays(31), date.plusDays(60))
            )
        )
        val log = listOf(day(0, Entry("Cardiology", 280)), day(31, Entry("Cardiology", 280)))
        assertTrue(BookPageLimits.findNewViolations(twoRounds, emptyList(), twoRounds, log).isEmpty())
        val over = log + day(32, Entry("Cardiology", 25))
        assertEquals(1, BookPageLimits.findNewViolations(twoRounds, log, twoRounds, over).size)
    }
}
