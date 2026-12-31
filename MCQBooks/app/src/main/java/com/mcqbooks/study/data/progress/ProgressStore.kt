package com.mcqbooks.study.data.progress

import com.mcqbooks.study.data.repo.rememberOriginalName
import com.mcqbooks.study.data.repo.originalNameIn
import com.mcqbooks.study.data.repo.findBookByImportName
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.PlanMetaEntity
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.importer.TextPackageImageRenderer
import com.mcqbooks.study.data.importer.TextPackageParser
import com.mcqbooks.study.data.importer.TextPackageQuestion
import com.mcqbooks.study.data.importer.libraryDir
import com.mcqbooks.study.data.plan.PlanRepository
import com.mcqbooks.study.data.plan.mergeStat
import com.mcqbooks.study.data.repo.LibraryRepositoryImpl
import com.mcqbooks.study.data.repo.manualExpectedCountsFromMetadata
import com.mcqbooks.study.data.repo.withManualExpectedCountMetadata
import com.mcqbooks.study.data.repo.SourceKind
import com.mcqbooks.study.data.repo.renumberBook
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportResult(val books: Int, val questions: Int)

/** [error] is set when the file could not be used at all. */
data class ProgressImportResult(
    val error: String?,
    val matchedBooks: Int,
    val missingBooks: List<String>,
    val updated: Int,
)

/** Writes and reads the progress backup file through the Storage Access Framework. */
class ProgressStore(private val context: Context, private val database: AppDatabase) {

