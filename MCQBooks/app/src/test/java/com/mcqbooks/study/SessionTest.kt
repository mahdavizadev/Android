package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.session.Parity
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.StarHistoryFilter
import com.mcqbooks.study.data.session.StarHistorySort
import com.mcqbooks.study.data.session.buildSession
import com.mcqbooks.study.data.session.chapterStats
import com.mcqbooks.study.data.session.clearedStars
import com.mcqbooks.study.data.session.decodeIds
import com.mcqbooks.study.data.session.encodeIds
import com.mcqbooks.study.data.session.matchingQuestions
import com.mcqbooks.study.data.session.newRound
import com.mcqbooks.study.data.session.resumeIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {

    private fun question(chapter: Int, number: Int, starred: Boolean = false, seen: Boolean = false) =
        QuestionEntity(
            bookId = 1,
            questionId = "c${chapter}q$number",
            chapter = chapter,
            number = number,
            position = chapter * 100 + number,
            imagePath = null,
            answerLabel = null,
            answerImagePath = null,
            flagsJson = "[]",
            starred = starred,
            seen = seen,
        )

    // Chapter 1 has three questions, so a global index would get the parity of chapter 2 wrong.
    private val book = listOf(
        question(1, 1, starred = true),
        question(1, 2, seen = true),
        question(1, 3, starred = true, seen = true),
        question(2, 1),
        question(2, 2, starred = true),
        question(2, 3, seen = true),
        question(2, 4, starred = true, seen = true),
        question(3, 1, starred = true, seen = true),
        question(3, 2),
    )

    private fun ids(options: SessionOptions) = matchingQuestions(book, options).map { it.questionId }

    @Test
    fun everyFilterCombinationIsAndCombined() {
        val selections = listOf(emptySet(), setOf(2), setOf(1, 3))
        for (chapters in selections) {
            for (parity in Parity.entries) {
                for (starredOnly in listOf(false, true)) {
                    for (unseenOnly in listOf(false, true)) {
                        val options = SessionOptions(chapters = chapters, parity = parity, starredOnly = starredOnly, unseenOnly = unseenOnly)
                        val expected = book
                            .filter { chapters.isEmpty() || it.chapter in chapters }
                            .filter { parity != Parity.ODD || it.number in listOf(1, 3) }
                            .filter { parity != Parity.EVEN || it.number in listOf(2, 4) }
                            .filter { !starredOnly || it.starred }
                            .filter { !unseenOnly || !it.seen }
                            .map { it.questionId }

                        assertEquals(options.toString(), expected, ids(options))
                    }
                }
            }
        }
    }

    @Test
    fun parityUsesTheNumberInsideTheChapter() {
        assertEquals(
            listOf("c1q1", "c1q3", "c2q1", "c2q3", "c3q1"),
            ids(SessionOptions(parity = Parity.ODD)),
        )
        assertEquals(listOf("c1q2", "c2q2", "c2q4", "c3q2"), ids(SessionOptions(parity = Parity.EVEN)))
    }

    @Test
    fun combinedExamples() {
        assertEquals(
            listOf("c1q1", "c1q3", "c3q1"),
            ids(SessionOptions(setOf(1, 3), Parity.ODD, starredOnly = true)),
        )
        assertEquals(listOf("c2q2", "c3q2"), ids(SessionOptions(parity = Parity.EVEN, unseenOnly = true)))
        assertEquals(
            emptyList<String>(),
            ids(SessionOptions(setOf(3), Parity.EVEN, starredOnly = true)),
        )
    }

    @Test
    fun newRoundResetsSeenButKeepsStars() {
        val changed = newRound(book, emptySet()).associateBy { it.questionId }
        val after = book.map { changed[it.questionId] ?: it }

        assertEquals(0, after.count { it.seen })
        assertEquals(book.map { it.starred }, after.map { it.starred })
    }

    @Test
    fun newRoundForOneChapterLeavesTheOthers() {
        val changed = newRound(book, setOf(2))

        assertEquals(listOf("c2q3", "c2q4"), changed.map { it.questionId })
        assertEquals(listOf(false, true), changed.map { it.starred })
    }

    @Test
    fun clearStarsKeepsSeen() {
        val changed = clearedStars(book, emptySet()).associateBy { it.questionId }
        val after = book.map { changed[it.questionId] ?: it }

        assertEquals(0, after.count { it.starred })
        assertEquals(book.map { it.seen }, after.map { it.seen })
    }

    @Test
    fun clearStarsForOneChapterLeavesTheOthers() {
        val changed = clearedStars(book, setOf(2))

        assertEquals(listOf("c2q2", "c2q4"), changed.map { it.questionId })
        assertEquals(listOf(false, true), changed.map { it.seen })
        assertTrue(changed.none { it.starred })
    }

    @Test
    fun shuffleIsRepeatableForASeed() {
        val options = SessionOptions(shuffled = true)
        val first = buildSession(book, options, seed = 42)

        assertEquals(first, buildSession(book, options, seed = 42))
        assertEquals(ids(options).sorted(), first.sorted())
        assertTrue((1L..20L).any { buildSession(book, options, it) != first })
    }

    @Test
    fun resumeFindsTheLastQuestion() {
        val list = listOf("a", "b", "c")

        assertEquals(2, resumeIndex(list, "c", 0))
        assertEquals(1, resumeIndex(list, "gone", 1))
        assertEquals(2, resumeIndex(list, null, 99))
        assertEquals(0, resumeIndex(emptyList(), null, 5))
    }

    @Test
    fun optionsSurviveTheirKey() {
        val options = SessionOptions(setOf(3, 1), Parity.EVEN, starredOnly = true, shuffled = true, roundNumber = 3, starHistoryFilter = StarHistoryFilter.STARRED_IN_ROUND, starHistoryRound = 2, starHistorySort = StarHistorySort.STAR_COUNT_DESC)

        assertEquals(options, SessionOptions.fromKey(options.key()))
        assertEquals(SessionOptions(), SessionOptions.fromKey(SessionOptions().key()))
    }

    @Test
    fun idsSurviveStorage() {
        val list = listOf("ch01_q001", "با فاصله, \"x\"")

        assertEquals(list, decodeIds(encodeIds(list)))
        assertEquals(emptyList<String>(), decodeIds(""))
    }

    @Test
    fun countsPerChapter() {
        val stats = chapterStats(book)

        assertEquals(listOf(1, 2, 3), stats.map { it.chapter })
        assertEquals(listOf(3, 4, 2), stats.map { it.total })
        assertEquals(listOf(2, 2, 1), stats.map { it.starred })
        assertEquals(listOf(2, 2, 1), stats.map { it.seen })
    }
}
