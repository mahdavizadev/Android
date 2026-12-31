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
        assertFalse(shouldShowCropWarning("exam_stars/q1.png"))
        assertTrue(shouldShowCropWarning("images/page_001.png"))
    }

    @Test fun insertIntoAMissingNumberMovesNothing() {
        val rows = listOf(TextQuestionNumber("a", 4), TextQuestionNumber("b", 6))
        assertEquals(listOf("a" to 4, "new" to 5, "b" to 6), insertTextQuestionNumber(rows, 5, "new").map { it.qid to it.number })
    }

    @Test fun insertMovesOnlyUpToTheNextMissingNumber() {
        val rows = listOf(TextQuestionNumber("a", 5), TextQuestionNumber("b", 6), TextQuestionNumber("c", 8))
        assertEquals(listOf("new" to 5, "a" to 6, "b" to 7, "c" to 8), insertTextQuestionNumber(rows, 5, "new").map { it.qid to it.number })
    }
}
