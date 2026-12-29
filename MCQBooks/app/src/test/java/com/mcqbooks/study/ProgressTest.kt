package com.mcqbooks.study

import com.mcqbooks.study.data.db.BookEntity
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.progress.ProgressBook
import com.mcqbooks.study.data.progress.ProgressEntry
import com.mcqbooks.study.data.progress.RoundProgress
import com.mcqbooks.study.data.progress.VisitProgress
import com.mcqbooks.study.data.progress.StarProgress
import com.mcqbooks.study.data.progress.ProgressParse
import com.mcqbooks.study.data.db.ChapterMetaEntity
import com.mcqbooks.study.data.progress.mergeChapterMeta
import com.mcqbooks.study.data.progress.mergeProgress
import com.mcqbooks.study.data.progress.mergeRemoved
import com.mcqbooks.study.data.progress.parseProgress
import com.mcqbooks.study.data.progress.progressBooksOf
import com.mcqbooks.study.data.progress.progressToJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    private fun question(
        bookId: Long,
        id: String,
        starred: Boolean = false,
        seen: Boolean = false,
        lastSeenAt: Long? = null,
    ) = QuestionEntity(
        bookId = bookId,
        questionId = id,
        chapter = 1,
        number = 1,
        position = 0,
        imagePath = null,
        answerLabel = null,
        answerImagePath = null,
        flagsJson = "[]",
        starred = starred,
        seen = seen,
        lastSeenAt = lastSeenAt,
    )

    private fun book(id: Long, name: String) =
        BookEntity(id = id, name = name, style = null, dirName = name, importedAt = 0)

    @Test
    fun exportKeepsOnlyQuestionsWithProgress() {
        val books = listOf(book(1, "ریه"), book(2, "Empty"))
        val rows = listOf(
            question(1, "a", starred = true),
            question(1, "b"),
            question(1, "c", seen = true, lastSeenAt = 5),
        )

        val result = progressBooksOf(books, rows)

        assertEquals(listOf("ریه"), result.map { it.name })
        assertEquals(listOf("a", "c"), result.single().entries.map { it.id })
    }

    @Test
    fun fileRoundTripsWithPersianNames() {
        val books = listOf(
            ProgressBook(
                "ریه",
                listOf(
                    ProgressEntry("ch01_q001", starred = true, seen = false, lastSeenAt = null),
                    ProgressEntry("با \"نقل\"", starred = false, seen = true, lastSeenAt = 99L),
                ),
            ),
        )

        val parsed = parseProgress(progressToJson(books, exportedAt = 1000L))

        assertEquals(ProgressParse.Success(books), parsed)
    }


    @Test
    fun backupRoundTripsRoundScopeVisitsAndStarRemovalHistory() {
        val books = listOf(
            ProgressBook(
                name = "A",
                entries = emptyList(),
                rounds = listOf(RoundProgress(2, listOf("a", "b"), 100, 200)),
                visits = listOf(VisitProgress(2, "a", 150)),
                starEvents = listOf(
                    StarProgress(1, "a", true, 110),
                    StarProgress(2, "a", true, 160),
                    StarProgress(3, "a", false, 210),
                ),
            ),
        )
        val parsed = parseProgress(progressToJson(books, 300))
        assertEquals(ProgressParse.Success(books), parsed)
    }

    @Test
    fun backupIncludesEditedTextSourceAndLocalReimportOverrides() {
        val books = listOf(
            ProgressBook(
                name = "GI",
                entries = emptyList(),
                textSourceJson = """{"questions":[{"qid":"GI-C01-Q001","question":"edited"}],"answers":[],"manifest":{"schema_version":1}}""",
                localTextEditsJson = """{"format":1,"edits":[{"qid":"GI-C01-Q001","question":"edited"}],"deleted":["GI-C01-Q002"]}""",
                textExpectedCounts = mapOf(1 to 12, 2 to 0),
                manualExpectedCounts = mapOf(1 to 14, 2 to null),
            ),
        )
        val parsed = parseProgress(progressToJson(books, 400))
        assertEquals(ProgressParse.Success(books), parsed)
    }

    @Test
    fun rejectsBrokenOrForeignFiles() {
        assertTrue(parseProgress("not json") is ProgressParse.Invalid)
        assertTrue(parseProgress("[1]") is ProgressParse.Invalid)
        assertTrue(parseProgress("""{"format": 2, "books": []}""") is ProgressParse.Invalid)
        assertTrue(parseProgress("""{"format": 1}""") is ProgressParse.Invalid)
    }

    @Test
    fun toleratesMissingFieldsInsideTheFile() {
        val json = """
            {"format": 1, "books": [
              {"book": "A", "questions": [
                {"id": "x"}, {"starred": true}, 7,
                {"id": "y", "starred": true, "seen": "yes", "lastSeenAt": "oops"}
              ]},
              {"questions": []},
              3
            ]}
        """
        val parsed = parseProgress(json) as ProgressParse.Success

        assertEquals(1, parsed.books.size)
        assertEquals(listOf("x", "y"), parsed.books.single().entries.map { it.id })
        val y = parsed.books.single().entries[1]
        assertTrue(y.starred)
        assertFalse(y.seen)
        assertNull(y.lastSeenAt)
    }

    @Test
    fun mergeOnlyAddsAndIgnoresUnknownIds() {
        val existing = listOf(
            question(1, "a", starred = true),
            question(1, "b", seen = true, lastSeenAt = 10),
            question(1, "c"),
        )
        val entries = listOf(
            ProgressEntry("a", starred = false, seen = true, lastSeenAt = 20),
            ProgressEntry("b", starred = true, seen = false, lastSeenAt = 5),
            ProgressEntry("zzz", starred = true, seen = true, lastSeenAt = 1),
        )

        val changed = mergeProgress(existing, entries).associateBy { it.questionId }

        assertEquals(setOf("a", "b"), changed.keys)
        val a = changed.getValue("a")
        assertTrue(a.starred)
        assertTrue(a.seen)
        assertEquals(1, a.starHits)
        assertEquals(1, a.seenCount)
        assertEquals(20L, a.lastSeenAt)
        val b = changed.getValue("b")
        assertTrue(b.starred)
        assertTrue(b.seen)
        assertEquals(10L, b.lastSeenAt)
    }

    @Test
    fun loadingTheSameProgressTwiceChangesNothing() {
        val existing = listOf(question(1, "a", starred = true, seen = true, lastSeenAt = 3).copy(starHits = 1, seenCount = 1))
        val entries = listOf(ProgressEntry("a", starred = true, seen = true, lastSeenAt = 3))

        assertTrue(mergeProgress(existing, entries).isEmpty())
    }

    @Test
    fun backupCarriesRemovedIdsTotalsAndVerifiedChapters() {
        val books = listOf(book(1, "A"))
        val rows = listOf(
            question(1, "a", starred = true),
            question(1, "r").copy(removed = true),
        )
        val metas = listOf(
            ChapterMetaEntity(1, 2, actualCount = 40, forcedVerified = false),
            ChapterMetaEntity(1, 3, actualCount = null, forcedVerified = true),
            ChapterMetaEntity(1, 4),
        )

        val exported = progressBooksOf(books, rows, metas)
        val parsed = parseProgress(progressToJson(exported, exportedAt = 7L))

        assertEquals(ProgressParse.Success(exported), parsed)
        val single = exported.single()
        assertEquals(listOf("r"), single.removed)
        assertEquals(mapOf(2 to 40), single.actualCounts)
        assertEquals(setOf(3), single.forcedVerified)
        assertEquals(listOf("a"), single.entries.map { it.id })
    }

    @Test
    fun aBookWithOnlyRemovedQuestionsIsStillExported() {
        val result = progressBooksOf(listOf(book(1, "A")), listOf(question(1, "r").copy(removed = true)))

        assertEquals(1, result.size)
    }

    @Test
    fun oldFilesWithoutTheExtrasStillImport() {
        val parsed = parseProgress("""{"format": 1, "books": [{"book": "A", "questions": [{"id": "x", "starred": true}]}]}""")
            as ProgressParse.Success
        val b = parsed.books.single()

        assertTrue(b.removed.isEmpty())
        assertTrue(b.actualCounts.isEmpty())
        assertTrue(b.forcedVerified.isEmpty())
    }

    @Test
    fun importMarksRemovedWithoutRestoringOrDeleting() {
        val existing = listOf(question(1, "a"), question(1, "b").copy(removed = true), question(1, "c"))

        val changed = mergeRemoved(existing, listOf("a", "b", "zzz"))

        assertEquals(listOf("a"), changed.map { it.questionId })
        assertTrue(changed.single().removed)
        assertTrue(mergeRemoved(existing, emptyList()).isEmpty())
    }

    @Test
    fun importNeverOverwritesATypedTotalOrSwitchesVerifiedOff() {
        val existing = listOf(
            ChapterMetaEntity(1, 1, actualCount = 30, forcedVerified = true),
            ChapterMetaEntity(1, 2),
        )

        val changed = mergeChapterMeta(1, existing, mapOf(1 to 99, 2 to 12, 5 to 7), emptySet()).associateBy { it.chapter }

        assertEquals(setOf(2, 5), changed.keys)
        assertEquals(12, changed.getValue(2).actualCount)
        assertEquals(7, changed.getValue(5).actualCount)
        assertTrue(mergeChapterMeta(1, existing, mapOf(1 to 99), emptySet()).isEmpty())
    }

    @Test
    fun answeredCountsAreExportedEvenWithoutStarOrSeenAndTheHigherOneWins() {
        val rows = listOf(question(1, "a").copy(seenCount = 3), question(1, "b"))
        val books = progressBooksOf(listOf(BookEntity(1, "Book", null, "book", 0)), rows)
        val text = progressToJson(books, 1)
        val restored = (parseProgress(text) as ProgressParse.Success).books.single()
        assertEquals(listOf("a"), restored.entries.map { it.id })
        assertEquals(3, restored.entries.single().answered)

        val fresh = mergeProgress(listOf(question(1, "a")), restored.entries).single()
        assertEquals(3, fresh.seenCount)
        assertTrue(fresh.seen)

        val higher = listOf(question(1, "a", seen = true).copy(seenCount = 5))
        assertTrue(mergeProgress(higher, restored.entries).isEmpty())
    }
}
