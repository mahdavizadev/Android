package com.mcqbooks.study.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTransitionsTest {
    private val running = EngineState.Running("Book", 0, 0, 0)

    @Test
    fun startFromIdleFinishedAndFailed() {
        assertEquals(running, EngineTransitions.start(EngineState.Idle, "Book"))
        assertNotNull(EngineTransitions.start(EngineState.Finished("A", 1L, 3), "Book"))
        assertNotNull(EngineTransitions.start(EngineState.Failed("A", "log"), "Book"))
    }

    @Test
    fun startWhileRunningIsRefused() {
        assertNull(EngineTransitions.start(running, "Other"))
    }

    @Test
    fun progressUpdatesOnlyARunningJob() {
        val next = EngineTransitions.progress(running, 3, 10, 7)
        assertEquals(EngineState.Running("Book", 3, 10, 7), next)
        assertEquals(EngineState.Idle, EngineTransitions.progress(EngineState.Idle, 3, 10, 7))
        val finished = EngineState.Finished("Book", 5L, 2)
        assertEquals(finished, EngineTransitions.progress(finished, 3, 10, 7))
    }

    @Test
    fun progressNeverGoesNegative() {
        assertEquals(
            EngineState.Running("Book", 0, 0, 0),
            EngineTransitions.progress(running, -1, -5, -2),
        )
    }

    @Test
    fun renameKeepsTheProgress() {
        val next = EngineTransitions.rename(EngineState.Running("old", 2, 4, 1), "new")
        assertEquals(EngineState.Running("new", 2, 4, 1), next)
        assertEquals(EngineState.Idle, EngineTransitions.rename(EngineState.Idle, "new"))
    }

    @Test
    fun finishKeepsTheBookName() {
        val next = EngineTransitions.finish(EngineState.Running("Biology", 9, 9, 40), 12L, 40)
        assertEquals(EngineState.Finished("Biology", 12L, 40), next)
    }

    @Test
    fun finishIsIgnoredWhenNothingRuns() {
        assertEquals(EngineState.Idle, EngineTransitions.finish(EngineState.Idle, 1L, 1))
    }

    @Test
    fun failKeepsTheLastThreeThousandCharacters() {
        val log = "a".repeat(5000) + "END"
        val next = EngineTransitions.fail(running, log) as EngineState.Failed
        assertEquals(EngineTransitions.LOG_LIMIT, next.log.length)
        assertTrue(next.log.endsWith("END"))
        assertEquals("Book", next.bookName)
    }

    @Test
    fun shortLogsAreNotChanged() {
        assertEquals("short", EngineTransitions.trimLog("short"))
    }

    @Test
    fun cancelledGoesBackToIdle() {
        assertEquals(EngineState.Idle, EngineTransitions.cancelled(running))
        val failed = EngineState.Failed("A", "x")
        assertEquals(failed, EngineTransitions.cancelled(failed))
    }

    @Test
    fun dismissClosesResultsButNotARunningJob() {
        assertEquals(running, EngineTransitions.dismiss(running))
        assertEquals(EngineState.Idle, EngineTransitions.dismiss(EngineState.Finished("A", 1L, 1)))
        assertEquals(EngineState.Idle, EngineTransitions.dismiss(EngineState.Failed("A", "x")))
    }

    @Test
    fun failDefaultsToAnErrorAndCanCarryANoQuestionsReason() {
        assertEquals(FailReason.Error, (EngineTransitions.fail(running, "x") as EngineState.Failed).reason)
        val kept = EngineTransitions.fail(running, "report", FailReason.NoQuestionsKept) as EngineState.Failed
        assertEquals(FailReason.NoQuestionsKept, kept.reason)
        assertEquals("report", kept.log)
        val unchanged = EngineTransitions.fail(running, "r", FailReason.NoQuestionsUnchanged) as EngineState.Failed
        assertEquals(FailReason.NoQuestionsUnchanged, unchanged.reason)
    }

    @Test
    fun aZeroQuestionResultIsNeverAFinishedState() {
        // The engine reports zero-question scans through fail(); it must not be possible to confuse the two.
        val failed = EngineTransitions.fail(running, "r", FailReason.NoQuestionsKept)
        assertTrue(failed is EngineState.Failed)
        assertEquals(EngineState.Idle, EngineTransitions.dismiss(failed))
    }
}
