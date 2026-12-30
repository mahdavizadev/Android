package com.mcqbooks.study.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** One row of the library screen. Removed questions are not counted. */
data class BookSummary(
    val id: Long,
    val name: String,
    val total: Int,
    val starred: Int,
    val seen: Int,
)

/** Library row with the extra fields of database version 3. */
data class LibraryBookRow(
    val id: Long,
    val name: String,
    val dirName: String,
    val sourceKind: String,
    val style: String?,
    val total: Int,
    val starred: Int,
    val seen: Int,
    val missingAnswers: Int,
    val optionProblems: Int,
)

data class ChapterCountRow(val bookId: Long, val chapter: Int, val detected: Int)

@Dao
interface BookDao {
    @Query(
        """
        SELECT b.id AS id, b.name AS name,
               COUNT(q.questionId) AS total,
               COALESCE(SUM(q.starred), 0) AS starred,
               COALESCE(SUM(q.seen), 0) AS seen
        FROM books b LEFT JOIN questions q ON q.bookId = b.id AND q.removed = 0
        GROUP BY b.id
        ORDER BY b.name COLLATE NOCASE
        """,
    )
    fun observeSummaries(): Flow<List<BookSummary>>

    @Query(
        """
        SELECT b.id AS id, b.name AS name, b.dirName AS dirName, b.sourceKind AS sourceKind, b.style AS style,
               COUNT(q.questionId) AS total,
               COALESCE(SUM(q.starred), 0) AS starred,
               COALESCE(SUM(q.seen), 0) AS seen,
               COALESCE(SUM(CASE WHEN q.answerLabel IS NULL AND q.answerImagePath IS NULL THEN 1 ELSE 0 END), 0) AS missingAnswers,
               COALESCE(SUM(CASE WHEN q.flagsJson LIKE '%options<4%' OR q.flagsJson LIKE '%option_problem%' THEN 1 ELSE 0 END), 0) AS optionProblems
        FROM books b LEFT JOIN questions q ON q.bookId = b.id AND q.removed = 0
        GROUP BY b.id
        ORDER BY b.name COLLATE NOCASE
        """,
    )
    fun observeLibraryRows(): Flow<List<LibraryBookRow>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun findById(id: Long): BookEntity?

    /** Rename display name only; preserve ID, folder, questions and progress. */
    @Query("UPDATE books SET name = :newName WHERE id = :id")
    suspend fun renameBook(id: Long, newName: String): Int

    @Query("SELECT * FROM books WHERE name = :name LIMIT 1")
    suspend fun findByName(name: String): BookEntity?

    @Query("SELECT dirName FROM books")
    suspend fun dirNames(): List<String>

    @Query("SELECT * FROM books")
    suspend fun all(): List<BookEntity>

    @Query("DELETE FROM books WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert
    suspend fun insert(book: BookEntity): Long

    @Update
    suspend fun update(book: BookEntity)
}

@Dao
interface QuestionDao {
    /** Non-removed questions only: this feeds study, browse and sessions. */
    @Query(
        "SELECT * FROM questions WHERE bookId = :bookId AND removed = 0 " +
            "ORDER BY chapter, number, position",
    )
    suspend fun forBook(bookId: Long): List<QuestionEntity>

    @Query(
        "SELECT * FROM questions WHERE bookId = :bookId AND removed = 0 " +
            "ORDER BY chapter, number, position",
    )
    fun observeForBook(bookId: Long): Flow<List<QuestionEntity>>

    /** Every row of the book, removed ones included, in reading order. */
    @Query("SELECT * FROM questions WHERE bookId = :bookId ORDER BY sortKey, questionId")
    suspend fun allForBook(bookId: Long): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE bookId = :bookId ORDER BY sortKey, questionId")
    fun observeAllForBook(bookId: Long): Flow<List<QuestionEntity>>

    @Query(
        "SELECT * FROM questions WHERE bookId = :bookId AND chapter = :chapter " +
            "AND (:includeRemoved = 1 OR removed = 0) ORDER BY sortKey, questionId",
    )
    fun observeChapter(bookId: Long, chapter: Int, includeRemoved: Boolean): Flow<List<QuestionEntity>>

    @Query(
        "SELECT * FROM questions WHERE bookId = :bookId AND page = :page ORDER BY sortKey, questionId",
    )
    fun observeOnPage(bookId: Long, page: Int): Flow<List<QuestionEntity>>

    @Query("SELECT bookId AS bookId, chapter AS chapter, COUNT(*) AS detected FROM questions WHERE removed = 0 GROUP BY bookId, chapter")
    fun observeChapterCounts(): Flow<List<ChapterCountRow>>

