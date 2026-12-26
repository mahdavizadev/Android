package com.mcqbooks.study.ui.book

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.SessionStateEntity
import com.mcqbooks.study.data.db.StudyRoundEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.importer.libraryDir
import com.mcqbooks.study.data.importer.TextPackageImageRenderer
import com.mcqbooks.study.data.importer.TextPackageQuestion
import com.mcqbooks.study.data.importer.TextQuestionNumber
import com.mcqbooks.study.data.importer.insertTextQuestionNumber
import com.mcqbooks.study.data.importer.deleteTextQuestionNumber
import com.mcqbooks.study.data.repo.ChapterSummary
import com.mcqbooks.study.data.repo.LibraryBook
import com.mcqbooks.study.data.repo.flagsFromJson
import com.mcqbooks.study.data.repo.renumberBook
import com.mcqbooks.study.data.session.SessionOptions
import com.mcqbooks.study.data.session.filterAndSortByStarHistory
import com.mcqbooks.study.data.session.buildSession
import com.mcqbooks.study.data.session.chaptersToText
import com.mcqbooks.study.data.session.clearedStars
import com.mcqbooks.study.data.session.decodeIds
import com.mcqbooks.study.data.session.encodeIds
import com.mcqbooks.study.data.session.resumeIndex
import com.mcqbooks.study.data.session.selectRoundQuestionIds
import com.mcqbooks.study.data.session.roundCoverage as calculateRoundCoverage
import com.mcqbooks.study.engine.EngineState
import java.io.File
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class BookData(
    val bookId: Long,
    val name: String,
    /** Folder with this book's images. */
    val bookDir: File,
    /** The questions that count: removed ones are left out. */
    val questions: List<QuestionEntity>,
    val style: String? = null,
)

/** Chapter counters of one book, tagged with the book so a stale list is never shown. */
data class BookChapters(val bookId: Long, val list: List<ChapterSummary>)

/** Position (starting at 1) and size of a session that can be resumed. */
data class SavedSession(val position: Int, val size: Int)
data class AuditQuestion(
    val questionId: String, val chapter: Int, val number: Int, val flags: List<String>,
    val stem: String, val options: List<Pair<String, String>>, val source: String,
    val answerLabel: String? = null, val chapterTitle: String = "",
)
data class RoundCoverageState(val roundNumber: Int, val selected: Int, val visited: Int, val selectedIds: Set<String>, val visitedIds: Set<String>, val chapters: List<com.mcqbooks.study.data.session.RoundChapterCoverage>)

