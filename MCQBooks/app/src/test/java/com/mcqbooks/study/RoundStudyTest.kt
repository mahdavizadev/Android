package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.session.StarHistoryFilter
import com.mcqbooks.study.data.session.StarHistorySort
import com.mcqbooks.study.data.session.filterAndSortByStarHistory
import com.mcqbooks.study.data.session.isStarredInRound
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

    @Test fun starEventQueriesDistinguishRemovedAndEverStars() {
        val history = listOf(1 to true, 2 to true, 3 to false)
        assertTrue(isStarredInRound(history, 2))
        assertFalse(isStarredInRound(history, 3))
        assertTrue(starredThroughButNotAfter(history, 2))
        assertFalse(starredThroughButNotAfter(history, 1))
    }
}