    @Query("SELECT * FROM questions WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun find(bookId: Long, questionId: String): QuestionEntity?

    @Query("UPDATE questions SET starred = :starred WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun setStarred(bookId: Long, questionId: String, starred: Boolean)

    @Query("UPDATE questions SET starred = 1, starHits = starHits + 1 WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun addStarHit(bookId: Long, questionId: String)

    @Query("UPDATE questions SET starred = 0 WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun clearStar(bookId: Long, questionId: String)

    @Query("UPDATE questions SET seen = 1, seenCount = seenCount + 1, lastSeenAt = :time WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun markSeen(bookId: Long, questionId: String, time: Long)

    @Query("UPDATE questions SET removed = :removed WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun setRemoved(bookId: Long, questionId: String, removed: Boolean)

    @Query("UPDATE questions SET answerLabel = :label, flagsJson = :flagsJson WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun setAnswerAndFlags(bookId: Long, questionId: String, label: String?, flagsJson: String)

    /** Questions whose answer the user chose. */
    @Query("SELECT * FROM questions WHERE flagsJson LIKE '%answer_user%'")
    suspend fun userAnswered(): List<QuestionEntity>

    @Query("UPDATE questions SET number = :number, position = :position WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun setNumbering(bookId: Long, questionId: String, number: Int, position: Int)

    @Query("UPDATE questions SET sortKey = :sortKey WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun setSortKey(bookId: Long, questionId: String, sortKey: Long)

    /** Only the rows that matter for a progress backup. */
    @Query("SELECT * FROM questions WHERE starred = 1 OR seen = 1 OR seenCount > 0")
    suspend fun withProgress(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE removed = 1")
    suspend fun removedRows(): List<QuestionEntity>

    @Query("DELETE FROM questions WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)

    @Query("DELETE FROM questions WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun deleteOne(bookId: Long, questionId: String)

    @Query("DELETE FROM questions WHERE bookId = :bookId AND questionId IN (:ids)")
    suspend fun deleteIds(bookId: Long, ids: List<String>)

    @Upsert
    suspend fun upsert(questions: List<QuestionEntity>)
}

@Dao
interface ChapterMetaDao {
    @Query("SELECT * FROM chapter_meta WHERE bookId = :bookId")
    suspend fun forBook(bookId: Long): List<ChapterMetaEntity>

    @Query("SELECT * FROM chapter_meta WHERE bookId = :bookId")
    fun observeForBook(bookId: Long): Flow<List<ChapterMetaEntity>>

    @Query("SELECT * FROM chapter_meta")
    fun observeAll(): Flow<List<ChapterMetaEntity>>

    @Query("SELECT * FROM chapter_meta")
    suspend fun all(): List<ChapterMetaEntity>

    @Query("SELECT * FROM chapter_meta WHERE bookId = :bookId AND chapter = :chapter")
    suspend fun find(bookId: Long, chapter: Int): ChapterMetaEntity?

    @Upsert
    suspend fun upsert(meta: ChapterMetaEntity)

    @Upsert
    suspend fun upsertAll(metas: List<ChapterMetaEntity>)
}

@Dao
interface SessionStateDao {
    @Query("SELECT * FROM session_state WHERE bookId = :bookId AND mode = :mode")
    suspend fun find(bookId: Long, mode: String): SessionStateEntity?

    /** The most recently used session for one chapter selection. */
    @Query("SELECT * FROM session_state WHERE bookId = :bookId AND chapters = :chapters ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latest(bookId: Long, chapters: String): SessionStateEntity?

    /** The most recently used session of a book, whatever its choices. */
    @Query("SELECT * FROM session_state WHERE bookId = :bookId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun latestForBook(bookId: Long): SessionStateEntity?

    @Query(
        "UPDATE session_state SET `index` = :index, questionId = :questionId, updatedAt = :time " +
            "WHERE bookId = :bookId AND mode = :mode AND updatedAt <= :time",
    )
    suspend fun updatePosition(bookId: Long, mode: String, index: Int, questionId: String, time: Long)

    @Query("DELETE FROM session_state WHERE bookId = :bookId")
    suspend fun deleteForBook(bookId: Long)

    @Query("UPDATE session_state SET answeredIds = :answeredIds WHERE bookId = :bookId AND mode = :mode")
    suspend fun setAnswered(bookId: Long, mode: String, answeredIds: String)

    @Upsert
    suspend fun upsert(state: SessionStateEntity)
}


@Dao
interface StudyRoundDao {
    @Query("SELECT * FROM study_rounds WHERE bookId = :bookId ORDER BY roundNumber DESC LIMIT 1")
    suspend fun latest(bookId: Long): StudyRoundEntity?

    @Query("SELECT * FROM study_rounds WHERE bookId = :bookId AND roundNumber = :roundNumber")
    suspend fun find(bookId: Long, roundNumber: Int): StudyRoundEntity?

    @Upsert
    suspend fun upsertRound(round: StudyRoundEntity)

    @Query("SELECT * FROM study_rounds")
    suspend fun allRounds(): List<StudyRoundEntity>

    @Query("SELECT * FROM round_visits")
    suspend fun allVisits(): List<RoundVisitEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertVisit(visit: RoundVisitEntity): Long

    @Query("SELECT questionId FROM round_visits WHERE bookId = :bookId AND roundNumber = :roundNumber")
    suspend fun visitedIds(bookId: Long, roundNumber: Int): List<String>

    @Query("SELECT COALESCE(MAX(roundNumber), 1) FROM study_rounds WHERE bookId = :bookId")
    fun observeRoundNumber(bookId: Long): Flow<Int>

    /** Ids answered in the book's current round. */
    @Query(
        "SELECT questionId FROM round_visits WHERE bookId = :bookId AND roundNumber = " +
            "(SELECT COALESCE(MAX(roundNumber), 1) FROM study_rounds WHERE bookId = :bookId)",
    )
    fun observeDoneIds(bookId: Long): Flow<List<String>>

    @Query("UPDATE OR IGNORE round_visits SET questionId = :newId WHERE bookId = :bookId AND questionId = :oldId")
    suspend fun renameVisits(bookId: Long, oldId: String, newId: String)

    @Query("UPDATE star_events SET questionId = :newId WHERE bookId = :bookId AND questionId = :oldId")
    suspend fun renameStarEvents(bookId: Long, oldId: String, newId: String)

    @Insert
    suspend fun insertStarEvent(event: StarEventEntity)

    @Query("SELECT COUNT(*) FROM star_events WHERE bookId = :bookId AND questionId = :questionId AND roundNumber = :roundNumber AND starred = :starred AND changedAt = :changedAt")
    suspend fun hasStarEvent(bookId: Long, questionId: String, roundNumber: Int, starred: Boolean, changedAt: Long): Int

    @Query("SELECT * FROM star_events")
    suspend fun allStarEvents(): List<StarEventEntity>

    @Query("SELECT * FROM star_events WHERE bookId = :bookId AND questionId = :questionId ORDER BY changedAt, id")
    suspend fun starHistory(bookId: Long, questionId: String): List<StarEventEntity>

    @Query("SELECT * FROM star_events WHERE bookId = :bookId ORDER BY changedAt, id")
    suspend fun allStarEvents(bookId: Long): List<StarEventEntity>

    @Query(
        "UPDATE questions SET " +
            "seenCount = MAX(seenCount, (SELECT COUNT(*) FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId)), " +
            "starHits = MAX(starHits, (SELECT COUNT(*) FROM star_events s WHERE s.bookId = questions.bookId AND s.questionId = questions.questionId AND s.starred = 1)), " +
            "lastSeenAt = CASE WHEN EXISTS (SELECT 1 FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId) " +
            "THEN MAX(COALESCE(lastSeenAt, 0), (SELECT MAX(v.visitedAt) FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId)) " +
            "ELSE lastSeenAt END, " +
            "seen = CASE WHEN seen = 1 OR seenCount > 0 OR EXISTS (SELECT 1 FROM round_visits v WHERE v.bookId = questions.bookId AND v.questionId = questions.questionId) THEN 1 ELSE 0 END " +
            "WHERE bookId = :bookId",
    )
    suspend fun reconcileHistoryCounters(bookId: Long)
}

@Dao
interface FactsDao {
    @Query("SELECT * FROM facts ORDER BY sortOrder, book COLLATE NOCASE, page, id")
    fun observeAllFacts(): Flow<List<FactEntity>>

    @Query("SELECT * FROM facts ORDER BY sortOrder, book COLLATE NOCASE, page, id")
    suspend fun allFacts(): List<FactEntity>

    /** Same rows as allFacts but image column forced null — for mark/order paths. */
    @Query("""
        SELECT id, book, topic, page, text, stars, type, drugs, tableName, rowName, colName,
               final70, mine, q, NULL AS image, overridesJson, deleted, sortOrder, importedAt,
               chapter, chapterTitle
        FROM facts
        ORDER BY sortOrder, book COLLATE NOCASE, page, id
        """)
    suspend fun allFactsWithoutImages(): List<FactEntity>

    @Query("SELECT MAX(sortOrder) FROM facts")
    suspend fun maxFactSortOrder(): Long?

    /** Bounded batch for streaming backups and PDF image retrieval. */
    @Query("SELECT * FROM facts ORDER BY sortOrder, book COLLATE NOCASE, page, id LIMIT :limit OFFSET :offset")
    suspend fun factsBatch(limit: Int, offset: Int): List<FactEntity>

    @Query("SELECT * FROM facts WHERE id = :id LIMIT 1")
    suspend fun findFact(id: String): FactEntity?

    @Upsert
    suspend fun upsertFacts(rows: List<FactEntity>)

    @Upsert
    suspend fun upsertFact(row: FactEntity)

    @Query("DELETE FROM facts")
    suspend fun clearFacts()

    @Query("SELECT * FROM facts_rounds ORDER BY roundNumber")
    suspend fun allFactsRounds(): List<FactsRoundEntity>

    @Upsert
    suspend fun upsertFactsRound(row: FactsRoundEntity)

    @Query("DELETE FROM facts_rounds")
    suspend fun clearFactsRounds()

    @Query("SELECT * FROM facts_topic_state ORDER BY roundNumber, book, topic")
    suspend fun allTopicStates(): List<FactsTopicStateEntity>

    @Query("SELECT * FROM facts_topic_state WHERE roundNumber = :round AND book = :book AND chapter = :chapter AND topic = :topic LIMIT 1")
    suspend fun topicState(round: Int, book: String, chapter: Int, topic: String): FactsTopicStateEntity?

    @Upsert
    suspend fun upsertTopicState(row: FactsTopicStateEntity)

    @Query("DELETE FROM facts_topic_state")
    suspend fun clearTopicStates()

    @Query("SELECT * FROM facts_forgot")
    suspend fun allForgot(): List<FactForgotEntity>

    @Upsert
    suspend fun upsertForgot(row: FactForgotEntity)

    @Query("DELETE FROM facts_forgot WHERE factId = :id")
    suspend fun clearForgot(id: String)

    @Query("DELETE FROM facts_forgot")
    suspend fun clearAllForgot()

    @Query("SELECT * FROM facts_meta")
    suspend fun allMeta(): List<FactsMetaEntity>

    @Upsert
    suspend fun upsertMeta(row: FactsMetaEntity)

    @Query("DELETE FROM facts_meta")
    suspend fun clearMeta()

    @Query("SELECT * FROM facts_read_progress")
    suspend fun allReadProgress(): List<FactReadProgressEntity>

    @Query("SELECT * FROM facts_read_progress WHERE book = :book LIMIT 1")
    suspend fun readProgress(book: String): FactReadProgressEntity?

    @Upsert
    suspend fun upsertReadProgress(row: FactReadProgressEntity)

    @Query("DELETE FROM facts_read_progress WHERE book = :book")
    suspend fun clearReadProgress(book: String)

    @Query("DELETE FROM facts_read_progress")
    suspend fun clearAllReadProgress()

    @Query("SELECT * FROM facts_studied")
    suspend fun allStudied(): List<FactStudiedEntity>

    @Query("SELECT * FROM facts_studied WHERE factId = :factId LIMIT 1")
    suspend fun studied(factId: String): FactStudiedEntity?

    @Upsert
    suspend fun upsertStudied(row: FactStudiedEntity)

    @Upsert
    suspend fun upsertStudiedAll(rows: List<FactStudiedEntity>)

    @Query("DELETE FROM facts_studied WHERE factId = :factId")
    suspend fun clearStudied(factId: String)

    @Query("DELETE FROM facts_studied WHERE roundNumber = :round AND factId IN (:ids)")
    suspend fun clearStudiedIds(ids: List<String>, round: Int)

    @Query("DELETE FROM facts_studied")
    suspend fun clearAllStudied()
}

@Dao
interface PlanDao {
    @Query("SELECT value FROM plan_meta WHERE `key` = :key")
    suspend fun get(key: String): String?

    @Upsert
    suspend fun put(entry: PlanMetaEntity)

    @Query("SELECT * FROM questions WHERE removed = 0")
    suspend fun liveQuestions(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE bookId IN (:bookIds)")
    fun observeQuestions(bookIds: List<Long>): Flow<List<QuestionEntity>>
}

@Dao
interface QuestionStatDao {
    @Query("SELECT * FROM question_stats")
    fun observeAll(): Flow<List<QuestionStatEntity>>

    @Query("SELECT * FROM question_stats WHERE bookId = :bookId AND questionId = :questionId")
    suspend fun find(bookId: Long, questionId: String): QuestionStatEntity?

    @Query("SELECT * FROM question_stats WHERE bookId = :bookId")
    fun observeForBook(bookId: Long): Flow<List<QuestionStatEntity>>

    @Query("SELECT * FROM question_stats")
    suspend fun all(): List<QuestionStatEntity>

    @Upsert
    suspend fun upsert(stat: QuestionStatEntity)

    @Query("UPDATE OR IGNORE question_stats SET questionId = :newId WHERE bookId = :bookId AND questionId = :oldId")
    suspend fun rename(bookId: Long, oldId: String, newId: String)
}