@OptIn(ExperimentalCoroutinesApi::class)
class BookViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as McqApp
    private val database = app.database
    private val bookId = MutableStateFlow<Long?>(null)

    val haptics: StateFlow<Boolean> = app.settings.haptics
    val roundStudySettings = app.settings.roundStudySettings

    suspend fun starEvents(bookId: Long): List<StarEventEntity> = database.studyRoundDao().allStarEvents(bookId)

    suspend fun auditQuestions(bookId: Long): List<AuditQuestion> = withContext(Dispatchers.IO) {
        val book = database.bookDao().findById(bookId) ?: return@withContext emptyList()
        val dir = File(libraryDir(app), book.dirName)
        database.questionDao().forBook(bookId).mapNotNull { row ->
            val flags = flagsFromJson(row.flagsJson).filter { it != "answer_missing" }
            if (flags.isEmpty()) return@mapNotNull null
            val image = row.imagePath ?: return@mapNotNull null
            val sidecar = File(dir, image.removeSuffix(".png") + ".json")
            val json = runCatching { JSONObject(sidecar.readText(Charsets.UTF_8)) }.getOrNull()
            val options = json?.optJSONArray("options")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    array.optJSONObject(index)?.let { it.optString("label") to it.optString("text") }
                        ?.takeIf { it.first.isNotBlank() && it.second.isNotBlank() }
                }
            }.orEmpty()
            AuditQuestion(row.questionId, row.chapter, row.number, flags,
                json?.optString("question").orEmpty(), options, json?.optString("source").orEmpty(),
                row.answerLabel, json?.optString("chapter_title").orEmpty())
        }.sortedWith(compareBy<AuditQuestion>({ it.chapter }, { it.number }, { it.questionId }))
    }

    suspend fun acceptAuditQuestions(bookId: Long, questionIds: Set<String>) {
        if (questionIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val dao = database.questionDao()
                val changed = questionIds.mapNotNull { id -> dao.find(bookId, id) }.map { row ->
                    val remaining = flagsFromJson(row.flagsJson).filter { it == "answer_missing" }
                    row.copy(flagsJson = org.json.JSONArray(remaining).toString())
                }
                if (changed.isNotEmpty()) dao.upsert(changed)
            }
        }
    }

    suspend fun rejectAuditQuestions(bookId: Long, questionIds: Set<String>) {
        if (questionIds.isEmpty()) return
        withContext(Dispatchers.IO) {
            database.withTransaction {
                val dao = database.questionDao()
                questionIds.forEach { id -> dao.setRemoved(bookId, id, true) }
                renumberBook(database, bookId)
            }
        }
    }

    suspend fun updateAuditQuestion(bookId: Long, questionId: String, stem: String, options: List<Pair<String, String>>) = withContext(Dispatchers.IO) {
            val book = database.bookDao().findById(bookId) ?: return@withContext
            val row = database.questionDao().find(bookId, questionId) ?: return@withContext
            val image = row.imagePath ?: return@withContext
            val dir = File(libraryDir(app), book.dirName)
            val sidecar = File(dir, image.removeSuffix(".png") + ".json")
            val json = JSONObject(sidecar.readText(Charsets.UTF_8))
            json.put("question", stem.trim())
            json.put("options", JSONArray().apply {
                options.filter { it.second.isNotBlank() }.forEach { (label, value) ->
                    put(JSONObject().put("label", label).put("text", value.trim()))
                }
            })
            sidecar.writeText(json.toString(), Charsets.UTF_8)
            val q = TextPackageQuestion(
                id = questionId, chapter = row.chapter, number = row.number,
                chapterTitle = json.optString("chapter_title"), stem = stem.trim(),
                source = json.optString("source"), options = options.filter { it.second.isNotBlank() },
                answerLabel = row.answerLabel, flags = flagsFromJson(row.flagsJson),
            )
            TextPackageImageRenderer.render(q, File(dir, image))
            val source = File(dir, "questions_answers.json")
            if (source.isFile) runCatching {
                val root = JSONObject(source.readText(Charsets.UTF_8))
                val entries = root.optJSONArray("questions") ?: return@runCatching
                for (i in 0 until entries.length()) {
                    val entry = entries.optJSONObject(i) ?: continue
                    if (entry.optString("qid") == questionId) {
                        entry.put("question", stem.trim())
                        entry.put("option_a", options.firstOrNull { it.first == "الف" }?.second.orEmpty())
                        entry.put("option_b", options.firstOrNull { it.first == "ب" }?.second.orEmpty())
                        entry.put("option_c", options.firstOrNull { it.first == "ج" }?.second.orEmpty())
                        entry.put("option_d", options.firstOrNull { it.first == "د" }?.second.orEmpty())
                        break
                    }
                }
                source.writeText(root.toString(), Charsets.UTF_8)
            }
    }

    suspend fun allTextQuestions(bookId: Long): List<AuditQuestion> = withContext(Dispatchers.IO) {
        val book = database.bookDao().findById(bookId) ?: return@withContext emptyList()
        if (book.style != "text") return@withContext emptyList()
        val dir = File(libraryDir(app), book.dirName)
        database.questionDao().forBook(bookId).map { row ->
            val sidecar = row.imagePath?.let { File(dir, it.removeSuffix(".png") + ".json") }
            val json = sidecar?.takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText(Charsets.UTF_8)) }.getOrNull() }
            val options = json?.optJSONArray("options")?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    array.optJSONObject(index)?.let { it.optString("label") to it.optString("text") }
                        ?.takeIf { it.first.isNotBlank() && it.second.isNotBlank() }
                }
            }.orEmpty()
            AuditQuestion(row.questionId, row.chapter, row.number, flagsFromJson(row.flagsJson),
                json?.optString("question").orEmpty(), options, json?.optString("source").orEmpty(),
                row.answerLabel, json?.optString("chapter_title").orEmpty())
        }.sortedWith(compareBy<AuditQuestion>({ it.chapter }, { it.number }, { it.questionId }))
    }

    suspend fun updateTextQuestion(
        bookId: Long, questionId: String, stem: String, options: List<Pair<String, String>>,
        sourceText: String, answerLetter: String?,
    ) = withContext(Dispatchers.IO) {
        require(stem.isNotBlank()) { "Question text is required" }
        val book = database.bookDao().findById(bookId) ?: error("Book not found")
        require(book.style == "text") { "Question editing is only available for text books" }
        val row = database.questionDao().find(bookId, questionId) ?: error("Question not found")
        val image = row.imagePath ?: error("Text question image is missing")
        val dir = File(libraryDir(app), book.dirName)
        val cleanOptions = options.filter { it.second.isNotBlank() }.map { it.first to it.second.trim() }
        val answer = answerLetter?.takeIf { it in setOf("الف", "ب", "ج", "د") }
        val answerLabel = answer?.let { letter -> cleanOptions.firstOrNull { it.first == letter }?.second?.let { "$letter) $it" } ?: letter }
        val sidecar = File(dir, image.removeSuffix(".png") + ".json")
        val json = if (sidecar.isFile) JSONObject(sidecar.readText(Charsets.UTF_8)) else JSONObject()
        json.put("qid", questionId).put("number", row.number).put("chapter_title", json.optString("chapter_title"))
            .put("question", stem.trim()).put("source", sourceText.trim())
            .put("options", optionsJson(cleanOptions))
        sidecar.parentFile?.mkdirs()
        sidecar.writeText(json.toString(), Charsets.UTF_8)
        TextPackageImageRenderer.render(
            TextPackageQuestion(questionId, row.chapter, row.number, json.optString("chapter_title"), stem.trim(), sourceText.trim(), cleanOptions, answerLabel, flagsFromJson(row.flagsJson)),
            File(dir, image),
        )
        ensureTextSourceJson(bookId, dir)
        updateQuestionSource(dir, questionId, row.chapter, row.number, json.optString("chapter_title"), stem.trim(), sourceText.trim(), cleanOptions, answer, answerLabel)
        val retainedFlags = flagsFromJson(row.flagsJson).filterNot { it == "answer_missing" || it == "options<4" }
        val updatedFlags = retainedFlags + buildList {
            if (cleanOptions.size < 4) add("options<4")
            if (answerLabel == null) add("answer_missing")
        }
        database.questionDao().upsert(listOf(row.copy(answerLabel = answerLabel, flagsJson = JSONArray(updatedFlags).toString())))
    }

    suspend fun addTextQuestion(
        bookId: Long, chapter: Int, number: Int, chapterTitle: String, stem: String,
        options: List<Pair<String, String>>, sourceText: String, answerLetter: String?,
    ): String = withContext(Dispatchers.IO) {
        require(chapter > 0) { "Choose a chapter" }
        require(stem.isNotBlank()) { "Question text is required" }
        val book = database.bookDao().findById(bookId) ?: error("Book not found")
        require(book.style == "text") { "Question editing is only available for text books" }
        val dao = database.questionDao()
        val all = dao.forBook(bookId)
        val chapterRows = all.filter { it.chapter == chapter }.sortedBy { it.number }
        val insertionNumber = number.coerceIn(1, (chapterRows.maxOfOrNull { it.number } ?: 0) + 1)
        var id: String
        do { id = "manual_text_${UUID.randomUUID()}" } while (dao.find(bookId, id) != null)
        val cleanOptions = options.filter { it.second.isNotBlank() }.map { it.first to it.second.trim() }
        val answer = answerLetter?.takeIf { it in setOf("الف", "ب", "ج", "د") }
        val answerLabel = answer?.let { letter -> cleanOptions.firstOrNull { it.first == letter }?.second?.let { "$letter) $it" } ?: letter }
        val image = "images/text_$id.png"
        val dir = File(libraryDir(app), book.dirName)
        TextPackageImageRenderer.render(TextPackageQuestion(id, chapter, insertionNumber, chapterTitle, stem.trim(), sourceText.trim(), cleanOptions, answerLabel, emptyList()), File(dir, image))
        File(dir, image.removeSuffix(".png") + ".json").writeText(
            JSONObject().put("qid", id).put("number", insertionNumber).put("chapter_title", chapterTitle)
                .put("question", stem.trim()).put("source", sourceText.trim()).put("options", optionsJson(cleanOptions)).toString(), Charsets.UTF_8,
        )
        val numbering = insertTextQuestionNumber(chapterRows.map { TextQuestionNumber(it.questionId, it.number) }, insertionNumber, id)
        val newPosition = (all.maxOfOrNull { it.position } ?: -1) + 1
        val newSortKey = (all.maxOfOrNull { it.sortKey } ?: -1L) + 1L
        database.withTransaction {
            dao.upsert(chapterRows.mapNotNull { row -> numbering.firstOrNull { it.qid == row.questionId }?.let { row.copy(number = it.number) } } +
                QuestionEntity(
                    bookId, id, chapter, insertionNumber, newPosition, image, answerLabel, null,
                    if (answerLabel == null) JSONArray(listOf("answer_missing")).toString() else "[]",
                    sortKey = newSortKey,
                ))
        }
        ensureTextSourceJson(bookId, dir)
        updateQuestionSource(dir, id, chapter, insertionNumber, chapterTitle, stem.trim(), sourceText.trim(), cleanOptions, answer, answerLabel)
        persistTextChapterNumbering(bookId, dir, chapter, numbering)
        id
    }

    suspend fun deleteTextQuestion(bookId: Long, questionId: String, renumberFollowing: Boolean) = withContext(Dispatchers.IO) {
        val book = database.bookDao().findById(bookId) ?: error("Book not found")
        require(book.style == "text") { "Question editing is only available for text books" }
        val dao = database.questionDao()
        val dir = File(libraryDir(app), book.dirName)
        ensureTextSourceJson(bookId, dir)
        val row = dao.find(bookId, questionId) ?: return@withContext
        if (row.removed) return@withContext
        val chapterRows = dao.forBook(bookId).filter { it.chapter == row.chapter }
        val numbering = deleteTextQuestionNumber(chapterRows.map { TextQuestionNumber(it.questionId, it.number) }, questionId, renumberFollowing)
        database.withTransaction {
            dao.upsert(chapterRows.mapNotNull { current ->
                if (current.questionId == questionId) current.copy(number = 0, removed = true)
                else numbering.firstOrNull { it.qid == current.questionId }?.let { current.copy(number = it.number) }
            })
        }
        val source = File(dir, "questions_answers.json")
        if (source.isFile) {
            val root = JSONObject(source.readText(Charsets.UTF_8))
            root.put("questions", removeByQid(root.optJSONArray("questions") ?: JSONArray(), questionId))
            root.put("answers", removeByQid(root.optJSONArray("answers") ?: JSONArray(), questionId))
            source.writeText(root.toString(), Charsets.UTF_8)
        }
        com.mcqbooks.study.data.importer.recordDeletedTextQuestion(dir, questionId)
        persistTextChapterNumbering(bookId, dir, row.chapter, numbering)
    }

    private suspend fun ensureTextSourceJson(bookId: Long, dir: File) {
        val source = File(dir, "questions_answers.json")
        if (source.isFile) return
        val questions = JSONArray()
        val answers = JSONArray()
        database.questionDao().forBook(bookId).forEach { row ->
            val image = row.imagePath ?: return@forEach
            val sidecar = File(dir, image.removeSuffix(".png") + ".json")
            val json = sidecar.takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText(Charsets.UTF_8)) }.getOrNull() } ?: return@forEach
            val record = JSONObject().put("qid", row.questionId).put("chapter_no", row.chapter)
                .put("chapter_title", json.optString("chapter_title")).put("number", row.number)
                .put("question", json.optString("question")).put("source", json.optString("source"))
            val options = json.optJSONArray("options")
            val labels = listOf("الف", "ب", "ج", "د")
            val keys = listOf("option_a", "option_b", "option_c", "option_d")
            labels.forEachIndexed { index, label ->
                val value = (0 until (options?.length() ?: 0)).mapNotNull { options?.optJSONObject(it) }
                    .firstOrNull { it.optString("label") == label }?.optString("text").orEmpty()
                record.put(keys[index], value)
            }
            questions.put(record)
            val answer = labels.firstOrNull { row.answerLabel?.startsWith(it) == true }
            if (answer != null) {
                val answerText = (0 until (options?.length() ?: 0)).mapNotNull { options?.optJSONObject(it) }
                    .firstOrNull { it.optString("label") == answer }?.optString("text").orEmpty()
                answers.put(JSONObject().put("qid", row.questionId).put("answer", answer).put("answer_text", answerText).put("status", "manual"))
            }
        }
        source.writeText(JSONObject().put("questions", questions).put("answers", answers).toString(), Charsets.UTF_8)
    }

    private suspend fun persistTextChapterNumbering(
        bookId: Long, dir: File, chapter: Int, numbering: List<TextQuestionNumber>,
    ) {
        val source = File(dir, "questions_answers.json")
        val sourceRoot = if (source.isFile) JSONObject(source.readText(Charsets.UTF_8)) else JSONObject()
        val sourceRows = sourceRoot.optJSONArray("questions") ?: JSONArray()
        val bookFile = File(dir, "book.json")
        val bookRoot = if (bookFile.isFile) JSONObject(bookFile.readText(Charsets.UTF_8)) else JSONObject()
        val bookRows = bookRoot.optJSONArray("questions") ?: JSONArray()
        val localEditsFile = File(dir, "local_question_edits.json")
        val localEditsRoot = if (localEditsFile.isFile) JSONObject(localEditsFile.readText(Charsets.UTF_8)) else JSONObject()
        val localEdits = localEditsRoot.optJSONArray("edits") ?: JSONArray()
        for (numbered in numbering) {
            val row = database.questionDao().find(bookId, numbered.qid) ?: continue
            val image = row.imagePath ?: continue
            val sidecar = File(dir, image.removeSuffix(".png") + ".json")
            if (sidecar.isFile) {
                val json = JSONObject(sidecar.readText(Charsets.UTF_8)).put("number", numbered.number)
                sidecar.writeText(json.toString(), Charsets.UTF_8)
                val options = json.optJSONArray("options")?.let { array -> (0 until array.length()).mapNotNull { i ->
                    array.optJSONObject(i)?.let { it.optString("label") to it.optString("text") }
                } }.orEmpty()
                TextPackageImageRenderer.render(
                    TextPackageQuestion(numbered.qid, chapter, numbered.number, json.optString("chapter_title"),
                        json.optString("question"), json.optString("source"), options, row.answerLabel, flagsFromJson(row.flagsJson)),
                    File(dir, image),
                )
            }

            for (index in 0 until sourceRows.length()) {
                val item = sourceRows.optJSONObject(index) ?: continue
                if (item.optString("qid") == numbered.qid) {
                    if (item.optInt("number", numbered.number) != numbered.number) {
                        item.put("number", numbered.number)
                        val labels = listOf("الف", "ب", "ج", "د")
                        val answerLetter = labels.firstOrNull { row.answerLabel?.startsWith(it) == true }
                        val sidecarOptions = sidecarOptionsFor(dir, image)
                        val answerText = sidecarOptions.firstOrNull { it.first == answerLetter }?.second
                        val editRecord = JSONObject(item.toString()).put("answer", answerLetter.orEmpty()).put("answer_text", answerText.orEmpty())
                        val editIndex = (0 until localEdits.length()).firstOrNull { localEdits.optJSONObject(it)?.optString("qid") == numbered.qid }
                        if (editIndex == null) localEdits.put(editRecord) else localEdits.put(editIndex, editRecord)
                    }
                    break
                }
            }
            for (index in 0 until bookRows.length()) {
                val item = bookRows.optJSONObject(index) ?: continue
                if (item.optString("id") == numbered.qid) { item.put("number", numbered.number); break }
            }
            for (index in 0 until localEdits.length()) {
                val item = localEdits.optJSONObject(index) ?: continue
                if (item.optString("qid") == numbered.qid) { item.put("number", numbered.number); break }
            }
        }
        sourceRoot.put("questions", sourceRows)
        if (source.isFile) source.writeText(sourceRoot.toString(), Charsets.UTF_8)
        if (bookFile.isFile) { bookRoot.put("questions", bookRows); bookFile.writeText(bookRoot.toString(), Charsets.UTF_8) }
        if (localEditsFile.isFile || localEdits.length() > 0) {
            localEditsRoot.put("format", 1).put("edits", localEdits)
            if (!localEditsRoot.has("deleted")) localEditsRoot.put("deleted", JSONArray())
            localEditsFile.writeText(localEditsRoot.toString(), Charsets.UTF_8)
        }
    }

    private fun sidecarOptionsFor(dir: File, image: String): List<Pair<String, String>> {
        val file = File(dir, image.removeSuffix(".png") + ".json")
        val json = runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrNull() ?: return emptyList()
        val array = json.optJSONArray("options") ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { it.optString("label") to it.optString("text") }
        }
    }

    private fun optionsJson(options: List<Pair<String, String>>) = JSONArray().apply {
        options.forEach { (label, text) -> put(JSONObject().put("label", label).put("text", text)) }
    }

    private fun removeByQid(source: JSONArray, qid: String): JSONArray = JSONArray().apply {
        for (index in 0 until source.length()) {
            val row = source.optJSONObject(index) ?: continue
            if (row.optString("qid") != qid) put(row)
        }
    }

    private fun updateQuestionSource(
        dir: File, qid: String, chapter: Int, number: Int, chapterTitle: String, stem: String,
        sourceText: String, options: List<Pair<String, String>>, answer: String?, answerLabel: String?,
    ) {
        val source = File(dir, "questions_answers.json")
        val root = if (source.isFile) JSONObject(source.readText(Charsets.UTF_8)) else JSONObject()
        val questions = root.optJSONArray("questions") ?: JSONArray()
        var questionIndex = -1
        for (index in 0 until questions.length()) if (questions.optJSONObject(index)?.optString("qid") == qid) { questionIndex = index; break }
        val record = if (questionIndex >= 0) questions.getJSONObject(questionIndex) else JSONObject()
        record.put("qid", qid).put("chapter_no", chapter).put("chapter_title", chapterTitle).put("number", number)
            .put("question", stem).put("source", sourceText)
        val keys = listOf("option_a", "option_b", "option_c", "option_d")
        val labels = listOf("الف", "ب", "ج", "د")
        labels.forEachIndexed { index, label -> record.put(keys[index], options.firstOrNull { it.first == label }?.second.orEmpty()) }
        if (questionIndex < 0) questions.put(record)
        com.mcqbooks.study.data.importer.recordLocalTextQuestionEdit(
            dir, record, answer, options.firstOrNull { it.first == answer }?.second,
        )
        root.put("questions", questions)
        val answers = root.optJSONArray("answers") ?: JSONArray()
        var answerIndex = -1
        for (index in 0 until answers.length()) if (answers.optJSONObject(index)?.optString("qid") == qid) { answerIndex = index; break }
        if (answer.isNullOrBlank()) {
            root.put("answers", removeByQid(answers, qid))
        } else {
            val optionText = options.firstOrNull { it.first == answer }?.second.orEmpty()
            val answerRecord = (if (answerIndex >= 0) answers.getJSONObject(answerIndex) else JSONObject())
                .put("qid", qid).put("answer", answer).put("answer_text", optionText).put("status", "manual")
            if (answerIndex < 0) answers.put(answerRecord)
            root.put("answers", answers)
        }
        source.writeText(root.toString(), Charsets.UTF_8)

        val bookFile = File(dir, "book.json")
        if (bookFile.isFile) {
            val bookRoot = JSONObject(bookFile.readText(Charsets.UTF_8))
            val rows = bookRoot.optJSONArray("questions") ?: JSONArray()
            var found = false
            for (index in 0 until rows.length()) {
                val item = rows.optJSONObject(index) ?: continue
                if (item.optString("id") == qid) { item.put("number", number).put("answer", answerLabel ?: JSONObject.NULL); found = true; break }
            }
            if (!found) rows.put(JSONObject().put("id", qid).put("chapter", chapter).put("number", number)
                .put("image", "images/text_$qid.png").put("answer", answerLabel ?: JSONObject.NULL).put("flags", JSONArray()))
            bookRoot.put("questions", rows)
            bookFile.writeText(bookRoot.toString(), Charsets.UTF_8)
        }
    }

    val data: StateFlow<BookData?> = bookId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(null)
            } else {
                database.questionDao().observeForBook(id).map { questions ->
                    val book = database.bookDao().findById(id)
                    BookData(
                        bookId = id,
                        name = book?.name.orEmpty(),
                        bookDir = File(libraryDir(app), book?.dirName.orEmpty()),
                        questions = questions.filter { !it.removed },
                        style = book?.style,
                    )
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Live chapter counters (found, in the book, status). null while loading. */
    val chapters: StateFlow<BookChapters?> = bookId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(null)
            } else {
                app.library.chapters(id).map { BookChapters(id, it) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The open book with its source kind. null while loading. */
    val book: StateFlow<LibraryBook?> = bookId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(null)
            } else {
                app.library.books().map { list -> list.firstOrNull { it.id == id } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val engineState: StateFlow<EngineState> = app.engine.state

    fun open(id: Long) {
        bookId.value = id
    }

    /** The filters used last for this chapter selection, so resuming is one tap. */
    suspend fun lastOptions(bookId: Long, chapters: Set<Int>): SessionOptions {
        val latest = database.sessionStateDao().latest(bookId, chaptersToText(chapters))
        val roundNumber = database.studyRoundDao().latest(bookId)?.roundNumber ?: 1
        return (latest?.let { SessionOptions.fromKey(it.mode) } ?: SessionOptions(chapters = chapters))
            .copy(roundNumber = roundNumber)
    }

    suspend fun roundCoverage(bookId: Long, roundNumber: Int): RoundCoverageState {
        val questions = activeQuestions(bookId)
        val dao = database.studyRoundDao()
        var round = dao.find(bookId, roundNumber)
        if (round == null) {
            val ids = selectRoundQuestionIds(questions, roundNumber, app.settings.roundStudySettings.value)
            round = StudyRoundEntity(bookId, roundNumber, encodeIds(ids), System.currentTimeMillis())
            dao.upsertRound(round)
        }
        val decodedScope = decodeIds(round.scopeQuestionIds)
        val scope = (if (decodedScope.isEmpty() && roundNumber == 1) questions.map { it.questionId } else decodedScope)
            .filter { id -> questions.any { it.questionId == id } }
        if (scope != decodedScope) dao.upsertRound(round.copy(scopeQuestionIds = encodeIds(scope)))
        val visited = dao.visitedIds(bookId, roundNumber).filter { it in scope }
        return RoundCoverageState(roundNumber, scope.size, visited.size, scope.toSet(), visited.toSet(), calculateRoundCoverage(questions, scope, visited))
    }

    suspend fun savedSession(bookId: Long, options: SessionOptions): SavedSession? {
        val state = database.sessionStateDao().find(bookId, options.key()) ?: return null
        val ids = decodeIds(state.questionIds)
        if (ids.isEmpty()) return null
        return SavedSession(resumeIndex(ids, state.questionId, state.index) + 1, ids.size)
    }

    private suspend fun activeQuestions(bookId: Long): List<QuestionEntity> =
        database.questionDao().forBook(bookId).filter { !it.removed }

    /** Creates a new session (replacing a saved one with the same filters), then calls [onReady]. */
    fun start(bookId: Long, options: SessionOptions, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val seed = System.nanoTime()
            val questions = activeQuestions(bookId)
            val roundDao = database.studyRoundDao()
            val roundNumber = options.roundNumber.coerceAtLeast(1)
            var round = roundDao.find(bookId, roundNumber)
            if (round == null) {
                val scope = selectRoundQuestionIds(questions, roundNumber, app.settings.roundStudySettings.value)
                round = StudyRoundEntity(bookId, roundNumber, encodeIds(scope), System.currentTimeMillis())
                roundDao.upsertRound(round)
            }
            val decodedScope = decodeIds(round.scopeQuestionIds)
            val liveIds = questions.map { it.questionId }.toSet()
            val scope = (if (decodedScope.isEmpty() && roundNumber == 1) questions.map { it.questionId } else decodedScope).filter { it in liveIds }
            if (scope != decodedScope) roundDao.upsertRound(round.copy(scopeQuestionIds = encodeIds(scope)))
            val scopeIds = scope.toSet()
            val visited = roundDao.visitedIds(bookId, roundNumber).toSet()
            val events = roundDao.allStarEvents(bookId)
            val matchingIds = buildSession(questions, options, seed)
            val matchingSet = matchingIds.toSet()
            val historyOrdered = filterAndSortByStarHistory(
                questions, events, options.starHistoryFilter, options.starHistoryRound, options.starHistorySort,
            ).map { it.questionId }.filter { it in matchingSet }
            val orderedIds = if (options.shuffled) matchingIds.filter { it in historyOrdered.toSet() } else historyOrdered
            val ids = orderedIds.filter { it in scopeIds && it !in visited }
            if (ids.isEmpty()) return@launch
            saveSession(bookId, options, seed, ids, index = 0)
            onReady(options.key())
        }
    }

    /**
     * Used by the browse grid: a plain in-order session over one chapter that opens at
     * [questionId]. It replaces the saved "all questions, in order" session of that chapter.
     */
    fun openAt(bookId: Long, chapter: Int, questionId: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            val roundNumber = database.studyRoundDao().latest(bookId)?.roundNumber ?: 1
            val options = SessionOptions(chapters = setOf(chapter), roundNumber = roundNumber)
            val ids = buildSession(activeQuestions(bookId), options, seed = 0L)
            val index = ids.indexOf(questionId)
            if (index < 0) return@launch
            saveSession(bookId, options, seed = 0L, ids = ids, index = index)
            onReady(options.key())
        }
    }

    private suspend fun saveSession(
        bookId: Long,
        options: SessionOptions,
        seed: Long,
        ids: List<String>,
        index: Int,
    ) {
        database.sessionStateDao().upsert(
            SessionStateEntity(
                bookId = bookId,
                mode = options.key(),
                shuffled = options.shuffled,
                seed = seed,
                index = index,
                questionId = ids[index],
                chapters = options.chaptersText,
                updatedAt = System.currentTimeMillis(),
                questionIds = encodeIds(ids),
            ),
        )
    }

    fun setStarred(bookId: Long, questionId: String, starred: Boolean) {
        viewModelScope.launch {
            database.withTransaction {
                val questionDao = database.questionDao()
                val row = questionDao.find(bookId, questionId) ?: return@withTransaction
                if (row.starred == starred) return@withTransaction
                val roundNumber = database.studyRoundDao().latest(bookId)?.roundNumber ?: 1
                if (starred) questionDao.addStarHit(bookId, questionId) else questionDao.clearStar(bookId, questionId)
                database.studyRoundDao().insertStarEvent(
                    StarEventEntity(bookId = bookId, questionId = questionId, roundNumber = roundNumber,
                        starred = starred, changedAt = System.currentTimeMillis()),
                )
            }
        }
    }

    /** Clears seen only. Stars are never touched. [chapters] empty means the whole book. */
    fun startNewRound(bookId: Long, chapters: Set<Int>) {
        viewModelScope.launch {
            database.withTransaction {
                val dao = database.questionDao()
                val questions = dao.forBook(bookId)
                val rounds = database.studyRoundDao()
                val currentRound = rounds.latest(bookId) ?: return@withTransaction
                if (currentRound.completedAt == null) return@withTransaction
                val next = currentRound.roundNumber + 1
                if (rounds.find(bookId, next) != null) return@withTransaction
                val target = questions.filter { chapters.isEmpty() || it.chapter in chapters }
                val scope = selectRoundQuestionIds(target, next, app.settings.roundStudySettings.value)
                val selected = scope.toSet()
                dao.upsert(target.filter { it.questionId in selected }.map { it.copy(seen = false) })
                rounds.upsertRound(
                    StudyRoundEntity(bookId, next, encodeIds(scope), System.currentTimeMillis()),
                )
            }
        }
    }

    /** Clears stars only. Seen state is never touched. [chapters] empty means the whole book. */
    fun clearStars(bookId: Long, chapters: Set<Int>) {
        viewModelScope.launch {
            database.withTransaction {
                val dao = database.questionDao()
                val current = dao.forBook(bookId)
                val roundNumber = database.studyRoundDao().latest(bookId)?.roundNumber ?: 1
                val changed = clearedStars(current, chapters)
                dao.upsert(changed)
                val now = System.currentTimeMillis()
                changed.forEach { row ->
                    database.studyRoundDao().insertStarEvent(
                        StarEventEntity(bookId = bookId, questionId = row.questionId, roundNumber = roundNumber,
                            starred = false, changedAt = now),
                    )
                }
            }
        }
    }

    /** Runs the extractor again on the stored source; stars and edits are kept. */
    fun setExpectedCount(bookId: Long, chapter: Int, value: Int?) {
        viewModelScope.launch { app.library.setActualCount(bookId, chapter, value) }
    }

    fun recut(bookId: Long) = app.engine.recut(bookId)

    /** Gives a book imported from a PC folder its pages. */
    fun attachPdf(bookId: Long, uri: Uri) = app.engine.attachPdf(bookId, uri)

    fun cancelEngine() = app.engine.cancel()
    fun dismissEngine() = app.engine.dismiss()

    /** The only way anything is removed: the book, its progress and its files. */
    fun deleteBook(bookId: Long) {
        viewModelScope.launch {
            database.sessionStateDao().deleteForBook(bookId)
            app.library.deleteBook(bookId)
        }
    }
}
