package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.SessionStateEntity
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.encodeIds
import com.mcqbooks.study.data.session.resumePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResumePointTest {
    private val questions = (1..4).map {
        QuestionEntity(1, "q$it", 3, it, it, null, null, null, "[]")
    }
    private val key = SessionOptions(roundNumber = 1).key()

    private fun state(at: String, answered: List<String> = emptyList()) = SessionStateEntity(
        bookId = 1, mode = key, shuffled = false, seed = 0, index = 0, questionId = at,
        chapters = "", updatedAt = 1, questionIds = encodeIds(questions.map { it.questionId }),
        answeredIds = encodeIds(answered),
    )

    @Test fun goesToTheQuestionShownLast() {
        val point = resumePoint(state("q3", listOf("q1", "q2")), questions, 1)!!
        assertEquals(3, point.position)
        assertEquals(4, point.size)
        assertEquals(3, point.chapter)
        assertEquals(key, point.key)
    }

    @Test fun nothingWhenAllAnswered() {
        assertNull(resumePoint(state("q4", listOf("q1", "q2", "q3", "q4")), questions, 1))
    }

    @Test fun nothingFromAnOlderRound() {
        assertNull(resumePoint(state("q2"), questions, 2))
    }

    @Test fun skipsARemovedQuestion() {
        val rows = questions.map { if (it.questionId == "q2") it.copy(removed = true) else it }
        assertEquals(3, resumePoint(state("q2"), rows, 1)!!.position)
    }
}
