package com.mcqbooks.study

import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.exam.PERSIAN_LABELS
import com.mcqbooks.study.data.exam.answerKey
import com.mcqbooks.study.data.exam.editorLabels
import com.mcqbooks.study.data.merge.mergeBook
import com.mcqbooks.study.data.parse.ParsedQuestion
import com.mcqbooks.study.data.progress.addedQuestionOf
import com.mcqbooks.study.data.progress.restoredRow
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamStarEditTest {
    private val numbered = listOf("1" to "a", "2" to "b", "3" to "c", "4" to "d")

    @Test
    fun examQuestionsKeepTheirNumbersAndAnswer() {
        val labels = editorLabels(numbered, "2")
        assertEquals(listOf("1", "2", "3", "4"), labels)
        assertEquals("2", answerKey("2", labels))
        assertEquals("2", answerKey("2) b", labels))
        // Chosen with الف ب ج د in an older version.
        assertEquals("2", answerKey("ب", labels))
        // A picture question has no options to read.
        assertEquals(listOf("1", "2", "3", "4"), editorLabels(emptyList(), "3"))
    }

    @Test
    fun bookQuestionsStillUseLetters() {
        assertEquals(PERSIAN_LABELS, editorLabels(listOf("الف" to "a", "ب" to "b"), "ب) b"))
        assertEquals("ب", answerKey("ب) b", PERSIAN_LABELS))
        assertEquals("ج", answerKey("C", PERSIAN_LABELS))
        assertNull(answerKey(null, PERSIAN_LABELS))
    }

    @Test
    fun importingTheBookAgainLeavesExamQuestionsAlone() {
        val star = QuestionEntity(1, "exam_q", 999, 1, 5, "exam_stars/q.png", "2", null, "[]", starred = true, origin = ORIGIN_MANUAL)
        val incoming = ParsedQuestion(
            id = "exam_q", legacyId = null, chapter = 999, number = 1, image = "images/text_1.png",
            answer = null, answerImage = null, flags = emptyList(), sortKey = 0L, page = null, box = null,
        )
        val merged = mergeBook(1, listOf(star), listOf(incoming), legacyFormat = false)
        assertTrue(merged.upserts.isEmpty())
    }

    @Test
    fun theProgressFileKeepsAnExamQuestionsPictures() {
        val old = createTempDirectory("book").toFile()
        File(old, "exam_stars").mkdirs()
        File(old, "exam_stars/q.png").writeText("drawing")
        File(old, "exam_stars/q_p1.png").writeText("x-ray")
        File(old, "exam_stars/q.json").writeText("""{"pictures":["exam_stars/q_p1.png"]}""")
        val row = QuestionEntity(1, "exam_q", 999, 1, 5, "exam_stars/q.png", "2", null, "[]", origin = ORIGIN_MANUAL)
        val phone = createTempDirectory("phone").toFile()
        restoredRow(7, phone, addedQuestionOf(row, old)!!, null)
        assertEquals("x-ray", File(phone, "exam_stars/q_p1.png").readText())
    }
}
