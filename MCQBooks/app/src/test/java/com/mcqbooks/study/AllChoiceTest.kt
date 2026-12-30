package com.mcqbooks.study

import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.StudyPick
import com.mcqbooks.study.data.session.allQuestions
import com.mcqbooks.study.data.session.isAll
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllChoiceTest {
    @Test
    fun allSurvivesTheSavedKey() {
        val custom = SessionOptions(chapters = setOf(1, 2), starredOnly = true, stride = 2, roundNumber = 3)
        val all = custom.allQuestions()
        assertTrue(SessionOptions.fromKey(all.key()).isAll)
        assertFalse(custom.isAll)
        assertFalse(all.copy(skipDone = true).isAll)
        assertFalse(all.copy(pick = StudyPick.STARRED).isAll)
    }
}
