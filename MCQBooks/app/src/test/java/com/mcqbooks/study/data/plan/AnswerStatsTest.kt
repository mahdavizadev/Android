package com.mcqbooks.study.data.plan

import com.mcqbooks.study.data.db.QuestionStatEntity
import com.mcqbooks.study.data.progress.ProgressBook
import com.mcqbooks.study.data.progress.ProgressEntry
import com.mcqbooks.study.data.progress.ProgressParse
import com.mcqbooks.study.data.progress.parseProgress
import com.mcqbooks.study.data.progress.progressToJson
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnswerStatsTest {
    private val hour = 3_600_000L

    private fun answer(old: QuestionStatEntity?, result: AnswerResult, day: Long, correction: Boolean = false) =
        recordAnswer(old, 1, "q", result, day * 24 * hour, day, correction)

    @Test fun newDayStartsAtFourInTheMorning() {
        val utc = TimeZone.getTimeZone("UTC")
        assertEquals(0L, studyDay(24 * hour + 3 * hour, utc))
        assertEquals(1L, studyDay(24 * hour + 4 * hour, utc))
    }

    @Test fun onlyTheFirstAnswerOfADayCounts() {
        val first = answer(null, AnswerResult.WRONG, 1)!!
        assertNull(answer(first, AnswerResult.RIGHT, 1))
        val next = answer(first, AnswerResult.RIGHT, 2)!!
        assertEquals(2, next.answered)
        assertEquals(1, next.wrong)
        assertEquals("WR", next.recent)
        assertEquals(1, next.streak)
    }

    @Test fun correctionReplacesTodaysResult() {
        val yesterday = answer(null, AnswerResult.RIGHT, 1)!!
        val wrong = answer(yesterday, AnswerResult.WRONG, 2)!!
        assertEquals(0, wrong.streak)
        val fixed = answer(wrong, AnswerResult.RIGHT, 2, correction = true)!!
        assertEquals(0, fixed.wrong)
        assertEquals(2, fixed.streak)
        assertEquals("RR", fixed.recent)
        assertEquals(0, answer(fixed, AnswerResult.GUESSED, 2, correction = true)!!.streak)
    }

    @Test fun historyGoesThroughABackup() {
        val stat = answer(null, AnswerResult.WRONG, 5)!!.copy(bookId = 0)
        val book = ProgressBook("B", listOf(ProgressEntry("q", false, true, null, 1, stat)))
        val read = parseProgress(progressToJson(listOf(book), 0)) as ProgressParse.Success
        assertEquals(stat, read.books.single().entries.single().history)
    }

    @Test fun oldBackupWithoutHistoryStillLoads() {
        val text = """{"format":1,"books":[{"book":"B","questions":[{"id":"q","starred":true,"seen":true}]}]}"""
        val read = parseProgress(text) as ProgressParse.Success
        assertNull(read.books.single().entries.single().history)
    }

    @Test fun mergeKeepsTheNewerAnswerAndTheHigherCounts() {
        val old = answer(null, AnswerResult.WRONG, 1)!!.copy(wrong = 4, answered = 4)
        val new = answer(null, AnswerResult.RIGHT, 9)!!
        val merged = mergeStat(old, new)!!
        assertEquals(9L, merged.lastDay)
        assertEquals(4, merged.wrong)
        assertNull(mergeStat(new, new))
    }
}
