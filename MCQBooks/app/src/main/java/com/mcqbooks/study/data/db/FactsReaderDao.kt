package com.mcqbooks.study.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.mcqbooks.study.data.db.FactEntity

@Dao
interface FactsReaderDao {
    @Query("SELECT id FROM facts WHERE image IS NOT NULL AND image != ''")
    suspend fun idsWithImage(): List<String>

    /** Reader projection omits base64 image payloads; PDF generation loads full rows only on demand. */
    @Query(
        """
        SELECT id, book, topic, page, text, stars, type, drugs, tableName, rowName, colName,
               final70, mine, q, CAST(NULL AS TEXT) AS image, overridesJson, deleted, sortOrder, importedAt,
               chapter, chapterTitle
        FROM facts
        ORDER BY sortOrder, book COLLATE NOCASE, page, id
        """,
    )
    fun observeReaderFacts(): kotlinx.coroutines.flow.Flow<List<FactEntity>>

    /** Image-free facts for PDF layout; image blobs are fetched individually by id. */
    @Query(
        """
        SELECT id, book, topic, page, text, stars, type, drugs, tableName, rowName, colName,
               final70, mine, q, CAST(NULL AS TEXT) AS image, overridesJson, deleted, sortOrder, importedAt,
               chapter, chapterTitle
        FROM facts
        ORDER BY sortOrder, book COLLATE NOCASE, page, id
        """,
    )
    suspend fun allReaderFacts(): List<FactEntity>

    @Query("SELECT image FROM facts WHERE id = :id LIMIT 1")
    fun imageForPrint(id: String): String?

    /** Fetch image payloads only for reader rows that are currently visible. */
    @Query("SELECT * FROM facts WHERE id IN (:ids)")
    suspend fun visibleFactsWithImages(ids: List<String>): List<FactEntity>
    @Query("SELECT * FROM facts_hard")
    suspend fun allHardMarks(): List<FactHardEntity>

    @Query("SELECT * FROM facts_hard WHERE factId = :factId AND roundNumber = :round LIMIT 1")
    suspend fun hardMark(factId: String, round: Int): FactHardEntity?

    @Upsert
    suspend fun upsertHardMark(mark: FactHardEntity)

    @Query("DELETE FROM facts_hard WHERE factId = :factId AND roundNumber = :round")
    suspend fun clearHardMark(factId: String, round: Int)

    @Query("SELECT * FROM facts_chapter_state")
    suspend fun allChapterStates(): List<FactsChapterStateEntity>

    @Query("SELECT * FROM facts_chapter_state WHERE roundNumber = :round AND book = :book AND chapter = :chapter LIMIT 1")
    suspend fun chapterState(round: Int, book: String, chapter: Int): FactsChapterStateEntity?

    @Upsert
    suspend fun upsertChapterState(state: FactsChapterStateEntity)

    @Query("DELETE FROM facts_hard")
    suspend fun clearHardMarks()

    @Query("DELETE FROM facts_chapter_state")
    suspend fun clearChapterStates()
}
