package com.mcqbooks.study.data.repo

import com.mcqbooks.study.data.importer.TextQuestionNumber
import com.mcqbooks.study.data.importer.insertTextQuestionNumber
import com.mcqbooks.study.data.importer.writeTextNumbers
import org.json.JSONArray
import org.json.JSONObject
import android.content.Context
import androidx.room.withTransaction
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.ChapterMetaEntity
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.importer.libraryDir
import com.mcqbooks.study.data.importer.TextPackageImageRenderer
import com.mcqbooks.study.data.importer.TextPackageQuestion
import java.util.UUID
import com.mcqbooks.study.data.parse.BookParser
import com.mcqbooks.study.data.parse.ParseResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LibraryRepositoryImpl(
    private val context: Context,
    private val database: AppDatabase,
) : LibraryRepository {

    private val store = BookStore(database)

    override fun books(): Flow<List<LibraryBook>> =
        combine(
            database.bookDao().observeLibraryRows(),
            database.questionDao().observeChapterCounts(),
            database.chapterMetaDao().observeAll(),
        ) { rows, counts, metas ->
            val countsByBook = counts.groupBy { it.bookId }
            val metasByBook = metas.groupBy { it.bookId }
            rows.map { row ->
                val detected = countsByBook[row.id].orEmpty().associate { it.chapter to it.detected }
                val (chapters, verified) = chapterTally(detected, metasByBook[row.id].orEmpty())
                LibraryBook(
                    id = row.id,
                    name = row.name,
                    dirName = row.dirName,
                    total = row.total,
                    starred = row.starred,
                    seen = row.seen,
                    chapters = chapters,
                    verifiedChapters = verified,
                    sourceKind = sourceKindOf(row.sourceKind),
                    style = row.style,
                    missingAnswers = row.missingAnswers,
                    optionProblems = row.optionProblems,
                )
            }
        }.flowOn(Dispatchers.Default)

    override fun chapters(bookId: Long): Flow<List<ChapterSummary>> =
        combine(
            database.questionDao().observeAllForBook(bookId),
            database.chapterMetaDao().observeForBook(bookId),
        ) { rows, metas -> buildChapterSummaries(rows, metas) }
            .flowOn(Dispatchers.Default)

    override fun questions(bookId: Long, chapter: Int, includeRemoved: Boolean): Flow<List<QuestionRow>> =
        database.questionDao().observeChapter(bookId, chapter, includeRemoved)
            .map { list -> list.map { it.toRow() } }
            .flowOn(Dispatchers.Default)

    override fun questionsOnPage(bookId: Long, page: Int): Flow<List<QuestionRow>> =
        database.questionDao().observeOnPage(bookId, page)
            .map { list -> list.map { it.toRow() } }
            .flowOn(Dispatchers.Default)

    override suspend fun bookInfo(bookId: Long): BookInfo? {
        val book = database.bookDao().findById(bookId) ?: return null
        return BookInfo(
            id = book.id,
            name = book.name,
            dirName = book.dirName,
            style = book.style,
            sourceKind = sourceKindOf(book.sourceKind),
            pages = pagesFromJson(book.pagesJson),
        )
    }

    override suspend fun setActualCount(bookId: Long, chapter: Int, value: Int?) {
        database.withTransaction {
            val book = database.bookDao().findById(bookId)
            if (book?.style == "text") {
                database.bookDao().update(book.copy(pagesJson = withManualExpectedCountMetadata(chapter, value, book.pagesJson)))
            }
            val old = database.chapterMetaDao().find(bookId, chapter) ?: ChapterMetaEntity(bookId, chapter)
            database.chapterMetaDao().upsert(old.copy(actualCount = value?.coerceAtLeast(0)))
        }
    }

    override suspend fun setForcedVerified(bookId: Long, chapter: Int, value: Boolean) {
        database.withTransaction {
            val old = database.chapterMetaDao().find(bookId, chapter) ?: ChapterMetaEntity(bookId, chapter)
            database.chapterMetaDao().upsert(old.copy(forcedVerified = value))
        }
    }

    override suspend fun setRemoved(bookId: Long, questionId: String, removed: Boolean) {
        database.withTransaction {
            val dao = database.questionDao()
            val row = dao.find(bookId, questionId) ?: return@withTransaction
            if (row.removed != removed) {
                dao.setRemoved(bookId, questionId, removed)
                renumberBook(database, bookId)
            }
        }
    }

    override suspend fun setAnswerLabel(bookId: Long, questionId: String, label: String?) {
        database.withTransaction { database.questionDao().setUserAnswer(bookId, questionId, label?.trim()?.takeIf { it.isNotEmpty() }) }
    }

    override suspend fun addManualQuestion(
        bookId: Long,
        id: String,
        page: Int,
        box: NormBox,
        imagePath: String,
        answerLabel: String?,
        answerImagePath: String?,
    ) {
        database.withTransaction {
            val book = database.bookDao().findById(bookId) ?: error("unknown book")
            val pages = pagesFromJson(book.pagesJson)
            val pageInfo = pages.getOrNull(page) ?: error("book has no page $page")
            val dao = database.questionDao()
            val previous = dao.find(bookId, id)
            dao.upsert(
                listOf(
                    QuestionEntity(
                        bookId = bookId,
                        questionId = id,
                        chapter = pageInfo.chapter,
                        number = 0,
                        position = 0,
                        imagePath = imagePath,
                        answerLabel = answerLabel,
                        answerImagePath = answerImagePath,
                        flagsJson = "[]",
                        starred = previous?.starred ?: false,
                        seen = previous?.seen ?: false,
                        lastSeenAt = previous?.lastSeenAt,
                        sortKey = manualSortKey(page, box),
                        removed = false,
                        origin = ORIGIN_MANUAL,
                        legacyId = null,
                        page = page,
                        boxJson = boxToJson(box),
                        starHits = previous?.starHits ?: 0,
                        seenCount = previous?.seenCount ?: 0,
                    ),
                ),
            )
            renumberBook(database, bookId)
        }
    }

    override suspend fun addRecoveredQuestion(
        bookId: Long, chapter: Int, afterQuestion: Int, chapterTitle: String,
        stem: String, options: List<Pair<String, String>>, answerLabel: String?, source: String,
    ): String = withContext(Dispatchers.IO) {
        require(chapter >= 1) { "Chapter number must be positive" }
        require(afterQuestion >= 0) { "Previous question number cannot be negative" }
        require(stem.isNotBlank()) { "Question text is empty" }
        require(options.size >= 2) { "At least two options are required" }
        val book = database.bookDao().findById(bookId) ?: error("unknown book")
        val id = "r_${UUID.randomUUID()}"
        val relativePath = "recovered/$id.png"
        val bookDir = File(libraryDir(context), book.dirName)
        val imageFile = File(bookDir, relativePath)
        // A text book keeps the text too, so the card can be drawn again when its number moves.
        val textBook = book.style == "text"
        val sidecar = File(bookDir, "recovered/$id.json")
        var moved = emptyList<TextQuestionNumber>()
        val question = TextPackageQuestion(
            id = id, chapter = chapter, number = afterQuestion + 1, chapterTitle = chapterTitle,
            stem = stem.trim(), source = source, options = options, answerLabel = answerLabel, flags = emptyList(),
        )
        TextPackageImageRenderer.render(question, imageFile)
        try {
            if (textBook) {
                val list = JSONArray()
                options.forEach { (label, text) -> list.put(JSONObject().put("label", label).put("text", text)) }
                sidecar.writeText(
                    JSONObject().put("qid", id).put("number", question.number).put("chapter_title", chapterTitle)
                        .put("question", question.stem).put("source", source).put("options", list).toString(),
                )
            }
            database.withTransaction {
                val dao = database.questionDao()
                val ordered = dao.allForBook(bookId).sortedWith(compareBy<QuestionEntity>({ it.sortKey }, { it.questionId }))
                val chapterRows = ordered.filter { it.chapter == chapter && !it.removed }
                val insertAt = if (textBook) {
                    // A missing number in between is fine; a number past the end is a typing mistake.
                    require(afterQuestion <= (chapterRows.maxOfOrNull { it.number } ?: 0)) {
                        "Question $afterQuestion was not found in chapter $chapter"
                    }
                    val previous = chapterRows.filter { it.number <= afterQuestion }.maxByOrNull { it.number }
                    if (previous != null) ordered.indexOfFirst { it.questionId == previous.questionId } + 1
                    else ordered.indexOfFirst { it.chapter == chapter }.let { if (it < 0) ordered.size else it }
                } else if (afterQuestion == 0) {
                    ordered.indexOfFirst { it.questionId == chapterRows.firstOrNull()?.questionId }.let { if (it < 0) ordered.size else it }
                } else {
                    val previous = chapterRows.firstOrNull { it.number == afterQuestion }
                        ?: error("Question $afterQuestion was not found in chapter $chapter")
                    ordered.indexOfFirst { it.questionId == previous.questionId } + 1
                }
                if (textBook) {
                    val numbers = insertTextQuestionNumber(
                        chapterRows.map { TextQuestionNumber(it.questionId, it.number) }, question.number, id,
                    ).associate { it.qid to it.number }
                    moved = chapterRows.filter { numbers.getValue(it.questionId) != it.number }
                        .map { TextQuestionNumber(it.questionId, numbers.getValue(it.questionId)) }
                    moved.forEach { new ->
                        dao.setNumbering(bookId, new.qid, new.number, chapterRows.first { it.questionId == new.qid }.position)
                    }
                }
                ordered.forEachIndexed { index, row ->
                    val shifted = if (index >= insertAt) index + 1 else index
                    dao.setSortKey(bookId, row.questionId, (shifted + 1L) * 100000L)
                }
                dao.upsert(
                    listOf(
                        QuestionEntity(
                            bookId = bookId, questionId = id, chapter = chapter,
                            number = if (textBook) question.number else 0,
                            position = if (textBook) (ordered.maxOfOrNull { it.position } ?: -1) + 1 else 0,
                            imagePath = relativePath, answerLabel = answerLabel, answerImagePath = null,
                            flagsJson = "[]", starred = false, seen = false, lastSeenAt = null,
                            sortKey = (insertAt + 1L) * 100000L, removed = false, origin = ORIGIN_MANUAL,
                            legacyId = null, page = null, boxJson = null,
                        ),
                    ),
                )
                renumberBook(database, bookId)
            }
        } catch (error: Throwable) {
            imageFile.delete()
            sidecar.delete()
            throw error
        }
        // The question is saved by now, so a card that cannot be redrawn is not an error.
        if (moved.isNotEmpty()) runCatching { writeTextNumbers(database, bookId, bookDir, chapter, moved) }
        id
    }

    override suspend fun deleteManualQuestion(bookId: Long, questionId: String) {
        database.withTransaction {
            val dao = database.questionDao()
            val row = dao.find(bookId, questionId) ?: return@withTransaction
            if (row.origin == ORIGIN_MANUAL) {
                dao.deleteOne(bookId, questionId)
                renumberBook(database, bookId)
            }
        }
    }

    override suspend fun registerExtractedBook(
        dirName: String,
        sourceKind: SourceKind,
        sourcePath: String?,
    ): Long = withContext(Dispatchers.IO) {
        val file = File(File(libraryDir(context), dirName), "book.json")
        val text = file.readText(Charsets.UTF_8)
        when (val result = BookParser.parse(text, dirName)) {
            is ParseResult.Success -> store.save(result.book, dirName, sourceKind, sourcePath)
            is ParseResult.UnsupportedFormat -> error("unsupported book.json format ${result.found}")
            is ParseResult.Invalid -> error("book.json cannot be read: ${result.reason}")
        }
    }

    override suspend fun deleteBook(bookId: Long) {
        val book = database.bookDao().findById(bookId) ?: return
        database.bookDao().delete(bookId)
        withContext(Dispatchers.IO) {
            val name = book.dirName
            if (name.isBlank() || name == "." || name == ".." || name.contains('/') || name.contains('\\')) {
                return@withContext
            }
            File(libraryDir(context), name).deleteRecursively()
            File(File(context.filesDir, "sources"), name).deleteRecursively()
        }
    }
}
