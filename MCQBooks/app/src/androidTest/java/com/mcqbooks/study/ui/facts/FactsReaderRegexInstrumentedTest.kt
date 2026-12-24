package com.mcqbooks.study.ui.facts

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on an Android emulator/device so java.util.regex is Android's runtime engine,
 * not the host JVM regex implementation.
 */
@RunWith(AndroidJUnit4::class)
class FactsReaderRegexInstrumentedTest {
    @Test
    fun escapedDoubleBracePatternRunsOnAndroidRuntime() {
        val raw = "Visible {{hidden text}} tail"

        val masked = readerFactText(raw, hide = true)
        val visible = readerFactText(raw, hide = false)

        assertTrue(masked.length == raw.length)
        assertFalse(masked.contains("hidden text"))
        assertTrue(visible.contains("hidden text"))
        assertEquals("Visible hidden text tail", visible)
    }

    @Test
    fun unmatchedOpeningBraceDoesNotCrashAndroidRuntime() {
        val raw = "Visible {{unfinished"
        val result = readerFactText(raw, hide = true)

        assertEquals(raw.length, result.length)
        assertFalse(result.contains("unfinished"))
    }
}
