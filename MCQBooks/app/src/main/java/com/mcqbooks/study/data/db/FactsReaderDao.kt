package com.mcqbooks.study.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface FactsReaderDao {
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