    suspend fun export(uri: Uri): ExportResult = withContext(Dispatchers.IO) {
        val questionDao = database.questionDao()
        val rows = (questionDao.withProgress() + questionDao.removedRows() + questionDao.userAnswered())
            .distinctBy { it.bookId to it.questionId }
        val allBooks = database.bookDao().all()
        val textBooks = allBooks.filter { it.style == "text" }.mapNotNull { book ->
            val dir = File(libraryDir(context), book.dirName)
            val source = File(dir, "questions_answers.json")
            if (!source.isFile) return@mapNotNull null
            val bookJson = File(dir, "book.json").takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText(Charsets.UTF_8)) }.getOrNull() }
            val expected = LinkedHashMap<Int, Int>()
            val expectedObject = bookJson?.optJSONObject("expected_counts")
            if (expectedObject != null) {
                val keys = expectedObject.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val chapter = key.toIntOrNull() ?: continue
                    val count = expectedObject.optInt(key, -1)
                    if (chapter > 0 && count >= 0) expected[chapter] = count
                }
            }
            val localEdits = File(dir, "local_question_edits.json").takeIf { it.isFile }?.readText(Charsets.UTF_8)
            book.id to TextBookBackupData(source.readText(Charsets.UTF_8), localEdits, expected)
        }.toMap()
        val manualCounts = allBooks.filter { it.style == "text" }.associate { it.id to manualExpectedCountsFromMetadata(it.pagesJson) }
        val added = allBooks.associate { book ->
            val dir = File(libraryDir(context), book.dirName)
            book.id to questionDao.allForBook(book.id).filter { it.origin == ORIGIN_MANUAL }
                .mapNotNull { addedQuestionOf(it, dir) }
        }
        val books = progressBooksOf(
            allBooks, rows, database.chapterMetaDao().all(),
            database.studyRoundDao().allRounds(), database.studyRoundDao().allVisits(),
            database.studyRoundDao().allStarEvents(), textBooks, manualCounts,
            database.questionStatDao().all(),
            allBooks.mapNotNull { b -> originalNameIn(File(libraryDir(context), b.dirName))?.let { b.id to it } }.toMap(),
            added,
        )
        val text = progressToJson(books, System.currentTimeMillis(), PlanRepository(database).settingsForBackup(),
            database.planDao().get("calendar"))
        val output = context.contentResolver.openOutputStream(uri, "wt") ?: error("cannot write the file")
        output.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        ExportResult(books.size, books.sumOf { it.entries.size })
    }

    suspend fun import(uri: Uri): ProgressImportResult = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: error("cannot open the file")
        val text = input.use { it.readBytes().toString(Charsets.UTF_8) }
        val parsed = parseProgress(text)
        if (parsed is ProgressParse.Invalid) {
            return@withContext ProgressImportResult(parsed.reason, 0, emptyList(), 0)
        }

        val parsedBooks = (parsed as ProgressParse.Success).books
        for (backup in parsedBooks) {
            val current = findBook(backup) ?: continue
            val sourceJson = backup.textSourceJson
            if (current.style == "text") {
                var metadata = current.pagesJson
                val typed = manualExpectedCountsFromMetadata(current.pagesJson)
                backup.manualExpectedCounts.filterKeys { it !in typed }.forEach { (chapter, count) ->
                    metadata = withManualExpectedCountMetadata(chapter, count, metadata)
                }
                if (metadata != current.pagesJson) database.bookDao().update(current.copy(pagesJson = metadata))
                // Questions edited on this phone are never replaced by the file.
                val editedHere = File(File(libraryDir(context), current.dirName), "local_question_edits.json").isFile
                if (sourceJson != null && !editedHere) {
                    try {
                        restoreTextBook(current, sourceJson, backup.localTextEditsJson, backup.textExpectedCounts)
                    } catch (error: Exception) {
                        return@withContext ProgressImportResult(
                            "Could not restore edited text questions for ${backup.name}: ${error.message ?: error.javaClass.simpleName}",
                            0, emptyList(), 0,
                        )
                    }
                }
            }
        }

        var matched = 0
        var updated = 0
        val missing = ArrayList<String>()
        database.withTransaction {
            for (book in parsedBooks) {
                val row = findBook(book)
                if (row == null) {
                    missing.add(book.name)
                } else {
                    matched++
                    val questionDao = database.questionDao()
                    // Added questions come back first, so their stars and history can be applied.
                    val bookDir = File(libraryDir(context), row.dirName)
                    val restored = book.added.mapNotNull { restoredRow(row.id, bookDir, it, questionDao.find(row.id, it.id)) }
                    if (restored.isNotEmpty()) {
                        // Text books keep their positions, so new rows go after the last one.
                        val last = questionDao.allForBook(row.id).maxOfOrNull { it.position } ?: 0
                        questionDao.upsert(restored.mapIndexed { i, q -> if (q.position == 1_000_000) q.copy(position = last + 1 + i) else q })
                        renumberBook(database, row.id)
                        updated += restored.size
                    }
                    val rows = questionDao.allForBook(row.id)
                    val progressChanged = mergeProgress(rows, book.entries)
                    val progressById = progressChanged.associateBy { it.questionId }
                    val afterProgress = rows.map { progressById[it.questionId] ?: it }
                    val removedChanged = mergeRemoved(afterProgress, book.removed)

                    val merged = LinkedHashMap<String, QuestionEntity>()
                    progressChanged.forEach { merged[it.questionId] = it }
                    removedChanged.forEach { merged[it.questionId] = it }
                    if (merged.isNotEmpty()) questionDao.upsert(merged.values.toList())

                    val metaDao = database.chapterMetaDao()
                    val metaChanged = mergeChapterMeta(
                        row.id,
                        metaDao.forBook(row.id),
                        book.actualCounts,
                        book.forcedVerified,
                    )
                    if (metaChanged.isNotEmpty()) metaDao.upsertAll(metaChanged)

                    val roundDao = database.studyRoundDao()
                    for (round in book.rounds) {
                        val oldRound = roundDao.find(row.id, round.roundNumber)
                        val mergedScope = (com.mcqbooks.study.data.session.decodeIds(oldRound?.scopeQuestionIds.orEmpty()) + round.scopeQuestionIds).distinct()
                        roundDao.upsertRound(
                            com.mcqbooks.study.data.db.StudyRoundEntity(
                                row.id, round.roundNumber, com.mcqbooks.study.data.session.encodeIds(mergedScope),
                                minOf(oldRound?.startedAt ?: round.startedAt, round.startedAt),
                                listOfNotNull(oldRound?.completedAt, round.completedAt).maxOrNull(),
                            ),
                        )
                    }
                    for (visit in book.visits) {
                        if (questionDao.find(row.id, visit.questionId) != null) {
                            roundDao.insertVisit(com.mcqbooks.study.data.db.RoundVisitEntity(row.id, visit.roundNumber, visit.questionId, visit.visitedAt))
                        }
                    }
                    for (event in book.starEvents) {
                        if (questionDao.find(row.id, event.questionId) != null &&
                            roundDao.hasStarEvent(row.id, event.questionId, event.roundNumber, event.starred, event.changedAt) == 0) {
                            roundDao.insertStarEvent(com.mcqbooks.study.data.db.StarEventEntity(
                                bookId = row.id, questionId = event.questionId, roundNumber = event.roundNumber,
                                starred = event.starred, changedAt = event.changedAt,
                            ))
                        }
                    }
                    val statDao = database.questionStatDao()
                    for (saved in book.entries.mapNotNull { it.history }) {
                        if (questionDao.find(row.id, saved.questionId) == null) continue
                        mergeStat(statDao.find(row.id, saved.questionId), saved.copy(bookId = row.id))?.let { statDao.upsert(it) }
                    }
                    // Restore derived counters from the union of local and imported history.
                    // MAX semantics preserve legacy counts that existed before round history.
                    roundDao.reconcileHistoryCounters(row.id)

                    if (removedChanged.isNotEmpty()) renumberBook(database, row.id)
                    updated += merged.size + metaChanged.size
                }
            }
        }
        // Only where this phone has nothing: newer settings are never replaced.
        val plan = PlanRepository(database)
        if (!plan.hasSettings()) parsed.plan?.let { plan.restoreSettings(it) }
        if (database.planDao().get("calendar") == null) {
            parsed.calendar?.let { database.planDao().put(PlanMetaEntity("calendar", it)) }
        }
        ProgressImportResult(null, matched, missing, updated)
    }
    private suspend fun findBook(backup: ProgressBook) =
        findBookByImportName(context, database, backup.name)
            ?: backup.originalName?.let { findBookByImportName(context, database, it) }

    private suspend fun restoreTextBook(
        existing: com.mcqbooks.study.data.db.BookEntity,
        sourceJson: String,
        localEditsJson: String?,
        expectedCounts: Map<Int, Int>,
    ) {
        val directory = File(libraryDir(context), existing.dirName)
        rememberOriginalName(directory, existing.name)
        val parsed = TextPackageParser.parseJson(sourceJson, existing.name)
        val book = parsed.copy(
            name = existing.name,
            expectedCounts = expectedCounts.takeIf { it.isNotEmpty() } ?: parsed.expectedCounts,
        )
        directory.mkdirs()
        File(directory, "questions_answers.json").writeText(sourceJson, Charsets.UTF_8)
        val editsFile = File(directory, "local_question_edits.json")
        if (localEditsJson == null) editsFile.delete() else editsFile.writeText(localEditsJson, Charsets.UTF_8)
        val token = UUID.randomUUID().toString().replace("-", "")
        val images = ArrayList<String>(book.questions.size)
        book.questions.forEachIndexed { index, question ->
            val image = "images/text_${token}_${index + 1}.png"
            TextPackageImageRenderer.render(question, File(directory, image))
            File(directory, image.removeSuffix(".png") + ".json").writeText(
                JSONObject().put("qid", question.id).put("number", question.number)
                    .put("chapter_title", question.chapterTitle).put("question", question.stem)
                    .put("source", question.source).put("options", JSONArray().apply {
                        question.options.forEach { (label, text) -> put(JSONObject().put("label", label).put("text", text)) }
                    }).toString(), Charsets.UTF_8,
            )
            images += image
        }
        File(directory, "book.json").writeText(TextPackageParser.toBookJson(book, images), Charsets.UTF_8)
        LibraryRepositoryImpl(context, database).registerExtractedBook(existing.dirName, SourceKind.NONE, null)
    }

}
