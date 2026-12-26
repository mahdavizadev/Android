package com.mcqbooks.study

import com.mcqbooks.study.data.repo.ChapterStatus
import com.mcqbooks.study.data.repo.NormBox
import com.mcqbooks.study.data.repo.autoId
import com.mcqbooks.study.data.repo.boxFromJson
import com.mcqbooks.study.data.repo.boxToJson
import com.mcqbooks.study.data.repo.chapterStatus
import com.mcqbooks.study.data.repo.isChapterGreen
import com.mcqbooks.study.data.repo.manualId
import com.mcqbooks.study.data.repo.manualSortKey
import com.mcqbooks.study.data.repo.pageOfId
import com.mcqbooks.study.data.repo.sortKey
import com.mcqbooks.study.data.repo.sortKeyFromId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdsTest {

    @Test
    fun sortKeyOrdersPageThenColumnThenY() {
        assertEquals(44L * 100000 + 0 * 10000 + 412, sortKey(44, 0, 412))
        assertTrue(sortKey(1, 1, 999) > sortKey(1, 0, 999))
        assertTrue(sortKey(2, 0, 0) > sortKey(1, 1, 999))
    }

    @Test
    fun idsArePaddedAndStable() {
        assertEquals("p0045_0_0412", autoId(45, 0, 412))
        assertEquals("p0000_1_0007", autoId(0, 1, 7))
        assertEquals(sortKey(45, 0, 412), sortKeyFromId("p0045_0_0412"))
        assertEquals(sortKey(45, 0, 412), sortKeyFromId("m0045_0_0412"))
        assertEquals(45, pageOfId("p0045_0_0412"))
        assertNull(sortKeyFromId("ch03_q012"))
        assertNull(sortKeyFromId("p0045_2_0412"))
    }

    @Test
    fun manualIdFromABox() {
        val right = NormBox(0.55f, 0.4123f, 0.95f, 0.6f)
        assertEquals("m0045_0_0412", manualId(45, right))
        assertEquals(sortKey(45, 0, 412), manualSortKey(45, right))

        val left = NormBox(0.05f, 0.0f, 0.45f, 0.1f)
        assertEquals("m0003_1_0000", manualId(3, left))
    }

    @Test
    fun columnSplitsAtTheMiddleAndYIsClamped() {
        // centre exactly 0.5 counts as the right column
        assertEquals("m0001_0_0000", manualId(1, NormBox(0.25f, 0f, 0.75f, 0.1f)))
        assertEquals("m0001_0_0999", manualId(1, NormBox(0.6f, 1.0f, 0.9f, 1.0f)))
        assertEquals("m0001_1_0000", manualId(1, NormBox(0.1f, -0.2f, 0.3f, 0.1f)))
    }

    @Test
    fun statusInAllFourCases() {
        assertEquals(ChapterStatus.NO_TOTAL, chapterStatus(10, null))
        assertEquals(ChapterStatus.MATCH, chapterStatus(10, 10))
        assertEquals(ChapterStatus.MISSING, chapterStatus(9, 10))
        assertEquals(ChapterStatus.EXTRA, chapterStatus(11, 10))
    }

    @Test
    fun greenOnlyOnMatchOrForced() {
        assertTrue(isChapterGreen(ChapterStatus.MATCH, false))
        assertTrue(isChapterGreen(ChapterStatus.MISSING, true))
        assertFalse(isChapterGreen(ChapterStatus.MISSING, false))
        assertFalse(isChapterGreen(ChapterStatus.NO_TOTAL, false))
        assertFalse(isChapterGreen(ChapterStatus.EXTRA, false))
    }

    @Test
    fun boxSurvivesJson() {
        val box = NormBox(0.1f, 0.25f, 0.5f, 0.75f)

        assertEquals(box, boxFromJson(boxToJson(box)))
        assertNull(boxFromJson(null))
        assertNull(boxFromJson("[1,2]"))
        assertNull(boxFromJson("nonsense"))
    }
}
