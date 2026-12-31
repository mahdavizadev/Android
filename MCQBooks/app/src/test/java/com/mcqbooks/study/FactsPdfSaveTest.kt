package com.mcqbooks.study

import com.mcqbooks.study.ui.facts.savePdf
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsPdfSaveTest {
    private fun missing() = File.createTempFile("pdf", "test").also { it.delete() }

    @Test
    fun savesTheCountedFile() {
        val ready = File.createTempFile("pdf", "test").apply { writeText("counted") }
        val out = ByteArrayOutputStream()
        savePdf(ready, out) { error("must not rebuild") }
        assertEquals("counted", out.toString())
    }

    @Test
    fun rebuildsWhenTheCountedFileIsGone() {
        val out = ByteArrayOutputStream()
        savePdf(missing(), out) { it.writeText("again") }
        assertEquals("again", out.toString())
    }

    @Test
    fun anEmptyPdfIsAnError() {
        assertTrue(runCatching { savePdf(missing(), ByteArrayOutputStream()) { it.writeText("") } }.isFailure)
    }
}
