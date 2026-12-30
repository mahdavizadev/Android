package com.mcqbooks.study

import com.mcqbooks.study.ui.study.chapterEndsAt
import com.mcqbooks.study.ui.study.isRightToLeftQuestion
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyRulesTest {
    @Test
    fun questionSide() {
        assertTrue(isRightToLeftQuestion(listOf("ACE inhibitor در کدام بیمار ممنوع است؟", "بارداری")))
        assertFalse(isRightToLeftQuestion(listOf("Which drug is first line?", "Metformin")))
        assertTrue(isRightToLeftQuestion(listOf("120/80", "")))
    }

    @Test
    fun chapterEnds() {
        val ordered = listOf(1, 1, 2, 2)
        assertFalse(chapterEndsAt(ordered, 0))
        assertTrue(chapterEndsAt(ordered, 1))
        assertTrue(chapterEndsAt(ordered, 3))
        val mixed = listOf(1, 2, 1, 2)
        assertFalse(chapterEndsAt(mixed, 0))
        assertTrue(chapterEndsAt(mixed, 3))
    }
}
