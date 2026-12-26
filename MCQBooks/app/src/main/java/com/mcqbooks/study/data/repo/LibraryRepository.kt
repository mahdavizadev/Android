package com.mcqbooks.study.data.repo

import kotlinx.coroutines.flow.Flow

interface LibraryRepository {
    fun books(): Flow<List<LibraryBook>>
    fun chapters(bookId: Long): Flow<List<ChapterSummary>>
    fun questions(bookId: Long, chapter: Int, includeRemoved: Boolean): Flow<List<QuestionRow>>

    /** Removed questions included. */
    fun questionsOnPage(bookId: Long, page: Int): Flow<List<QuestionRow>>
    suspend fun bookInfo(bookId: Long): BookInfo?
    suspend fun setActualCount(bookId: Long, chapter: Int, value: Int?)
    suspend fun setForcedVerified(bookId: Long, chapter: Int, value: Boolean)
    suspend fun setRemoved(bookId: Long, questionId: String, removed: Boolean)
    suspend fun setAnswerLabel(bookId: Long, questionId: String, label: String?)
    suspend fun addManualQuestion(
        bookId: Long,
        id: String,
        page: Int,
        box: NormBox,
        imagePath: String,
        answerLabel: String?,
        answerImagePath: String?,
    )
    suspend fun deleteManualQuestion(bookId: Long, questionId: String)
    suspend fun addRecoveredQuestion(
        bookId: Long, chapter: Int, afterQuestion: Int, chapterTitle: String,
        stem: String, options: List<Pair<String, String>>, answerLabel: String?, source: String = "",
    ): String
    suspend fun registerExtractedBook(dirName: String, sourceKind: SourceKind, sourcePath: String?): Long

    /** Rows + library folder + sources folder. */
    suspend fun deleteBook(bookId: Long)
}
