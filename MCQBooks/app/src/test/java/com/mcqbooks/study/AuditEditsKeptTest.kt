package com.mcqbooks.study

import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.importer.TextPackageQuestion
import com.mcqbooks.study.data.importer.mergeEdited
import com.mcqbooks.study.data.merge.mergeBook
import com.mcqbooks.study.data.parse.ParsedQuestion
import com.mcqbooks.study.data.repo.acceptFlags
import com.mcqbooks.study.data.repo.flagsFromJson
import com.mcqbooks.study.data.repo.reviewFlags
import org.junit.Assert.assertEquals
import org.junit.Test

class AuditEditsKeptTest {
    private fun incoming(vararg flags: String) = ParsedQuestion(
        id = "q", legacyId = null, chapter = 1, number = 1, image = "images/a.png",
        answer = null, answerImage = null, flags = flags.toList(), sortKey = 0L, page = null, box = null,
    )

    @Test
    fun anAcceptedWarningStaysAccepted() {
        assertEquals(listOf("answer_missing", "ok:very short"), acceptFlags(listOf("very short", "answer_missing")))
        val row = QuestionEntity(1, "q", 1, 1, 0, "images/a.png", null, null, """["ok:very short"]""")
        val merged = mergeBook(1, listOf(row), listOf(incoming("very short", "very tall")), legacyFormat = true)
        val flags = merged.upserts.single().flagsJson
        assertEquals(listOf("very tall", "ok:very short"), flagsFromJson(flags))
        assertEquals(listOf("very tall"), reviewFlags(flags))
    }

    @Test
    fun editsSurviveImportingATxtBookAgain() {
        fun question(id: String, stem: String, answer: String?, vararg flags: String) =
            TextPackageQuestion(id, 1, 1, "", stem, "", emptyList(), answer, flags.toList())
        val file = listOf(question("a", "old", "Aspirin"), question("b", "gone", "x"))
        val edited = listOf(question("a", "new", null, "options<4", "answer_missing"))
        val result = mergeEdited(file, edited, setOf("b")).single()
        assertEquals("new", result.stem)
        assertEquals("Aspirin", result.answerLabel)
        assertEquals(emptyList<String>(), result.flags)
    }
}
