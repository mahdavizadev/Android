package com.mcqbooks.study

import com.mcqbooks.study.data.db.ChapterMetaEntity
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.repo.ChapterStatus
import com.mcqbooks.study.data.repo.NumberingRow
import com.mcqbooks.study.data.repo.buildChapterSummaries
import com.mcqbooks.study.data.repo.chapterTally
import com.mcqbooks.study.data.repo.computeNumbers
import com.mcqbooks.study.data.repo.sortKeyFromId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberingTest {

    private fun q(id: String, chapter: Int = 1, starred: Boolean = false, removed: Boolean = false) =
        QuestionEntity(
            bookId = 1, questionId = id, chapter = chapter, number = 0, position = 0,
            imagePath = null, answerLabel = null, answerImagePath = null, flagsJson = "[]",
            starred = starred, removed = removed, sortKey = sortKeyFromId(id) ?: 0L,
        )

    /** What the renumber transaction writes. */
    private fun renumber(rows: List<QuestionEntity>): List<QuestionEntity> {
        val n = computeNumbers(rows.map { NumberingRow(it.questionId, it.chapter, it.sortKey, it.removed) })
        return rows.map { it.copy(number = n.getValue(it.questionId).number, position = n.getValue(it.questionId).position) }
    }

    private fun numberOf(rows: List<QuestionEntity>, id: String) = rows.first { it.questionId == id }.number

    @Test
    fun numbersAreTheRankInTheirChapterByReadingOrder() {
        val rows = renumber(
            listOf(
                q("p0001_1_0100"), q("p0001_0_0900"), q("p0001_0_0100"),
                q("p0002_0_0100", chapter = 2), q("p0002_0_0500", chapter = 2),
            ),
        )

        assertEquals(1, numberOf(rows, "p0001_0_0100"))
        assertEquals(2, numberOf(rows, "p0001_0_0900"))
        assertEquals(3, numberOf(rows, "p0001_1_0100"))
        assertEquals(1, numberOf(rows, "p0002_0_0100"))
        assertEquals(2, numberOf(rows, "p0002_0_0500"))
        assertEquals(listOf(0, 1, 2, 3, 4), rows.sortedBy { it.position }.map { it.position })
    }

    @Test
    fun insertAndRemoveShiftNumbersButProgressStaysOnTheId() {
        var rows = renumber(listOf(q("p0001_0_0100"), q("p0001_0_0500", starred = true), q("p0001_0_0800")))
        assertEquals(2, numberOf(rows, "p0001_0_0500"))

        // A manual question lands above the starred one.
        rows = renumber(rows + q("m0001_0_0300"))
        assertEquals(3, numberOf(rows, "p0001_0_0500"))
        assertTrue(rows.first { it.questionId == "p0001_0_0500" }.starred)

        // Removing the first question moves everything up; the removed row gets 0.
        rows = renumber(rows.map { if (it.questionId == "p0001_0_0100") it.copy(removed = true) else it })
        assertEquals(0, numberOf(rows, "p0001_0_0100"))
        assertEquals(1, numberOf(rows, "m0001_0_0300"))
        assertEquals(2, numberOf(rows, "p0001_0_0500"))
        assertEquals(3, numberOf(rows, "p0001_0_0800"))
        assertTrue(rows.first { it.questionId == "p0001_0_0500" }.starred)

        // Restoring brings the original numbering back.
        rows = renumber(rows.map { it.copy(removed = false) })
        assertEquals(1, numberOf(rows, "p0001_0_0100"))
        assertEquals(3, numberOf(rows, "p0001_0_0500"))
    }

    @Test
    fun equalSortKeysAreOrderedByIdSoNumbersAreStable() {
        val a = computeNumbers(listOf(NumberingRow("b", 1, 5, false), NumberingRow("a", 1, 5, false)))
        val b = computeNumbers(listOf(NumberingRow("a", 1, 5, false), NumberingRow("b", 1, 5, false)))

        assertEquals(a, b)
        assertEquals(1, a.getValue("a").number)
    }

    @Test
    fun summariesCountDetectedFlagsAndRemoved() {
        val rows = renumber(
            listOf(
                q("p0001_0_0100"),
                q("p0001_0_0200", starred = true).copy(flagsJson = "[\"tall\"]", answerLabel = "ب"),
                q("p0001_0_0300", removed = true),
                q("p0002_0_0100", chapter = 2),
            ),
        )
        val metas = listOf(
            ChapterMetaEntity(1, 1, actualCount = 3, previewPath = "images/p.webp", firstPage = 0),
            ChapterMetaEntity(1, 2, actualCount = 1),
            ChapterMetaEntity(1, 3, actualCount = 0, forcedVerified = true),
        )

        val summaries = buildChapterSummaries(rows, metas).associateBy { it.chapter }

        val one = summaries.getValue(1)
        assertEquals(2, one.detected)
        assertEquals(ChapterStatus.MISSING, one.status)
        assertEquals(-1, one.diff)
        assertEquals(1, one.removed)
        assertEquals(1, one.flagged)
        assertEquals(1, one.noAnswer)
        assertEquals(1, one.starred)
        assertEquals("images/p.webp", one.previewPath)
        assertEquals(ChapterStatus.MATCH, summaries.getValue(2).status)
        assertEquals(0, summaries.getValue(2).diff)
        assertTrue(summaries.getValue(3).forcedVerified)
        assertEquals(listOf(1, 2, 3), summaries.keys.sorted())
    }

    @Test
    fun noTotalHasZeroDiff() {
        val s = buildChapterSummaries(renumber(listOf(q("p0001_0_0100"))), emptyList()).single()

        assertEquals(ChapterStatus.NO_TOTAL, s.status)
        assertEquals(0, s.diff)
    }

    @Test
    fun libraryTallyCountsChaptersAndGreenOnes() {
        val metas = listOf(
            ChapterMetaEntity(1, 0, actualCount = 5),
            ChapterMetaEntity(1, 1, actualCount = 2),
            ChapterMetaEntity(1, 2, actualCount = 9, forcedVerified = true),
            ChapterMetaEntity(1, 3, actualCount = 4),
        )

        val (chapters, verified) = chapterTally(mapOf(0 to 5, 1 to 2, 2 to 3, 3 to 1), metas)

        assertEquals(3, chapters)
        assertEquals(2, verified)
    }
}
