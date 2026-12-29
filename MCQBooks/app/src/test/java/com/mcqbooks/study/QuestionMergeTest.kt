package com.mcqbooks.study

import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.merge.mergeBook
import com.mcqbooks.study.data.merge.mergeQuestions
import com.mcqbooks.study.data.parse.ParsedQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionMergeTest {

    private fun parsed(id: String, answer: String? = null) = ParsedQuestion(
        id = id,
        chapter = 1,
        number = 1,
        image = "images/$id.webp",
        answer = answer,
        answerImage = null,
        flags = emptyList(),
    )

    @Test
    fun reimportKeepsStarsAndProgress() {
        val first = mergeQuestions(7, emptyList(), listOf(parsed("a"), parsed("b")))
        val used = listOf(first[0].copy(starred = true, seen = true, lastSeenAt = 123), first[1])

        val second = mergeQuestions(7, used, listOf(parsed("a", answer = "ج"), parsed("b")))

        assertTrue(second[0].starred)
        assertTrue(second[0].seen)
        assertEquals(123L, second[0].lastSeenAt)
        assertEquals("ج", second[0].answerLabel)
        assertFalse(second[1].starred)
    }

    @Test
    fun reimportNeverDuplicatesAndAddsNewQuestions() {
        val first = mergeQuestions(1, emptyList(), listOf(parsed("a")))

        val second = mergeQuestions(1, first, listOf(parsed("a"), parsed("c")))

        assertEquals(listOf("a", "c"), second.map { it.questionId })
        assertEquals(listOf(0, 1), second.map { it.position })
        assertFalse(second[1].starred)
    }

    private fun v2(id: String, legacy: String? = null) = parsed(id).copy(legacyId = legacy, page = 1, sortKey = 10L)

    private fun row(id: String, starred: Boolean = false, seen: Boolean = false, origin: String = "auto") =
        QuestionEntity(
            bookId = 1, questionId = id, chapter = 1, number = 1, position = 0, imagePath = null,
            answerLabel = null, answerImagePath = null, flagsJson = "[]",
            starred = starred, seen = seen, lastSeenAt = if (seen) 5L else null, origin = origin,
        )

    @Test
    fun starsSurviveAnIdMatch() {
        val result = mergeBook(1, listOf(row("p0001_0_0100", starred = true, seen = true)), listOf(v2("p0001_0_0100")), false)

        val kept = result.upserts.single()
        assertTrue(kept.starred && kept.seen)
        assertEquals(5L, kept.lastSeenAt)
        assertTrue(result.deleteIds.isEmpty())
    }

    @Test
    fun starsSurviveALegacyIdMatchAndTheOldRowIsReplaced() {
        val result = mergeBook(1, listOf(row("ch03_q012", starred = true)), listOf(v2("p0045_0_0412", "ch03_q012")), false)

        val moved = result.upserts.single { it.questionId == "p0045_0_0412" }
        assertTrue(moved.starred)
        assertEquals("ch03_q012", moved.legacyId)
        assertEquals(listOf("ch03_q012"), result.deleteIds)
    }

    @Test
    fun legacyIdOfAnEarlierFormatTwoRowAlsoMatches() {
        val old = row("p0001_0_0100", starred = true).copy(legacyId = "ch01_q001")
        val result = mergeBook(1, listOf(old), listOf(v2("p0001_0_0105", "ch01_q001")), false)

        assertTrue(result.upserts.single { it.questionId == "p0001_0_0105" }.starred)
        assertEquals(listOf("p0001_0_0100"), result.deleteIds)
    }

    @Test
    fun manualQuestionsAreNeverTouched() {
        val manual = row("m0001_0_0300", starred = true, origin = ORIGIN_MANUAL)
        val result = mergeBook(1, listOf(manual, row("p0001_0_0100")), listOf(v2("p0001_0_0100")), false)

        assertTrue(result.upserts.none { it.questionId == manual.questionId })
        assertTrue(result.deleteIds.isEmpty())
    }

    @Test
    fun absentAutoQuestionBecomesRemovedButKeepsProgress() {
        val result = mergeBook(1, listOf(row("p0001_0_0100", starred = true), row("p0001_0_0200")), listOf(v2("p0001_0_0200")), false)

        val gone = result.upserts.single { it.questionId == "p0001_0_0100" }
        assertTrue(gone.removed)
        assertTrue(gone.starred)
        assertTrue(result.deleteIds.isEmpty())
    }

    @Test
    fun removedStateIsKeptOnReimport() {
        val result = mergeBook(1, listOf(row("p0001_0_0100").copy(removed = true)), listOf(v2("p0001_0_0100")), false)

        assertTrue(result.upserts.single().removed)
    }

    @Test
    fun anEmptyNewRunDoesNotRemoveEverything() {
        val result = mergeBook(1, listOf(row("p0001_0_0100")), emptyList(), false)

        assertTrue(result.upserts.isEmpty())
    }

    @Test
    fun formatOneLeavesAbsentRowsAlone() {
        val result = mergeBook(1, listOf(row("old"), row("a")), listOf(parsed("a")), true)

        assertEquals(listOf("a"), result.upserts.map { it.questionId })
        assertEquals(listOf(0L), result.upserts.map { it.sortKey })
    }

    @Test
    fun reimportKeepsBothCounters() {
        val old = row("p0001_0_0100", starred = true, seen = true).copy(seenCount = 4, starHits = 2)
        val merged = mergeBook(1, listOf(old), listOf(v2("p0001_0_0100")), false).upserts.single()
        assertEquals(4, merged.seenCount)
        assertEquals(2, merged.starHits)
    }

    @Test
    fun rekeyedQuestionReportsItsNewIdSoHistoryCanFollow() {
        val old = row("ch03_q012", starred = true).copy(seenCount = 2)
        val result = mergeBook(1, listOf(old), listOf(v2("p0045_0_0412", "ch03_q012")), false)
        assertEquals(mapOf("ch03_q012" to "p0045_0_0412"), result.renames)
        assertEquals(2, result.upserts.single().seenCount)
    }
}
