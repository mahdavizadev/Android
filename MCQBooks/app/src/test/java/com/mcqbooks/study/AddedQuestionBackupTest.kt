package com.mcqbooks.study

import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.progress.ProgressBook
import com.mcqbooks.study.data.progress.ProgressParse
import com.mcqbooks.study.data.progress.addedQuestionOf
import com.mcqbooks.study.data.progress.parseProgress
import com.mcqbooks.study.data.progress.progressToJson
import com.mcqbooks.study.data.progress.restoredRow
import java.io.File
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddedQuestionBackupTest {
    private fun folder() = createTempDirectory("book").toFile()

    @Test
    fun anAddedQuestionComesBackWithItsPictures() {
        val old = folder()
        File(old, "exam_stars").mkdirs()
        File(old, "exam_stars/q.png").writeText("picture")
        File(old, "exam_stars/q.json").writeText("options")
        val row = QuestionEntity(1, "exam_q", 999, 1, 5, "exam_stars/q.png", "2", null, "[]", origin = ORIGIN_MANUAL)
        val saved = ProgressBook("Book", emptyList(), added = listOf(addedQuestionOf(row, old)!!))
        val read = (parseProgress(progressToJson(listOf(saved), 0)) as ProgressParse.Success).books.single().added.single()

        val phone = folder()
        val back = restoredRow(7, phone, read, null)!!
        assertEquals("2", back.answerLabel)
        assertEquals(999, back.chapter)
        assertEquals("picture", File(phone, back.imagePath!!).readText())
        assertEquals("options", File(phone, "exam_stars/q.json").readText())
        assertNull("A question already here is not replaced", restoredRow(7, phone, read, back))
    }
}
