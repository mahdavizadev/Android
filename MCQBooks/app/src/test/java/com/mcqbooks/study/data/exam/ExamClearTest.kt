package com.mcqbooks.study.data.exam

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test

class ExamClearTest {
    private fun bank(stem: String): ByteArrayInputStream {
        val questions = (1..4).joinToString(",") {
            """{"id":"q$it","number":$it,"subject":"Heart","stem":"$stem $it","correct":1,""" +
                """"options":[{"key":1,"text":"a"},{"key":2,"text":"b"}]}"""
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("bank.json"))
            it.write("""{"schema_version":"1","questions":[$questions]}""".toByteArray())
        }
        return ByteArrayInputStream(out.toByteArray())
    }

    @Test
    fun clearKeepsHistoryAndTakesNewBank() {
        val dir = Files.createTempDirectory("exams").toFile()
        val store = ExamStore(dir)
        store.importZip(bank("old"), asExam = false)
        val done = store.build("done", mapOf("Heart" to (null to 1)), null)
        store.submit(done.id)
        store.build("not started", mapOf("Heart" to (null to 1)), null)

        store.clearBanks()

        val again = ExamStore(dir)
        assertEquals(listOf("done"), again.exams().map { it.name })
        assertNotNull(again.question(done.ids.first()))
        assertEquals(0, again.available().size)
        again.importZip(bank("new"), asExam = false)
        // The done question stays done; only "Reset used" offers it again.
        assertEquals(3, again.available().size)
        assertFalse(done.ids.first() in again.available().map { it.id })
        again.reset("Heart")
        assertEquals(4, again.available().size)
        dir.deleteRecursively()
    }
}
