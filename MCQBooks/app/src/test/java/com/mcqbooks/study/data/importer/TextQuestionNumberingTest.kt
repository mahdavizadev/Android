package com.mcqbooks.study.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextQuestionNumberingTest {
    private val rows = listOf(TextQuestionNumber("extractor-a", 1), TextQuestionNumber("extractor-b", 2), TextQuestionNumber("extractor-c", 3))

    @Test fun addInMiddleShiftsFollowingNumbersAndKeepsExistingQids() {
        val result = insertTextQuestionNumber(rows, 2, "manual_text-new")
        assertEquals(listOf(1, 2, 3, 4), result.map { it.number })
        assertEquals(setOf("extractor-a", "extractor-b", "extractor-c", "manual_text-new"), result.map { it.qid }.toSet())
        assertEquals(3, result.single { it.qid == "extractor-b" }.number)
    }

    @Test fun addAtFirstAndLast() {
        assertEquals(listOf(1, 2, 3, 4), insertTextQuestionNumber(rows, 1, "first").map { it.number })
        assertEquals(listOf(1, 2, 3, 4), insertTextQuestionNumber(rows, 4, "last").map { it.number })
    }

    @Test fun deleteRenumbersFollowingQuestionsWhenEnabled() {
        val result = deleteTextQuestionNumber(rows, "extractor-b", true)
        assertEquals(listOf(1, 2), result.map { it.number })
        assertEquals(setOf("extractor-a", "extractor-c"), result.map { it.qid }.toSet())
    }

    @Test fun deleteCanLeaveNumberGapWhenSwitchIsOff() {
        val result = deleteTextQuestionNumber(rows, "extractor-b", false)
        assertEquals(listOf(1, 3), result.map { it.number })
        assertEquals("extractor-c", result.last().qid)
    }

    @Test fun existingQidsNeverChangeDuringRenumbering() {
        val ids = rows.map { it.qid }.toSet()
        assertTrue(insertTextQuestionNumber(rows, 2, "new").map { it.qid }.containsAll(ids))
        assertEquals(ids - "extractor-b", deleteTextQuestionNumber(rows, "extractor-b", true).map { it.qid }.toSet())
    }

    @Test fun textQuestionImagesNeverShowCropWarning() {
        assertFalse(shouldShowCropWarning("images/text_manual.png"))
        assertTrue(shouldShowCropWarning("images/page_001.png"))
    }
}
