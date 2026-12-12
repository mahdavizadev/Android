package com.studytracker.residency.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnkiPaceTest {
    private val cfg = PaceConfig(targetCards = 100, blockMinutes = 15)
    private fun snap(reps: Long, n: Int, l: Int) = DeckSnapshot(reps, n, l)

    private fun tracker(start: DeckSnapshot = snap(1000, 200, 0)) =
        PaceTracker(cfg).also { it.start(0, start) }

    @Test fun budgetIsNineSeconds() {
        assertEquals(9.0, cfg.secondsPerCard, 1e-9)
    }

    @Test fun easyOnNewCardCompletesImmediately() {
        val t = tracker()
        t.onSnapshot(5_000, snap(1001, 199, 0))
        assertEquals(1, t.state().completed)
    }

    @Test fun learningCardCountsOnlyWhenItLeavesLearning() {
        val t = tracker()
        t.onSnapshot(5_000, snap(1001, 199, 1))
        assertEquals(0, t.state().completed)
        assertEquals(1, t.state().pendingLearning)
        t.onSnapshot(60_000, snap(1002, 199, 1)) // Good, still in learning
        assertEquals(0, t.state().completed)
        t.onSnapshot(120_000, snap(1003, 199, 0)) // graduated
        assertEquals(1, t.state().completed)
        assertEquals(0, t.state().pendingLearning)
    }

    @Test fun deckFocusSumPreservesLearningCardIdentities() {
        val combined = DeckFocus.sum(
            mapOf(
                1L to DeckSnapshot(100, 4, 1, setOf(11L), true),
                2L to DeckSnapshot(200, 8, 1, setOf(22L), true)
            ),
            setOf(1L, 2L)
        )

        assertEquals(setOf(11L, 22L), combined.learningCardIds)
        assertTrue(combined.learningIdentityAvailable)
        assertEquals(2, combined.learningCount)
    }

    @Test fun simultaneousOldGraduationAndNewLearningCardRemainPending() {
        val t = PaceTracker(cfg)
        t.start(0, DeckSnapshot(1000, 200, 1, setOf(10L), true))

        // One answer introduces a new learning card while the old learning card graduates.
        t.onSnapshot(5_000, DeckSnapshot(1001, 199, 1, setOf(20L), true))
        assertEquals(0, t.state().completed)
        assertEquals(1, t.state().pendingLearning)

        // The new card graduates on its later learning step.
        t.onSnapshot(60_000, DeckSnapshot(1002, 199, 0, emptySet(), true))
        assertEquals(1, t.state().completed)
        assertEquals(0, t.state().pendingLearning)
    }

    @Test fun answerResetsCardTimer() {
        val t = tracker()
        t.advance(7_000)
        assertEquals(2.0, t.state().cardRemainingSeconds, 0.01)
        t.onSnapshot(7_000, snap(1001, 199, 0))
        assertEquals(893.0 / 99, t.state().cardRemainingSeconds, 0.01) // adaptive next-card budget after 7s
    }

    @Test fun reviewAnswerResetsTimerButDoesNotCount() {
        val t = tracker()
        t.onSnapshot(5_000, snap(1001, 200, 0))
        assertEquals(0, t.state().completed)
        assertEquals(1, t.state().answers)
    }

    @Test fun oldLearningCardsFromYesterdayAreNotCounted() {
        val t = tracker(snap(1000, 200, 3))
        t.onSnapshot(5_000, snap(1001, 200, 2)) // an old learning card graduates
        assertEquals(0, t.state().completed)
        t.onSnapshot(10_000, snap(1002, 199, 2)) // new card Easy
        assertEquals(1, t.state().completed)
    }

    @Test fun buriedSiblingsDoNotInflateCount() {
        val t = tracker()
        t.onSnapshot(5_000, snap(1001, 197, 0)) // one answer, three left the New queue
        assertEquals(1, t.state().completed)
    }

    @Test fun undoTakesTheCardBack() {
        val t = tracker()
        t.onSnapshot(5_000, snap(1001, 199, 0))
        t.onSnapshot(8_000, snap(1000, 200, 0))
        assertEquals(0, t.state().completed)
        t.onSnapshot(12_000, snap(1001, 199, 0))
        assertEquals(1, t.state().completed)
    }

    @Test fun idleTimeIsNotCounted() {
        val t = tracker()
        t.onSnapshot(10_000, snap(1001, 199, 0))
        t.advance(200_000) // walked away
        val s = t.state()
        assertTrue(s.autoPaused)
        assertEquals(10, s.elapsedSeconds)
        t.onSnapshot(300_000, snap(1002, 198, 0))
        assertFalse(t.state().autoPaused)
    }

    @Test fun blockFinishesAndFreezes() {
        val t = tracker()
        var now = 0L
        var reps = 1000L
        var n = 200
        while (now < 15 * 60_000L) {
            now += 20_000
            reps++; n--
            t.onSnapshot(now, snap(reps, n, 0))
        }
        val s = t.state()
        assertTrue(s.blockFinished)
        val done = s.completed
        t.onSnapshot(now + 5_000, snap(reps + 1, n - 1, 0))
        assertEquals(done, t.state().completed)
    }

    @Test fun trendBehindWhenSlow() {
        val t = tracker()
        // Five minutes of slow review answers (one every 30 s), no new card finished.
        for (i in 1..10) t.onSnapshot(i * 30_000L, snap(1000L + i, 200, 0))
        assertEquals(Trend.BEHIND, t.state().trend)
    }

    @Test fun nudgeAtMostOncePerCardAndQuietNeverVibrates() {
        val t = tracker()
        t.advance(40_000) // 40s on one card: far over 27s
        val gentle = NudgePolicy(gentle = true)
        assertTrue(gentle.shouldNudge(40_000, t.state()))
        assertFalse(gentle.shouldNudge(41_000, t.state()))
        val quiet = NudgePolicy(gentle = false)
        assertFalse(quiet.shouldNudge(40_000, t.state()))
    }

    @Test fun slowCardShrinksNextBudget() {
        val t = tracker()
        t.advance(60_000) // sat on one card for a minute
        t.onSnapshot(60_000, snap(1001, 199, 0))
        assertEquals(840.0 / 99, t.state().cardBudgetSeconds, 1e-6)
    }

    @Test fun budgetNeverDropsBelowSixtyPercent() {
        val t = tracker()
        for (i in 1..10) t.onSnapshot(i * 84_000L, snap(1000L + i, 200 - i, 0))
        assertEquals(9.0 * 0.6, t.state().cardBudgetSeconds, 1e-6)
    }

    @Test fun aheadOfPaceGivesALittleMoreTimeCapped() {
        val t = tracker()
        t.onSnapshot(2_000, snap(1001, 199, 0))
        t.onSnapshot(4_000, snap(1002, 198, 0))
        val b = t.state().cardBudgetSeconds
        assertTrue(b >= 9.0 && b <= 9.0 * 1.3 + 1e-9)
    }

    @Test fun baselineAddedForNewDeckCountsItsFirstAnswers() {
        val t = PaceTracker(cfg)
        t.start(0, null)
        t.addBaseline(snap(1000, 200, 0))
        t.onSnapshot(5_000, snap(1002, 198, 0)) // two Easy answers seen in one read
        assertEquals(2, t.state().completed)
        t.addBaseline(snap(500, 100, 1)) // moved to another sub-deck
        t.onSnapshot(9_000, snap(1503, 297, 1)) // one Easy there
        assertEquals(3, t.state().completed)
    }

    @Test fun focusFindsTheStudiedSubdeck() {
        val f = DeckFocus()
        val a = mapOf(1L to snap(10, 5, 0), 2L to snap(20, 5, 0), 3L to snap(30, 5, 0))
        assertEquals(null, f.onFullScan(a).snapshot) // first scan: nothing to compare yet
        val b = mapOf(1L to snap(10, 5, 0), 2L to snap(21, 4, 0), 3L to snap(30, 5, 0))
        val r = f.onFullScan(b)
        assertEquals(setOf(2L), f.focus)
        assertEquals(snap(21, 4, 0), r.snapshot)
        assertEquals(snap(20, 5, 0), r.addedBaseline)
    }

    @Test fun focusGrowsWhenAnotherSubdeckIsStudied() {
        val f = DeckFocus()
        f.onFullScan(mapOf(1L to snap(10, 5, 0), 2L to snap(20, 5, 0)))
        f.onFullScan(mapOf(1L to snap(11, 4, 0), 2L to snap(20, 5, 0)))
        val r = f.onFullScan(mapOf(1L to snap(11, 4, 0), 2L to snap(22, 3, 0)))
        assertEquals(setOf(1L, 2L), f.focus)
        assertEquals(snap(20, 5, 0), r.addedBaseline)
        assertEquals(snap(33, 7, 0), r.snapshot)
    }

    @Test fun tapResetsTimerAtOnce() {
        val t = tracker()
        t.advance(7_000)
        t.onAnswerSignal(7_000)
        assertEquals(9.0, t.state().cardRemainingSeconds, 0.01)
    }

    @Test fun readingAfterTapDoesNotResetTimerAgain() {
        val t = tracker()
        t.onAnswerSignal(5_000)
        t.onSnapshot(5_400, snap(1001, 199, 0)) // database catches up 0.4 s later
        val r = t.state().cardRemainingSeconds
        assertTrue("timer was reset twice: $r", r < 8.8 && r > 8.4)
        assertEquals(1, t.state().completed)
    }

    @Test fun answerWithoutTapStillResetsTimer() {
        val t = tracker()
        t.onAnswerSignal(5_000)
        t.onSnapshot(5_300, snap(1001, 199, 0))
        t.advance(9_000)
        t.onSnapshot(9_000, snap(1002, 198, 0)) // second answer, no tap seen (gesture)
        assertEquals(9.0, t.state().cardRemainingSeconds, 0.6)
    }
}
