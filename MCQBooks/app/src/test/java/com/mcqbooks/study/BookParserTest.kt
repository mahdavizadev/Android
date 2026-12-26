package com.mcqbooks.study

import com.mcqbooks.study.data.parse.BookParser
import com.mcqbooks.study.data.parse.ParseResult
import com.mcqbooks.study.data.parse.ParsedBook
import com.mcqbooks.study.data.repo.NormBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookParserTest {

    private fun parseOk(json: String): ParsedBook =
        (BookParser.parse(json, "Folder") as ParseResult.Success).book

    @Test
    fun parsesACompleteBook() {
        val book = parseOk(
            """
            {"format": 1, "book": "ریه", "style": "pill", "extra": {"a": 1},
             "questions": [{"id": "ch01_q001", "chapter": 1, "number": 1,
               "image": "images/ch01_q001.webp", "answer": "ب",
               "answer_image": "images/ch01_q001_a.webp",
               "flags": ["very tall"], "source": [1, 2]}]}
            """,
        )

        assertEquals("ریه", book.name)
        val question = book.questions.single()
        assertEquals("ب", question.answer)
        assertEquals("images/ch01_q001_a.webp", question.answerImage)
        assertEquals(listOf("very tall"), question.flags)
    }

    @Test
    fun toleratesNullAndMissingFields() {
        val book = parseOk(
            """
            {"format": 1, "questions": [
              {"id": "a", "answer": null, "answer_image": null},
              {"id": "b"}
            ]}
            """,
        )

        assertEquals("Folder", book.name)
        assertEquals(2, book.questions.size)
        book.questions.forEach {
            assertNull(it.answer)
            assertNull(it.answerImage)
            assertNull(it.image)
            assertEquals(0, it.chapter)
            assertTrue(it.flags.isEmpty())
        }
    }

    @Test
    fun keepsNumericAnswersAsText() {
        val book = parseOk("""{"format": 1, "questions": [{"id": "a", "answer": 2}]}""")

        assertEquals("2", book.questions.single().answer)
    }

    @Test
    fun skipsEntriesWithoutIdAndDuplicates() {
        val book = parseOk(
            """{"format": 1, "questions": [{}, 5, {"id": "a"}, {"id": "a"},
                {"chapter": 2, "number": 3}]}""",
        )

        assertEquals(listOf("a", "ch2_q3"), book.questions.map { it.id })
        assertEquals(3, book.skipped)
    }

    @Test
    fun rejectsPathsOutsideTheBook() {
        val book = parseOk("""{"format": 1, "questions": [{"id": "a", "image": "../x.webp"}]}""")

        assertNull(book.questions.single().image)
    }

    @Test
    fun acceptsAnEmptyBook() {
        assertTrue(parseOk("""{"format": 1, "questions": []}""").questions.isEmpty())
    }

    @Test
    fun reportsWrongOrMissingFormat() {
        val wrong = BookParser.parse("""{"format": 3, "questions": []}""", "x")
        val missing = BookParser.parse("""{"questions": []}""", "x")

        assertEquals(ParseResult.UnsupportedFormat("3"), wrong)
        assertEquals(ParseResult.UnsupportedFormat("missing"), missing)
    }

    @Test
    fun reportsBrokenJson() {
        assertTrue(BookParser.parse("{not json", "x") is ParseResult.Invalid)
        assertTrue(BookParser.parse("[1, 2]", "x") is ParseResult.Invalid)
    }

    @Test
    fun formatOneHasListIndexSortKeyAndNoPage() {
        val book = parseOk("""{"format": 1, "questions": [{"id": "a"}, {"id": "b", "source": [1, 2]}]}""")

        assertEquals(1, book.format)
        assertEquals(listOf(0L, 1L), book.questions.map { it.sortKey })
        assertTrue(book.questions.all { it.page == null && it.box == null && it.legacyId == null })
    }

    @Test
    fun parsesFormatTwo() {
        val book = parseOk(
            """
            {"format": 2, "book": "B", "style": "boxes", "unknown": true,
             "pages": [{"name": "p0001", "chapter": 0}, {"name": "p0002", "chapter": 1}, 7],
             "chapters": {"1": {"preview": "images/ch01_preview.webp", "page": 1}, "x": {}},
             "questions": [
               {"id": "p0001_1_0412", "legacy_id": "ch01_q003", "chapter": 9, "number": 3,
                "image": "images/p0001_1_0412.webp", "answer": "ب",
                "source": [{"page": "p0002", "page_index": 1, "box": [0.1, 0.4, 0.45, 0.6]}],
                "origin": "auto", "flags": []}
             ],
             "skipped": [{"reason": "r"}]}
            """,
        )

        assertEquals(2, book.format)
        assertEquals(3, book.pages.size)
        assertEquals(1, book.pages[1].chapter)
        assertEquals(0, book.pages[2].chapter)
        assertEquals(listOf(1), book.chapters.map { it.chapter })
        assertEquals("images/ch01_preview.webp", book.chapters.single().preview)
        assertEquals(1, book.chapters.single().page)
        val q = book.questions.single()
        assertEquals(100000L + 10000L + 412L, q.sortKey)
        assertEquals(1, q.page)
        assertEquals(NormBox(0.1f, 0.4f, 0.45f, 0.6f), q.box)
        assertEquals("ch01_q003", q.legacyId)
        // The chapter of a question is the chapter of its page.
        assertEquals(1, q.chapter)
        assertEquals("ب", q.answer)
    }

    @Test
    fun formatTwoWithoutSourceTakesPageAndKeyFromTheId() {
        val book = parseOk(
            """{"format": 2, "pages": [{"name": "a", "chapter": 2}],
                "questions": [{"id": "p0000_0_0100"}]}""",
        )
        val q = book.questions.single()

        assertEquals(0, q.page)
        assertEquals(100L, q.sortKey)
        assertEquals(2, q.chapter)
    }
}
