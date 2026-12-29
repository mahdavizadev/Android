package com.mcqbooks.study.data.db

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Builds a database exactly as version 10 (app 1.7.0) left it, then opens it with the current
 * code. Room checks every table on open, and the assertions check that nothing was lost.
 */
@RunWith(AndroidJUnit4::class)
class UpgradeInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "upgrade-test.db"

    @Before fun clean() { context.deleteDatabase(name) }
    @After fun remove() { context.deleteDatabase(name) }

    @Test
    fun upgradeFromVersion10KeepsData() = runBlocking {
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            VERSION_10_SCHEMA.forEach(db::execSQL)
            VERSION_10_ROWS.forEach(db::execSQL)
            db.version = 10
        }

        val database = AppDatabase.create(context, name)
        try {
            val rows = database.questionDao().allForBook(1).associateBy { it.questionId }
            // Seen without a count, a count without seen, a round visit only, and never seen.
            assertEquals(1, rows.getValue("seenOnly").seenCount)
            assertEquals(3, rows.getValue("counted").seenCount)
            assertEquals(true, rows.getValue("counted").seen)
            assertEquals(1, rows.getValue("visitedOnly").seenCount)
            assertEquals(true, rows.getValue("visitedOnly").seen)
            assertEquals(0, rows.getValue("never").seenCount)
            assertEquals(false, rows.getValue("never").seen)
            assertEquals(true, rows.getValue("counted").starred)
            assertEquals(2, rows.getValue("counted").starHits)

            val session = database.sessionStateDao().find(1, "c=1")!!
            assertEquals("[\"never\"]", session.questionIds)
            assertEquals("", session.answeredIds)
            assertEquals(1, database.factsDao().allFacts().size)
            // An existing ✓ becomes a round 2 mark (M11 to M12).
            assertEquals(listOf(FactStudiedEntity("f1", 9L, 2)), database.factsDao().allStudied())
        } finally {
            database.close()
        }
    }
}

