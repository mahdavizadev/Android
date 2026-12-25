package com.mcqbooks.study.ui.facts

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * This is an Android instrumentation test. The shared app source is compiled into
 * this small library so java.util.regex executes on Android ART, not the host JVM.
 */
@RunWith(AndroidJUnit4::class)
class FactsReaderRegexInstrumentedTest {
    @Test
    fun escapedDoubleBracePatternRunsOnAndroidRuntime() {
        val raw = "Visible {{hidden text}} tail"

        val masked = readerFactText(raw, hide = true)
        val visible = readerFactText(raw, hide = false)

        assertEquals(raw.length, masked.length)
        assertFalse(masked.contains("hidden text"))
        assertTrue(visible.contains("hidden text"))
        assertEquals("Visible hidden text tail", visible)
    }

    @Test
    fun printerCleanupKeepsTheAnswerText() {
        assertEquals("Before the answer after", stripHiddenFactMarkup("Before {{the answer}} after"))
    }

    @Test
    fun unmatchedOpeningBraceDoesNotCrashAndroidRuntime() {
        val raw = "Visible {{unfinished"
        val result = readerFactText(raw, hide = true)

        assertEquals(raw.length, result.length)
        assertFalse(result.contains("unfinished"))
    }
}
