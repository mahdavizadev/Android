package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.db.FactHardEntity
import com.mcqbooks.study.data.db.FactsChapterStateEntity
import org.junit.Assert.*
import org.junit.Test

class FactsReaderRulesTest {
    private fun fact(id: String = "f1", book: String = "Book", chapter: Int = 2) = FactEntity(
        id, book, "Topic", 10, "Text", 2, "other", "", "", "", "", false, false,
        null, null, "{}", false, 1L, 1L, chapter, "ILD"
    )

    @Test fun markInLatestCountingRoundIsHardNow() {
        val f = fact()
        val marks = listOf(FactHardEntity(f.id, 2, 20L), FactHardEntity(f.id, 3, 30L))
        val done = listOf(FactsChapterStateEntity(2, f.book, f.chapter, true, 25L))
        assertTrue(isFactHardNow(f, marks, done))
        assertFalse(wasFactHard(f, marks, done))
    }

    @Test fun laterChapterDoneMakesEarlierMarkNoLongerHard() {
        val f = fact()
        val marks = listOf(FactHardEntity(f.id, 2, 20L))
        val done = listOf(FactsChapterStateEntity(3, f.book, f.chapter, true, 30L))
        assertFalse(isFactHardNow(f, marks, done))
        assertTrue(wasFactHard(f, marks, done))
    }

    @Test fun chapterDoneDoesNotAffectAnotherBookOrChapter() {
        val f = fact()
        val marks = listOf(FactHardEntity(f.id, 2, 20L))
        val done = listOf(
            FactsChapterStateEntity(4, "Other book", f.chapter, true, 40L),
            FactsChapterStateEntity(4, f.book, 9, true, 40L)
        )
        assertTrue(isFactHardNow(f, marks, done))
        assertFalse(wasFactHard(f, marks, done))
    }

    @Test fun unmarkingInSameRoundRemovesThatRoundMark() {
        val f = fact()
        assertFalse(isFactHardNow(f, emptyList(), emptyList()))
        assertFalse(wasFactHard(f, emptyList(), emptyList()))
    }
    @Test fun selectedRoundDoesNotShowMarksFromFutureRounds() {
        val f = fact()
        val marks = listOf(FactHardEntity(f.id, 4, 40L))
        assertFalse(isFactHardNow(f, marks, emptyList(), throughRound = 2))
        assertFalse(wasFactHard(f, marks, emptyList(), throughRound = 2))
        assertTrue(isFactHardNow(f, marks, emptyList(), throughRound = 4))
    }

    @Test fun legacyTopicDoneExpandsToAllMatchingChapters() {
        val state = com.mcqbooks.study.data.db.FactsTopicStateEntity(2, "Book", "Renamed topic", true, 50L, 0)
        val rows = listOf(fact("a", "Book", 1).copy(topic = "Renamed topic"), fact("b", "Book", 2).copy(topic = "Renamed topic"), fact("c", "Other", 3).copy(topic = "Renamed topic"))
        val migrated = legacyDoneChapterStates(listOf(state), rows)
        assertEquals(setOf(1, 2), migrated.map { it.chapter }.toSet())
        assertTrue(migrated.all { it.roundNumber == 2 && it.book == "Book" && it.done })
    }

}