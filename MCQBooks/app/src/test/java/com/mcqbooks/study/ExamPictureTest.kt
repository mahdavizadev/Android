package com.mcqbooks.study

import com.mcqbooks.study.data.exam.ExamStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import org.junit.Assert.assertEquals
import org.junit.Test

class ExamPictureTest {
    private fun store() = ExamStore(createTempDirectory("exam").toFile())

    private fun bank(id: String, picture: String?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun add(name: String, text: String) {
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
            }
            add("bank.json", """{"schema_version":"1","source_file":"$id","questions":[{"id":"$id","number":"1",
                "subject":"S","stem":"Q","stem_images":["images/p.png"],"correct":"1",
                "options":[{"key":"1","text":"a"},{"key":"2","text":"b"}]}]}""")
            if (picture != null) add("images/p.png", picture)
        }
        return out.toByteArray()
    }

    private fun ExamStore.load(id: String, picture: String?) = importZip(ByteArrayInputStream(bank(id, picture)), false)
    private fun ExamStore.picture(id: String) = image(question(id)!!.stemImages.single()).readText()

    @Test
    fun banksWithTheSamePictureNameKeepTheirOwnPictures() {
        val store = store()
        store.load("a", "first")
        store.load("b", "second")
        store.load("b", "second")
        store.load("b", null)
        assertEquals("first", store.picture("a"))
        assertEquals("second", store.picture("b"))
    }

    @Test
    fun restoringDoesNotBorrowAnotherPicture() {
        val old = store().apply { load("a", "first") }
        val backup = ByteArrayOutputStream().also { old.backup(it) }.toByteArray()
        val phone = store().apply { load("b", "second") }
        phone.restore(ByteArrayInputStream(backup))
        assertEquals("first", phone.picture("a"))
        assertEquals("second", phone.picture("b"))
    }
}
