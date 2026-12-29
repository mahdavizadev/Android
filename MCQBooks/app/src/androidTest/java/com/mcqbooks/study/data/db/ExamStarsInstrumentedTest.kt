package com.mcqbooks.study.data.db

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mcqbooks.study.data.exam.ExamStars
import com.mcqbooks.study.data.exam.Q
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExamStarsInstrumentedTest {
    @Test
    fun starCopiesQuestionIntoTheChosenBook() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "stars-test.db"
        context.deleteDatabase(name)
        val db = AppDatabase.create(context, name)
        val dir = File(context.cacheDir, "stars-test")
        try {
            val book = db.bookDao().insert(BookEntity(name = "B", style = null, dirName = "b", importedAt = 0))
            val stars = ExamStars(db, dir) { File(dir, it) }
            val q = Q("1-001", 1, "S", "t", "متن test", emptyList(), listOf(1 to "a", 2 to "b"), 2, "why", emptyList(), "")
            stars.set(book, q, true)
            stars.set(book, q, true)
            val row = db.questionDao().allForBook(book).single()
            assertTrue(row.starred)
            assertEquals(1, row.starHits)
            assertEquals("2", row.answerLabel)
            assertTrue(File(dir, "b/" + row.imagePath).length() > 0)
            stars.set(book, q, false)
            assertEquals(emptySet<Long>(), stars.starredIn(q))
        } finally {
            db.close()
            context.deleteDatabase(name)
            dir.deleteRecursively()
        }
    }
}