private val VERSION_10_SCHEMA = listOf(
    "CREATE TABLE books (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, style TEXT, dirName TEXT NOT NULL, importedAt INTEGER NOT NULL, sourceKind TEXT NOT NULL DEFAULT 'NONE', sourcePath TEXT, pageCount INTEGER NOT NULL DEFAULT 0, pagesJson TEXT NOT NULL DEFAULT '[]')",
    "CREATE UNIQUE INDEX index_books_name ON books (name)",
    "CREATE TABLE questions (bookId INTEGER NOT NULL, questionId TEXT NOT NULL, chapter INTEGER NOT NULL, number INTEGER NOT NULL, position INTEGER NOT NULL, imagePath TEXT, answerLabel TEXT, answerImagePath TEXT, flagsJson TEXT NOT NULL, starred INTEGER NOT NULL, seen INTEGER NOT NULL, lastSeenAt INTEGER, sortKey INTEGER NOT NULL DEFAULT 0, removed INTEGER NOT NULL DEFAULT 0, origin TEXT NOT NULL DEFAULT 'auto', legacyId TEXT, page INTEGER, boxJson TEXT, starHits INTEGER NOT NULL DEFAULT 0, seenCount INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(bookId, questionId), FOREIGN KEY(bookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
    "CREATE TABLE chapter_meta (bookId INTEGER NOT NULL, chapter INTEGER NOT NULL, actualCount INTEGER, forcedVerified INTEGER NOT NULL DEFAULT 0, previewPath TEXT, firstPage INTEGER, PRIMARY KEY(bookId, chapter), FOREIGN KEY(bookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
    "CREATE TABLE session_state (bookId INTEGER NOT NULL, mode TEXT NOT NULL, shuffled INTEGER NOT NULL, seed INTEGER NOT NULL, `index` INTEGER NOT NULL, questionId TEXT, chapters TEXT NOT NULL, updatedAt INTEGER NOT NULL, questionIds TEXT NOT NULL DEFAULT '', PRIMARY KEY(bookId, mode), FOREIGN KEY(bookId) REFERENCES books(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
    "CREATE TABLE study_rounds (bookId INTEGER NOT NULL, roundNumber INTEGER NOT NULL, scopeQuestionIds TEXT NOT NULL DEFAULT '[]', startedAt INTEGER NOT NULL, completedAt INTEGER, PRIMARY KEY(bookId, roundNumber))",
    "CREATE INDEX index_study_rounds_bookId ON study_rounds (bookId)",
    "CREATE TABLE round_visits (bookId INTEGER NOT NULL, roundNumber INTEGER NOT NULL, questionId TEXT NOT NULL, visitedAt INTEGER NOT NULL, PRIMARY KEY(bookId, roundNumber, questionId))",
    "CREATE INDEX index_round_visits_bookId_roundNumber ON round_visits (bookId, roundNumber)",
    "CREATE TABLE star_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, bookId INTEGER NOT NULL, questionId TEXT NOT NULL, roundNumber INTEGER NOT NULL, starred INTEGER NOT NULL, changedAt INTEGER NOT NULL)",
    "CREATE INDEX index_star_events_bookId_questionId_roundNumber ON star_events (bookId, questionId, roundNumber)",
    "CREATE TABLE facts (id TEXT NOT NULL, book TEXT NOT NULL, topic TEXT NOT NULL, page INTEGER NOT NULL, text TEXT NOT NULL, stars INTEGER NOT NULL, type TEXT NOT NULL, drugs TEXT NOT NULL, tableName TEXT NOT NULL, rowName TEXT NOT NULL, colName TEXT NOT NULL, final70 INTEGER NOT NULL, mine INTEGER NOT NULL, q INTEGER, image TEXT, overridesJson TEXT NOT NULL, deleted INTEGER NOT NULL, sortOrder INTEGER NOT NULL, importedAt INTEGER NOT NULL, chapter INTEGER NOT NULL DEFAULT 0, chapterTitle TEXT NOT NULL DEFAULT '', PRIMARY KEY(id))",
    "CREATE TABLE facts_rounds (roundNumber INTEGER NOT NULL, startedAt INTEGER NOT NULL, PRIMARY KEY(roundNumber))",
    "CREATE TABLE facts_topic_state (roundNumber INTEGER NOT NULL, book TEXT NOT NULL, topic TEXT NOT NULL, done INTEGER NOT NULL, updatedAt INTEGER NOT NULL, chapter INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(roundNumber, book, chapter, topic))",
    "CREATE TABLE facts_forgot (factId TEXT NOT NULL, markedAt INTEGER NOT NULL, PRIMARY KEY(factId))",
    "CREATE TABLE facts_meta (`key` TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(`key`))",
    "CREATE TABLE facts_hard (factId TEXT NOT NULL, roundNumber INTEGER NOT NULL, markedAt INTEGER NOT NULL, PRIMARY KEY(factId, roundNumber))",
    "CREATE INDEX index_facts_hard_roundNumber ON facts_hard (roundNumber)",
    "CREATE TABLE facts_chapter_state (roundNumber INTEGER NOT NULL, book TEXT NOT NULL, chapter INTEGER NOT NULL, done INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(roundNumber, book, chapter))",
    "CREATE TABLE facts_read_progress (book TEXT NOT NULL, lastReadSortOrder INTEGER NOT NULL, lastReadFactId TEXT, updatedAt INTEGER NOT NULL, PRIMARY KEY(book))",
    "CREATE TABLE facts_studied (factId TEXT NOT NULL, markedAt INTEGER NOT NULL, PRIMARY KEY(factId))",
)

private val VERSION_10_ROWS = listOf(
    "INSERT INTO books (id, name, dirName, importedAt) VALUES (1, 'Book', 'book', 0)",
    "INSERT INTO questions (bookId, questionId, chapter, number, position, flagsJson, starred, seen, starHits, seenCount) VALUES (1, 'seenOnly', 1, 1, 0, '[]', 0, 1, 0, 0)",
    "INSERT INTO questions (bookId, questionId, chapter, number, position, flagsJson, starred, seen, starHits, seenCount) VALUES (1, 'counted', 1, 2, 1, '[]', 1, 0, 2, 3)",
    "INSERT INTO questions (bookId, questionId, chapter, number, position, flagsJson, starred, seen, starHits, seenCount) VALUES (1, 'visitedOnly', 1, 3, 2, '[]', 0, 0, 0, 0)",
    "INSERT INTO questions (bookId, questionId, chapter, number, position, flagsJson, starred, seen, starHits, seenCount) VALUES (1, 'never', 1, 4, 3, '[]', 0, 0, 0, 0)",
    "INSERT INTO round_visits (bookId, roundNumber, questionId, visitedAt) VALUES (1, 1, 'visitedOnly', 5)",
    "INSERT INTO session_state (bookId, mode, shuffled, seed, `index`, chapters, updatedAt, questionIds) VALUES (1, 'c=1', 0, 0, 0, '1', 1, '[\"never\"]')",
    "INSERT INTO facts (id, book, topic, page, text, stars, type, drugs, tableName, rowName, colName, final70, mine, overridesJson, deleted, sortOrder, importedAt) VALUES ('f1', 'Book', 'Topic', 1, 'Text', 2, '', '', '', '', '', 1, 0, '{}', 0, 1, 0)",
    "INSERT INTO facts_studied (factId, markedAt) VALUES ('f1', 9)",
)
