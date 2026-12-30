package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.merge.mergeBook
import com.mcqbooks.study.data.parse.ParsedQuestion
import com.mcqbooks.study.data.progress.ProgressEntry
import com.mcqbooks.study.data.progress.mergeProgress
import com.mcqbooks.study.data.repo.originalNameIn
import com.mcqbooks.study.data.repo.rememberOriginalName
import com.mcqbooks.study.data.repo.reviewFlags
import com.mcqbooks.study.data.repo.withUserAnswer
import com.mcqbooks.study.engine.carryOverUserFiles
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepUserWorkTest {
    private val row = QuestionEntity(1, "q1", 1, 1, 0, "images/q.png", "1", null, "[\"answer_missing\"]")

    @Test fun cutAgainKeepsPicturesTheCutterDidNotMake() {
        val old = Files.createTempDirectory("old").toFile()
        val new = Files.createTempDirectory("new").toFile()
        val kept = listOf("exam_stars/a.png", "recovered/r.png", "images/m1.png", "images/text_x.json")
        (kept + "images/ch01_q001.png").forEach { File(old, it).apply { parentFile!!.mkdirs() }.writeText("old") }
        carryOverUserFiles(old, new)
        kept.forEach { assertTrue(it, File(new, it).isFile) }
        assertTrue(!File(new, "images/ch01_q001.png").exists())
    }

    @Test fun chosenAnswerSurvivesImport() {
        val chosen = withUserAnswer(row, "3")
        assertEquals(emptyList<String>(), reviewFlags(chosen.flagsJson))
        val incoming = ParsedQuestion(id = "q1", legacyId = null, chapter = 1, number = 1, image = "images/q.png",
            answer = "2", answerImage = null, flags = emptyList(), sortKey = 0, page = null, box = null)
        val merged = mergeBook(1, listOf(chosen), listOf(incoming), legacyFormat = false).upserts.single()
        assertEquals("3", merged.answerLabel)
    }

    @Test fun progressFileFillsButNeverReplacesAChosenAnswer() {
        val entry = ProgressEntry("q1", false, false, null, answerChosen = true, answer = "4")
        assertEquals("4", mergeProgress(listOf(row), listOf(entry)).single().answerLabel)
        assertTrue(mergeProgress(listOf(withUserAnswer(row, "2")), listOf(entry)).isEmpty())
    }

    @Test fun renamedBookRemembersItsFirstName() {
        val dir = Files.createTempDirectory("book").toFile()
        assertNull(originalNameIn(dir))
        rememberOriginalName(dir, "First")
        rememberOriginalName(dir, "Second")
        assertEquals("First", originalNameIn(dir))
    }
}
