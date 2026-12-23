package com.mcqbooks.study.ui.study

import com.mcqbooks.study.data.settings.QuestionTextSize
import org.junit.Assert.assertEquals
import org.junit.Test

class QuestionTextSizeTest {
    @Test
    fun questionSizeOptionsProduceIncreasingReadableSizes() {
        assertEquals(16f, QuestionTextSize.COMPACT.questionSp(), 0f)
        assertEquals(19f, QuestionTextSize.COMFORTABLE.questionSp(), 0f)
        assertEquals(23f, QuestionTextSize.LARGE.questionSp(), 0f)
    }

    @Test
    fun answerSizeOptionsFollowTheSelectedPreference() {
        assertEquals(24f, QuestionTextSize.COMPACT.answerSp(), 0f)
        assertEquals(30f, QuestionTextSize.COMFORTABLE.answerSp(), 0f)
        assertEquals(36f, QuestionTextSize.LARGE.answerSp(), 0f)
    }
}
