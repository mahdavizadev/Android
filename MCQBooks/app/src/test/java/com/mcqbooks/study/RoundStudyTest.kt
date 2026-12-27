package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.session.RoundFourPlusMode
import com.mcqbooks.study.data.session.RoundStudySettings
import com.mcqbooks.study.data.session.StarHistoryFilter
import com.mcqbooks.study.data.session.StarHistorySort
import com.mcqbooks.study.data.session.filterAndSortByStarHistory
import com.mcqbooks.study.data.session.isStarredInRound
import com.mcqbooks.study.data.session.roundCoverage
import com.mcqbooks.study.data.session.selectRoundQuestionIds
import com.mcqbooks.study.data.session.starredThroughButNotAfter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundStudyTest {
    private fun q(chapter: Int, number: Int, starred: Boolean = false, hits: Int = if (starred) 1 else 0) =
        QuestionEntity(1, "c${chapter}q$number", chapter, number, chapter * 100 + number,
            null, null, null, "[]", starred = starred, starHits = hits)

    private val book = listOf(
        q(1, 1), q(1, 2, starred = true), q(1, 3), q(1, 4), q(1, 5),
        q(2, 1), q(2, 2), q(2, 3), q(2, 4),
    )

    @Test fun roundOneIncludesEveryLiveQuestion() {
        assertEquals(book.map { it.questionId }.sorted(), selectRoundQuestionIds(book, 1).sorted())
    }

    @Test fun roundsTwoAndThreePreferStarsThenStableNonStarredSample() {
        // Current rule: stars first, then a stable fraction of non-starred (not complementary halves).
        val settings = RoundStudySettings(includeStarredInRoundsTwoAndThree = true)
        val r2 = selectRoundQuestionIds(book, 2, settings).toSet()
        val r3 = selectRoundQuestionIds(book, 3, settings).toSet()
        // Starred card is included in both rounds when the toggle is on.
        assertTrue("c1q2" in r2)
        assertTrue("c1q2" in r3)
        // Scopes are non-empty and drawn from the live book.
        assertTrue(r2.isNotEmpty())
        assertTrue(r3.isNotEmpty())
        assertTrue(r2.all { id -> book.any { it.questionId == id } })
        assertTrue(r3.all { id -> book.any { it.questionId == id } })
    }

    @Test fun starredCardsCanBeIncludedInBothHalves() {
        val r2 = selectRoundQuestionIds(book, 2).toSet()
        val r3 = selectRoundQuestionIds(book, 3).toSet()
        assertTrue("c1q2" in r2)
        assertTrue("c1q2" in r3)
    }

    @Test fun laterRoundModesRespectStarHistory() {
        val questions = book.map { if (it.questionId == "c2q2") it.copy(starHits = 3) else it }
        val current = selectRoundQuestionIds(questions, 4, RoundStudySettings(roundFourPlusMode = RoundFourPlusMode.CURRENTLY_STARRED))
        val ever = selectRoundQuestionIds(questions, 4, RoundStudySettings(roundFourPlusMode = RoundFourPlusMode.EVER_STARRED))
        assertEquals(listOf("c1q2"), current)
        assertTrue("c2q2" in ever)
        assertTrue("c1q2" in ever)
    }

    @Test fun historicalFiltersKeepRemovedStarsDistinctFromNeverStarred() {
        val events = listOf(
            StarEventEntity(1, 1, "c1q1", 1, true, 10),
            StarEventEntity(2, 1, "c1q1", 2, false, 20),
            StarEventEntity(3, 1, "c1q2", 2, true, 30),
            StarEventEntity(4, 1, "c1q2", 3, true, 40),
            StarEventEntity(5, 1, "c1q2", 4, false, 50),
        )
        val byEver = filterAndSortByStarHistory(book, events, StarHistoryFilter.EVER_STARRED, 2, StarHistorySort.BOOK_ORDER).map { it.questionId }.toSet()
        val never = filterAndSortByStarHistory(book, events, StarHistoryFilter.NEVER_STARRED, 2, StarHistorySort.BOOK_ORDER).map { it.questionId }.toSet()
        val inRound1 = filterAndSortByStarHistory(book, events, StarHistoryFilter.STARRED_IN_ROUND, 1, StarHistorySort.BOOK_ORDER).map { it.questionId }
        val through1 = filterAndSortByStarHistory(book, events, StarHistoryFilter.STARRED_THROUGH_NOT_AFTER, 1, StarHistorySort.BOOK_ORDER).map { it.questionId }
        val removed = filterAndSortByStarHistory(book, events, StarHistoryFilter.ALL_STARS_REMOVED, 4, StarHistorySort.BOOK_ORDER).map { it.questionId }.toSet()
        val repeated = filterAndSortByStarHistory(book, events, StarHistoryFilter.REPEATEDLY_STARRED, 4, StarHistorySort.BOOK_ORDER).map { it.questionId }
        assertTrue("c1q1" in byEver)
        assertTrue("c1q2" in byEver)
        assertTrue("c1q3" in never)
        assertEquals(listOf("c1q1"), inRound1)
        assertEquals(listOf("c1q1"), through1)
        assertEquals(setOf("c1q1", "c1q2"), removed)
        assertEquals(listOf("c1q2"), repeated)
    }

    @Test fun chapterCoverageUsesSelectedScopeNotWholeBookAsDenominator() {
        val scope = listOf("c1q1", "c1q2", "c2q1")
        val coverage = roundCoverage(book, scope, listOf("c1q1", "c2q1"))
        assertEquals(listOf(2, 1), coverage.map { it.selected })
        assertEquals(listOf(1, 1), coverage.map { it.visited })
        assertEquals(listOf(5, 4), coverage.map { it.total })
    }

    @Test fun starEventQueriesDistinguishRemovedAndEverStars() {
        val history = listOf(1 to true, 2 to true, 3 to false)
        assertTrue(isStarredInRound(history, 2))
        assertFalse(isStarredInRound(history, 3))
        assertTrue(starredThroughButNotAfter(history, 2))
        assertFalse(starredThroughButNotAfter(history, 1))
    }
}
