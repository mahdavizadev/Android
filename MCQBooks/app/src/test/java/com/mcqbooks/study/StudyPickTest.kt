package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.StudyPick
import com.mcqbooks.study.data.session.answeredCount
import com.mcqbooks.study.data.session.coverageOf
import com.mcqbooks.study.data.session.randomQuestions
import com.mcqbooks.study.data.session.sessionIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPickTest {
    private fun q(number: Int, chapter: Int = 1, count: Int = 0, starred: Boolean = false) =
        QuestionEntity(1, "c${chapter}q$number", chapter, number, chapter * 1000 + number,
            null, null, null, "[]", starred = starred, seen = count > 0, seenCount = count)

    private fun ids(rows: List<QuestionEntity>, options: SessionOptions, done: Set<String> = emptySet(), seed: Long = 1) =
        sessionIds(rows, emptyList(), done, options, seed)

    @Test fun tenNonStarredOneInThreePicksFour() {
        val rows = (1..10).map { q(it) } + q(11, starred = true)
        val picked = ids(rows, SessionOptions(pick = StudyPick.RANDOM, divisor = 3))
        assertEquals(4, picked.size)
        assertTrue("c1q11" !in picked)
    }

    @Test fun randomRoundsUpInEveryChapter() {
        val rows = (1..5).map { q(it) } + (1..3).map { q(it, chapter = 2) }
        val picked = randomQuestions(rows, emptySet(), 2, java.util.Random(7))
        assertEquals(3, picked.count { it.chapter == 1 })
        assertEquals(2, picked.count { it.chapter == 2 })
    }

    @Test fun twoOneInFourPicksInARowShareNothing() {
        for (seed in 1L..50L) {
            var rows = (1..8).map { q(it, count = 1) }
            val options = SessionOptions(pick = StudyPick.RANDOM, divisor = 4)
            val first = ids(rows, options, seed = seed)
            rows = rows.map { if (it.questionId in first) it.copy(seenCount = it.seenCount + 1) else it }
            val second = ids(rows, options, seed = seed)
            assertEquals(2, first.size)
            assertEquals(2, second.size)
            assertTrue(first.intersect(second.toSet()).isEmpty())
        }
    }

    @Test fun noQuestionGetsAnotherTurnWhileOneHasHadFewer() {
        var rows = (1..11).map { q(it) }
        repeat(30) { turn ->
            val picked = ids(rows, SessionOptions(pick = StudyPick.RANDOM, divisor = 3), seed = turn.toLong())
            rows = rows.map { if (it.questionId in picked) it.copy(seen = true, seenCount = it.seenCount + 1) else it }
            assertTrue(rows.maxOf { it.answeredCount } - rows.minOf { it.answeredCount } <= 1)
        }
    }

    @Test fun notSeenAndRandomIgnoreWhatIsDoneThisRound() {
        val rows = listOf(q(1), q(2, count = 3))
        val done = setOf("c1q1", "c1q2")
        assertEquals(listOf("c1q1"), ids(rows, SessionOptions(pick = StudyPick.NOT_SEEN), done))
        assertEquals(listOf("c1q1"), ids(rows, SessionOptions(pick = StudyPick.RANDOM, divisor = 2), done))
    }

    @Test fun starredOffersTheRestAndThenAllAgain() {
        val rows = listOf(q(1, starred = true), q(2, starred = true), q(3))
        val options = SessionOptions(pick = StudyPick.STARRED)
        assertEquals(listOf("c1q2"), ids(rows, options, setOf("c1q1")))
        assertEquals(listOf("c1q1", "c1q2"), ids(rows, options, setOf("c1q1", "c1q2")))
        // A new round has nothing done, so every starred question is offered and counts stay.
        assertEquals(listOf("c1q1", "c1q2"), ids(rows, options, emptySet()))
    }

    @Test fun filtersCanIncludeWhatIsDoneThisRound() {
        val rows = listOf(q(1), q(2))
        assertEquals(listOf("c1q2"), ids(rows, SessionOptions(), setOf("c1q1")))
        assertEquals(listOf("c1q1", "c1q2"), ids(rows, SessionOptions(skipDone = false), setOf("c1q1")))
    }

    @Test fun newChoicesSurviveTheSessionKeyAndOldKeysAreUnchanged() {
        val random = SessionOptions(chapters = setOf(2), pick = StudyPick.RANDOM, divisor = 3, shuffled = true)
        assertEquals(random, SessionOptions.fromKey(random.key()))
        val starred = SessionOptions(pick = StudyPick.STARRED, divisor = 2)
        assertEquals(starred, SessionOptions.fromKey(starred.key()))
        val old = "c=1;p=ALL;n=1;o=0;s=0;u=0;r=0;d=2;hf=ALL;hr=1;hs=BOOK_ORDER"
        assertEquals(old, SessionOptions.fromKey(old).key())
    }

    @Test fun coverageCountsEachGroup() {
        val rows = listOf(q(1), q(2, count = 1), q(3, count = 2), q(4, count = 5), q(5, starred = true), q(6, count = 1, starred = true))
        val coverage = coverageOf(rows, emptySet(), setOf("c1q6"))
        assertEquals(2, coverage.neverSeen)
        assertEquals(2, coverage.starred)
        assertEquals(1, coverage.starredDone)
        assertEquals(listOf(1, 1, 1, 1), coverage.nonStarredByCount)
    }
}
