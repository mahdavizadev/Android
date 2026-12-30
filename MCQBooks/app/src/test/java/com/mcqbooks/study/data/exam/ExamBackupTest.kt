package com.mcqbooks.study.data.exam

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExamBackupTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun bank(): ByteArray {
        val q = (1..3).joinToString(",") {
            """{"id":"a-$it","number":"$it","subject":"Neuro","stem":"s","stem_images":["images/p.png"],""" +
                """"options":[{"key":"1","text":"x"},{"key":"2","text":"y"}],"correct":"1"}"""
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("bank.json"))
            z.write("""{"schema_version":"1","source_file":"a","questions":[$q]}""".toByteArray())
            z.putNextEntry(ZipEntry("images/p.png"))
            z.write(byteArrayOf(1, 2, 3))
        }
        return out.toByteArray()
    }

    private fun backup(s: ExamStore) = ByteArrayOutputStream().also { s.backup(it) }.toByteArray()

    @Test fun restoreIntoEmptyStoreAndKeepNewerData() {
        val first = ExamStore(tmp.newFolder())
        first.importZip(bank().inputStream(), asExam = false)
        val done = first.build("done", mapOf("Neuro" to (null to 1)), null)
        first.submit(done.id)
        val open = first.build("open", mapOf("Neuro" to (null to 1)), 10)
        val zip = backup(first)

        val dir = tmp.newFolder()
        ExamStore(dir).restore(zip.inputStream())
        val second = ExamStore(dir)
        assertEquals(first.exams(), second.exams())
        assertEquals(first.available(), second.available())
        assertEquals(first.bankSize(), second.bankSize())
        assertArrayEquals(byteArrayOf(1, 2, 3), second.image("images/p.png").readBytes())

        second.submit(open.id)
        val extra = second.build("extra", mapOf("Neuro" to (null to 1)), null)
        second.restore(zip.inputStream())
        assertEquals(listOf(done.id, open.id, extra.id), second.exams().map { it.id })
        assertEquals(true, second.exam(open.id)?.submittedAt != null)
    }
}
