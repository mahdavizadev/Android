package com.mcqbooks.study

import com.mcqbooks.study.data.exam.ExamStore
import com.mcqbooks.study.data.exam.Score
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExamStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zip(stem: String = "s", prefix: String = "a"): java.io.InputStream {
        val qs = (1..5).joinToString(",") { n ->
            val correct = if (n == 5) "null" else "1"
            """{"id":"$prefix-$n","number":$n,"subject":"Surgery","topic":"t","stem":"$stem","options":[{"key":1,"text":"x"},{"key":2,"text":"y"}],"correct":$correct}"""
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry("bank.json"))
            it.write("""{"schema_version":1,"source_file":"$prefix.pdf","expected_count":5,"questions":[$qs]}""".toByteArray())
        }
        return out.toByteArray().inputStream()
    }

    @Test fun importSelectionAndHistory() {
        val dir = tmp.newFolder()
        val store = ExamStore(dir)
        assertEquals(mapOf("Surgery" to 5), store.importZip(zip(), false).perSubject)
        assertEquals(4, store.available().size) // the null answer is excluded
        val first = store.build("1", mapOf("Surgery" to (null to 2)), null)
        val second = store.build("2", mapOf("Surgery" to ("t" to 2)), 10)
        assertTrue(first.ids.intersect(second.ids.toSet()).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { store.build("3", mapOf("Surgery" to (null to 1)), null) }
        store.delete(second.id)
        assertEquals(2, store.available().size)
        store.submit(first.id)
        store.importZip(zip("new"), false)
        val reopened = ExamStore(dir)
        assertEquals(2, reopened.available().size) // history kept, nothing duplicated
        assertEquals("new", reopened.question("a-1")!!.stem)
        reopened.reset("Surgery")
        assertEquals(4, reopened.available().size)
    }

    @Test fun readyExamStaysOutOfThePool() {
        val store = ExamStore(tmp.newFolder())
        store.importZip(zip(prefix = "e"), true)
        store.importZip(zip(prefix = "e"), true)
        assertEquals(1, store.exams().size)
        assertEquals(4, store.exams().single().ids.size)
        assertTrue(store.available().isEmpty())
    }

    @Test fun singleSubjectExamTakesAllUnused() {
        val store = ExamStore(tmp.newFolder())
        store.importZip(zip(), false)
        val first = store.build("x", mapOf("Surgery" to (null to 1)), null)
        val single = store.single("Surgery").single()
        assertEquals("Surgery-single", single.name)
        assertEquals(3, single.ids.size)
        assertFalse(first.ids.single() in single.ids)
        assertTrue(store.single("Surgery").isEmpty())
    }

    @Test fun quickExams() {
        val store = ExamStore(tmp.newFolder())
        store.importZip(zip(), false)
        assertEquals(2, store.mix(2).ids.size)
        val parts = store.single("Surgery", 1)
        assertEquals(listOf("Surgery-single 1/2", "Surgery-single 2/2"), parts.map { it.name })
        assertTrue(store.available().isEmpty())
        assertTrue(store.single("Surgery", null).isEmpty())
        store.submit(parts[0].id) // left blank, so it counts as a mistake
        assertEquals(parts[0].ids, store.reviewMissed()!!.ids)
    }

    @Test fun negativeMarking() {
        val store = ExamStore(tmp.newFolder())
        store.importZip(zip(), false)
        val exam = store.build("x", mapOf("Surgery" to (null to 4)), null)
        val done = exam.copy(answers = mapOf(exam.ids[0] to 1, exam.ids[1] to 2))
        assertEquals(Score(1, 1, 2), store.score(done))
        assertEquals((1 - 1 / 3.0) / 4 * 100, store.score(done).percent, 1e-9)
        assertEquals(listOf(exam.ids[1]), store.retake(done, true)!!.ids)
    }
}
