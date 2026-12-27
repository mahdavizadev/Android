package com.mcqbooks.study.data.facts

import android.content.Context
import androidx.room.withTransaction
import android.util.JsonReader
import android.util.JsonToken
import java.io.InputStream
import java.io.InputStreamReader
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.db.FactForgotEntity
import com.mcqbooks.study.data.db.FactsMetaEntity
import com.mcqbooks.study.data.db.FactHardEntity
import com.mcqbooks.study.data.db.FactsChapterStateEntity
import com.mcqbooks.study.data.db.FactReadProgressEntity
import com.mcqbooks.study.data.db.FactStudiedEntity
import com.mcqbooks.study.data.db.FactsRoundEntity
import com.mcqbooks.study.data.db.FactsTopicStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.io.OutputStreamWriter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int

class FactsRepository(context: Context, private val db: AppDatabase) {
    private val dao = db.factsDao()
    private val readerDao = db.factsReaderDao()
    private val prefs = context.getSharedPreferences("facts_ui", Context.MODE_PRIVATE)
    val facts: Flow<List<FactEntity>> = dao.observeAllFacts()
    val readerFacts: Flow<List<FactEntity>> = readerDao.observeReaderFacts()
    suspend fun allFactsForPdf(): List<FactEntity> = readerDao.allReaderFacts()
    /** Must be called from Dispatchers.IO; only one image blob is read per request. */
    fun imageForPdf(id: String): String? = readerDao.imageForPrint(id)
    suspend fun imageIds(): Set<String> = readerDao.idsWithImage().toSet()

    suspend fun readerImages(ids: List<String>): Map<String, String> {
        if (ids.isEmpty()) return emptyMap()
        return readerDao.visibleFactsWithImages(ids).mapNotNull { fact ->
            fact.image?.takeIf { it.isNotBlank() }?.let { fact.id to it }
        }.toMap()
    }

    /**
     * Streams selected import files record-by-record. Database writes happen in
     * one Room transaction, so any malformed file rolls back the complete import.
     */
    suspend fun importStreams(streams: List<InputStream>): FactsImportSummary = withContext(Dispatchers.IO) {
        require(streams.isNotEmpty()) { "Choose at least one facts JSON file." }
        var newCount = 0
        var updated = 0
        var unchanged = 0
        var keptChanges = 0
        var removed = 0
        var editedRemoved = 0
        val ids = HashSet<String>()
        val removeIds = LinkedHashSet<String>()
        val keptOnRemove = linkedSetOf<String>()
        val conflicts = linkedMapOf<String, FactsImportConflict>()
        try {
            db.withTransaction {
                var nextOrder = (dao.maxFactSortOrder() ?: 0L) + 1L
                val now = System.currentTimeMillis()
                val previousTopicStates = dao.allTopicStates()
                val importedChapters = linkedMapOf<Pair<String, String>, MutableSet<Int>>()
                streams.forEachIndexed { fileIndex, stream ->
                    val reader = JsonReader(InputStreamReader(stream, Charsets.UTF_8))
                    var format: String? = null
                    var version: Int? = null
                    var sawFacts = false
                    var recordIndex = 0
                    try {
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "format" -> format = reader.nextString()
                                "version" -> version = reader.nextInt()
                                "facts" -> {
                                    require(!sawFacts) { "File ${fileIndex + 1}: duplicate facts arrays." }
                                    sawFacts = true
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        recordIndex++
                                        val incoming = try {
                                            val obj = readBackupJsonValue(reader).jsonObject
                                            val oneFactFile = buildJsonObject {
                                                put("format", JsonPrimitive("mcqbooks-facts"))
                                                put("version", JsonPrimitive(1))
                                                put("facts", JsonArray(listOf(obj)))
                                            }.toString()
                                            FactsImportParser.parse(listOf(oneFactFile)).facts.single()
                                        } catch (e: Exception) {
                                            throw IllegalArgumentException("File ${fileIndex + 1}, record $recordIndex: ${e.message ?: "invalid fact"}.")
                                        }
                                        require(ids.add(incoming.id)) { "File ${fileIndex + 1}, record $recordIndex: duplicate id '${incoming.id}' in the selected files." }
                                        val old = dao.findFact(incoming.id)
                                        if (old != null) {
                                            if (old.book == incoming.book && old.topic == incoming.topic) {
                                                importedChapters.getOrPut(old.book to old.topic) { linkedSetOf() }.add(incoming.chapter)
                                            }
                                        }
                                        val merged = mergeImportedFact(old, incoming, nextOrder, now)
                                        // "Yours" is what stays in the app after the merge, so "Keep mine" is exact.
                                        if (old != null) factsImportConflict(merged.fact, incoming)?.let { conflicts[incoming.id] = it.copy(incoming = it.incoming?.copy(image = null)) }
                                        if (old == null) nextOrder++
                                        dao.upsertFact(merged.fact)
                                        when (merged.kind) {
                                            FactMergeKind.NEW -> newCount++
                                            FactMergeKind.UPDATED -> updated++
                                            FactMergeKind.UNCHANGED -> unchanged++
                                        }
                                        if (merged.keptUserChanges) keptChanges++
                                    }
                                    reader.endArray()
                                }
                                "remove" -> {
                                    reader.beginArray()
                                    while (reader.hasNext()) {
                                        require(reader.peek() == JsonToken.STRING) { "File ${fileIndex + 1}: remove ids must be text." }
                                        val id = reader.nextString()
                                        require(id.isNotBlank()) { "File ${fileIndex + 1}: remove contains an empty id." }
                                        removeIds += id
                                    }
                                    reader.endArray()
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                        require(format == "mcqbooks-facts" && version == 1) { "File ${fileIndex + 1}: unsupported facts JSON format or version." }
                        require(sawFacts) { "File ${fileIndex + 1}: facts must be a list." }
                    } finally {
                        reader.close()
                    }
                }
                previousTopicStates.filter { it.done }.forEach { state ->
                    importedChapters[state.book to state.topic].orEmpty().forEach { chapter ->
                        if (chapter != state.chapter) dao.upsertTopicState(state.copy(chapter = chapter))
                    }
                }
                removeIds.forEach { id ->
                    val old = dao.findFact(id) ?: return@forEach
                    if (old.deleted || old.mine) return@forEach
                    factsImportConflict(old, null)?.let { conflicts[id] = it }
                    if (shouldKeepFactOnImportRemoval(old)) {
                        editedRemoved++
                        keptChanges++
                        keptOnRemove += id
                    } else {
                        dao.upsertFact(old.copy(deleted = true))
                        removed++
                    }
                }
            }
        } finally {
            streams.forEach { runCatching { it.close() } }
        }
        FactsImportSummary(newCount, updated, unchanged, keptChanges, removed, editedRemoved, keptOnRemove.toList(), conflicts.values.toList())
    }

    suspend fun importFiles(contents: List<String>): FactsImportSummary = withContext(Dispatchers.IO) {
        val batch = FactsImportParser.parse(contents) // validate every file before touching the database
        var newCount = 0
        var updated = 0
        var unchanged = 0
        var keptChanges = 0
        var removed = 0
        var editedRemoved = 0
        val keptOnRemove = linkedSetOf<String>()
        val conflicts = linkedMapOf<String, FactsImportConflict>()
        db.withTransaction {
            val oldRows = dao.allFacts().associateBy { it.id }
            batch.facts.forEach { incoming ->
                val old = oldRows[incoming.id] ?: return@forEach
                factsImportConflict(old, incoming)?.let { conflicts[incoming.id] = it }
            }
            batch.removeIds.forEach { id ->
                val old = oldRows[id] ?: return@forEach
                if (!old.deleted) factsImportConflict(old, null)?.let { conflicts[id] = it }
            }
            var nextOrder = (oldRows.values.maxOfOrNull { it.sortOrder } ?: 0L) + 1L
            val now = System.currentTimeMillis()
            val previousTopicStates = dao.allTopicStates()
            previousTopicStates.filter { it.done }.forEach { state ->
                val chapters = importedChaptersForTopic(oldRows, batch.facts, state.book, state.topic)
                chapters.forEach { chapter ->
                    if (chapter != state.chapter) dao.upsertTopicState(state.copy(chapter = chapter))
                }
            }
            for (incoming in batch.facts) {
                val old = oldRows[incoming.id]
                val merged = mergeImportedFact(old, incoming, nextOrder, now)
                if (old == null) nextOrder++
                dao.upsertFact(merged.fact)
                when (merged.kind) {
                    FactMergeKind.NEW -> newCount++
                    FactMergeKind.UPDATED -> updated++
                    FactMergeKind.UNCHANGED -> unchanged++
                }
                if (merged.keptUserChanges) keptChanges++
            }
            for (id in batch.removeIds) {
                val old = dao.findFact(id) ?: continue
                if (old.deleted || old.mine) continue
                if (shouldKeepFactOnImportRemoval(old)) {
                    editedRemoved++
                    keptChanges++
                    keptOnRemove += id
                } else {
                    dao.upsertFact(old.copy(deleted = true))
                    removed++
                }
            }
        }
        FactsImportSummary(newCount, updated, unchanged, keptChanges, removed, editedRemoved, keptOnRemove.toList(), conflicts.values.toList())
    }

    /** Apply one explicitly selected incoming text/Final 70 value; Keep mine is the default no-op. */
    suspend fun useImportedConflict(conflict: FactsImportConflict) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val old = dao.findFact(conflict.id) ?: return@withTransaction
            if (conflict.fileRemoved) {
                dao.upsertFact(old.copy(deleted = true))
            } else {
                val incoming = conflict.incoming ?: return@withTransaction
                val overrides = runCatching { Json.parseToJsonElement(old.overridesJson).jsonObject.toMutableMap() }
                    .getOrDefault(mutableMapOf())
                overrides.remove("text")
                overrides.remove("final70")
                dao.upsertFact(old.copy(
                    text = incoming.text,
                    final70 = incoming.final70,
                    overridesJson = JsonObject(overrides).toString(),
                    deleted = false,
                ))
            }
        }
    }

    suspend fun addMine(
        book: String, topic: String, page: Int, text: String, stars: Int, type: String,
        drugs: String, table: String, row: String, col: String, chapter: Int = 0, chapterTitle: String = "",
    ): String {
        require(book.isNotBlank() && topic.isNotBlank() && text.isNotBlank()) { "Book, topic and fact text are required." }
        require(stars in 1..3 && type in setOf("number", "drug", "sign", "most-common", "exception", "criteria", "pathology", "other"))
        require(listOf(table, row, col).count { it.isNotBlank() } == 0 || listOf(table, row, col).all { it.isNotBlank() })
        val all = dao.allFacts()
        val id = "mine-${java.util.UUID.randomUUID()}"
        dao.upsertFact(FactEntity(id, book.trim(), topic.trim(), page.coerceAtLeast(0), text.trim(), stars, type,
            drugs.trim(), table.trim(), row.trim(), col.trim(), false, true, null, null, "{}", false,
            (all.maxOfOrNull { it.sortOrder } ?: 0L) + 1L, System.currentTimeMillis()).copy(chapter = chapter.coerceAtLeast(0), chapterTitle = chapterTitle.trim()))
        return id
    }

    suspend fun edit(id: String, text: String, stars: Int, type: String, drugs: String) {
        require(text.isNotBlank() && stars in 1..3 && type in setOf("number", "drug", "sign", "most-common", "exception", "criteria", "pathology", "other"))
        val old = dao.findFact(id) ?: return
        val normalized = normalizedFactOverrides(old, text, stars, type, drugs)
        dao.upsertFact(old.copy(overridesJson = normalized))
    }

    suspend fun setFinal70(id: String, selected: Boolean) {
        val old = dao.findFact(id) ?: return
        val overrides = runCatching { Json.parseToJsonElement(old.overridesJson).jsonObject.toMutableMap() }.getOrDefault(mutableMapOf())
        if (selected == old.final70) overrides.remove("final70") else overrides["final70"] = JsonPrimitive(selected)
        dao.upsertFact(old.copy(overridesJson = JsonObject(overrides).toString()))
    }

    /** One transaction, so a whole row or table refreshes the screen once. */
    suspend fun setFinal70(ids: List<String>, selected: Boolean) {
        db.withTransaction { ids.forEach { setFinal70(it, selected) } }
    }

    suspend fun addStudied(ids: List<String>) {
        if (ids.isEmpty()) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val already = dao.allStudied().mapTo(HashSet()) { it.factId }
            dao.upsertStudiedAll(ids.filterNot { it in already }.map { FactStudiedEntity(it, now) })
        }
    }

    /** Chunked: older Android limits the number of values in one query. */
    suspend fun removeStudied(ids: List<String>) {
        db.withTransaction { ids.chunked(500).forEach { dao.clearStudiedIds(it) } }
    }

    /** Full rows (with pictures) for the Final 70 JSON export. */
    suspend fun final70ExportJson(): String = withContext(Dispatchers.IO) { buildFinal70ExportJson(dao.allFacts()) }

    suspend fun delete(id: String) { dao.findFact(id)?.let { dao.upsertFact(it.copy(deleted = true)) } }
    suspend fun restore(id: String) { dao.findFact(id)?.let { dao.upsertFact(it.copy(deleted = false)) } }
    suspend fun toggleForgot(id: String) {
        if (dao.allForgot().any { it.factId == id }) dao.clearForgot(id)
        else dao.upsertForgot(FactForgotEntity(id, System.currentTimeMillis()))
    }
    suspend fun forgotIds(): Set<String> = dao.allForgot().map { it.factId }.toSet()

    suspend fun currentRound(): Int {
        val rounds = dao.allFactsRounds()
        if (rounds.isEmpty()) {
            dao.upsertFactsRound(FactsRoundEntity(1, System.currentTimeMillis()))
            return 1
        }
        return rounds.maxOf { it.roundNumber }
    }

    suspend fun newRound(): Int = db.withTransaction {
        val next = (dao.allFactsRounds().maxOfOrNull { it.roundNumber } ?: 0) + 1
        dao.upsertFactsRound(FactsRoundEntity(next, System.currentTimeMillis()))
        next
    }

    suspend fun ensureRound(round: Int) {
        if (dao.allFactsRounds().none { it.roundNumber == round }) {
            dao.upsertFactsRound(FactsRoundEntity(round, System.currentTimeMillis()))
        }
    }

    suspend fun topicDone(round: Int, book: String, topic: String, chapter: Int = 0): Boolean = dao.topicState(round, book, chapter, topic)?.done == true
    suspend fun setTopicDone(round: Int, book: String, topic: String, done: Boolean, chapter: Int = 0) {
        dao.upsertTopicState(FactsTopicStateEntity(round, book, topic, done, System.currentTimeMillis(), chapter))
    }

    suspend fun allHardMarks(): List<FactHardEntity> = readerDao.allHardMarks()
    suspend fun isHard(factId: String, round: Int): Boolean = readerDao.hardMark(factId, round) != null
    suspend fun toggleHard(factId: String, round: Int) {
        if (readerDao.hardMark(factId, round) != null) readerDao.clearHardMark(factId, round)
        else readerDao.upsertHardMark(FactHardEntity(factId, round, System.currentTimeMillis()))
    }
    suspend fun allChapterStates(): List<FactsChapterStateEntity> = readerDao.allChapterStates()
    suspend fun chapterDone(round: Int, book: String, chapter: Int): Boolean =
        readerDao.chapterState(round, book, chapter)?.done == true
    suspend fun setChapterDone(round: Int, book: String, chapter: Int, done: Boolean) {
        readerDao.upsertChapterState(FactsChapterStateEntity(round, book, chapter, done, System.currentTimeMillis()))
    }

    suspend fun allReadProgress(): List<FactReadProgressEntity> = dao.allReadProgress()

    suspend fun readProgress(book: String): FactReadProgressEntity? = dao.readProgress(book)

    suspend fun allStudied(): List<FactStudiedEntity> = dao.allStudied()

    suspend fun studiedIds(): Set<String> = dao.allStudied().map { it.factId }.toSet()

    /**
     * Screen-order units for a book: chapter ascending, then within chapter the
     * order of lines. A table row (same tableName+rowName) is one unit.
     */
    fun screenOrderUnits(facts: List<FactEntity>, book: String): List<List<String>> =
        com.mcqbooks.study.ui.facts.screenOrderUnitsForBook(facts, book)

    private fun unitIndexOf(units: List<List<String>>, factId: String): Int =
        units.indexOfFirst { factId in it }

    suspend fun canMarkFactStudied(fact: FactEntity): Boolean {
        if (fact.deleted) return false
        val studied = studiedIds()
        val all = dao.allFactsWithoutImages()
        val units = screenOrderUnits(all, fact.book)
        val idx = unitIndexOf(units, fact.id)
        return com.mcqbooks.study.ui.facts.canMarkStudiedUnit(units, idx, studied)
    }

    suspend fun markFactStudied(fact: FactEntity) {
        if (!canMarkFactStudied(fact)) return
        val all = dao.allFactsWithoutImages()
        val units = screenOrderUnits(all, fact.book)
        val idx = unitIndexOf(units, fact.id)
        if (idx < 0) return
        val now = System.currentTimeMillis()
        dao.upsertStudiedAll(units[idx].map { FactStudiedEntity(it, now) })
    }

    suspend fun unmarkFactStudied(fact: FactEntity) {
        val studied = studiedIds()
        val all = dao.allFactsWithoutImages()
        val units = screenOrderUnits(all, fact.book)
        val idx = unitIndexOf(units, fact.id)
        if (idx < 0) return
        // Allow unmark when any cell of the unit is studied (partial row after import).
        if (units[idx].none { it in studied }) return
        val toClear = units.drop(idx).flatten()
        if (toClear.isNotEmpty()) dao.clearStudiedIds(toClear)
    }

    /**
     * Mark every unit in [chapter] that is still unstudied, only if everything
     * before the first unit of that chapter is already studied (screen order).
     * Returns false when the in-order rule blocks the batch.
     */
    suspend fun markChapterStudied(book: String, chapter: Int): Boolean {
        val all = dao.allFactsWithoutImages()
        val units = screenOrderUnits(all, book)
        val studied = studiedIds().toMutableSet()
        var firstIdx = -1
        for ((i, unit) in units.withIndex()) {
            if (all.any { it.id in unit && it.chapter == chapter }) {
                firstIdx = i
                break
            }
        }
        if (firstIdx < 0) return true
        for (i in 0 until firstIdx) {
            if (units[i].any { it !in studied }) return false
        }
        val now = System.currentTimeMillis()
        val toAdd = mutableListOf<FactStudiedEntity>()
        for (i in firstIdx until units.size) {
            val unit = units[i]
            if (!all.any { it.id in unit && it.chapter == chapter }) break
            for (id in unit) {
                if (id !in studied) {
                    toAdd += FactStudiedEntity(id, now)
                    studied += id
                }
            }
        }
        if (toAdd.isNotEmpty()) dao.upsertStudiedAll(toAdd)
        return true
    }

    suspend fun unmarkChapterStudied(book: String, chapter: Int) {
        val all = dao.allFactsWithoutImages()
        val units = screenOrderUnits(all, book)
        var firstIdx = -1
        for ((i, unit) in units.withIndex()) {
            if (all.any { it.id in unit && it.chapter == chapter }) {
                firstIdx = i
                break
            }
        }
        if (firstIdx < 0) return
        val toClear = units.drop(firstIdx).flatten()
        if (toClear.isNotEmpty()) dao.clearStudiedIds(toClear)
    }

    suspend fun nextUnreadFact(book: String): FactEntity? {
        val studied = studiedIds()
        val all = dao.allFactsWithoutImages()
        val units = screenOrderUnits(all, book)
        for (unit in units) {
            if (unit.any { it !in studied }) {
                return all.firstOrNull { it.id == unit.first() }
            }
        }
        return null
    }

    suspend fun nextUnreadFactAny(): FactEntity? {
        val all = dao.allFactsWithoutImages().filter { !it.deleted }
        val books = all.map { it.book }.distinct().sortedBy { it.lowercase() }
        for (book in books) {
            nextUnreadFact(book)?.let { return it }
        }
        return null
    }

    suspend fun studiedCountForBook(book: String): Pair<Int, Int> {
        val studied = studiedIds()
        val all = dao.allFactsWithoutImages().filter { !it.deleted && it.book == book }
        val units = screenOrderUnits(all, book)
        val total = units.size
        val done = units.count { unit -> unit.all { it in studied } }
        return done to total
    }

    suspend fun markFactReadSequential(fact: FactEntity) = markFactStudied(fact)
    suspend fun unmarkFactReadSequential(fact: FactEntity) = unmarkFactStudied(fact)


    /**
     * When the backup contains a "studied" array, replace all current marks with it
     * (inside the caller's transaction when possible). An old backup without the key
     * leaves existing marks unchanged.
     */
    private suspend fun restoreStudiedFromJson(root: JsonObject) {
        val arr = root["studied"]?.jsonArray ?: return
        val rows = arr.mapNotNull { el ->
            val o = el.jsonObject
            val id = o["factId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val at = o["markedAt"]?.jsonPrimitive?.content?.toLongOrNull()
                ?: 0L
            FactStudiedEntity(id, at)
        }
        dao.clearAllStudied()
        if (rows.isNotEmpty()) dao.upsertStudiedAll(rows)
    }

    fun hideMode(): Boolean = prefs.getBoolean("hide_mode", false)
    fun setHideMode(value: Boolean) { prefs.edit().putBoolean("hide_mode", value).apply() }
    fun saveLastReview(review: LastFactsReview) {
        prefs.edit()
            .putString("last_review_state", encodeLastFactsReview(review))
            .putString("last_book", review.book).putString("last_topic", review.topic)
            .putInt("last_from", review.fromPage).putInt("last_to", review.toPage).apply()
    }
    fun lastReview(): LastFactsReview? {
        prefs.getString("last_review_state", null)?.let { decodeLastFactsReview(it)?.let { saved -> return saved } }
        val book = prefs.getString("last_book", null) ?: return null
        val topic = prefs.getString("last_topic", null) ?: return null
        return LastFactsReview(book, topic, prefs.getInt("last_from", 0), prefs.getInt("last_to", 0))
    }

    /**
     * Writes the unchanged v1 backup schema incrementally. Fact rows (including
     * base64 images) are fetched in small batches rather than retained together.
     */
    suspend fun backupTo(output: OutputStream) = withContext(Dispatchers.IO) {
        val writer = OutputStreamWriter(output, Charsets.UTF_8)
        writer.write("{\"format\":")
        writer.write(JsonPrimitive("mcqbooks-facts-backup").toString())
        writer.write(",\"version\":1,\"facts\":[")
        var offset = 0
        var first = true
        while (true) {
            val batch = dao.factsBatch(limit = 20, offset = offset)
            if (batch.isEmpty()) break
            batch.forEach { fact ->
                if (!first) writer.write(",")
                writer.write(factToBackupJson(fact).toString())
                first = false
            }
            offset += batch.size
        }
        writer.write("]")
        val studiedRows = dao.allStudied()
        writer.write("," + "\"" + "studied" + "\":")
        writer.write(buildJsonArray { studiedRows.forEach { add(buildJsonObject { put("factId", JsonPrimitive(it.factId)); put("markedAt", JsonPrimitive(it.markedAt)) }) } }.toString())
        val rounds = dao.allFactsRounds()
        val states = dao.allTopicStates()
        val forgot = dao.allForgot()
        val meta = dao.allMeta()
        val hardMarks = readerDao.allHardMarks()
        val chapterStates = readerDao.allChapterStates()
        writer.write(",\"rounds\":")
        writer.write(buildJsonArray { rounds.forEach { add(buildJsonObject { put("roundNumber", JsonPrimitive(it.roundNumber)); put("startedAt", JsonPrimitive(it.startedAt)) }) } }.toString())
        writer.write(",\"topicStates\":")
        writer.write(buildJsonArray { states.forEach { add(buildJsonObject { put("roundNumber", JsonPrimitive(it.roundNumber)); put("book", JsonPrimitive(it.book)); put("topic", JsonPrimitive(it.topic)); put("chapter", JsonPrimitive(it.chapter)); put("done", JsonPrimitive(it.done)); put("updatedAt", JsonPrimitive(it.updatedAt)) }) } }.toString())
        writer.write(",\"forgot\":")
        writer.write(buildJsonArray { forgot.forEach { add(buildJsonObject { put("factId", JsonPrimitive(it.factId)); put("markedAt", JsonPrimitive(it.markedAt)) }) } }.toString())
        writer.write(",\"hardMarks\":")
        writer.write(buildJsonArray { hardMarks.forEach { add(buildJsonObject { put("factId", JsonPrimitive(it.factId)); put("roundNumber", JsonPrimitive(it.roundNumber)); put("markedAt", JsonPrimitive(it.markedAt)) }) } }.toString())
        writer.write(",\"chapterStates\":")
        writer.write(buildJsonArray { chapterStates.forEach { add(buildJsonObject { put("roundNumber", JsonPrimitive(it.roundNumber)); put("book", JsonPrimitive(it.book)); put("chapter", JsonPrimitive(it.chapter)); put("done", JsonPrimitive(it.done)); put("updatedAt", JsonPrimitive(it.updatedAt)) }) } }.toString())
        writer.write(",\"meta\":")
        writer.write(buildJsonArray { meta.forEach { add(buildJsonObject { put("key", JsonPrimitive(it.key)); put("value", JsonPrimitive(it.value)) }) } }.toString())
        writer.write("}")
        writer.flush()
    }

    suspend fun backupJson(): String = withContext(Dispatchers.IO) {
        val factsRows = dao.allFacts()
        val rounds = dao.allFactsRounds()
        val studiedRows = dao.allStudied()
        val states = dao.allTopicStates()
        val forgot = dao.allForgot()
        val meta = dao.allMeta()
        val hardMarks = readerDao.allHardMarks()
        val chapterStates = readerDao.allChapterStates()
        buildJsonObject {
            put("format", JsonPrimitive("mcqbooks-facts-backup")); put("version", JsonPrimitive(1))
            put("facts", buildJsonArray { factsRows.forEach { add(factToBackupJson(it)) } })
            put("studied", buildJsonArray { studiedRows.forEach { add(buildJsonObject { put("factId", JsonPrimitive(it.factId)); put("markedAt", JsonPrimitive(it.markedAt)) }) } })
            put("rounds", buildJsonArray { rounds.forEach { add(buildJsonObject { put("roundNumber", JsonPrimitive(it.roundNumber)); put("startedAt", JsonPrimitive(it.startedAt)) }) } })
            put("topicStates", buildJsonArray { states.forEach { add(buildJsonObject { put("roundNumber", JsonPrimitive(it.roundNumber)); put("book", JsonPrimitive(it.book)); put("topic", JsonPrimitive(it.topic)); put("chapter", JsonPrimitive(it.chapter)); put("done", JsonPrimitive(it.done)); put("updatedAt", JsonPrimitive(it.updatedAt)) }) } })
            put("forgot", buildJsonArray { forgot.forEach { add(buildJsonObject { put("factId", JsonPrimitive(it.factId)); put("markedAt", JsonPrimitive(it.markedAt)) }) } })
            put("hardMarks", buildJsonArray { hardMarks.forEach { add(buildJsonObject { put("factId", JsonPrimitive(it.factId)); put("roundNumber", JsonPrimitive(it.roundNumber)); put("markedAt", JsonPrimitive(it.markedAt)) }) } })
            put("chapterStates", buildJsonArray { chapterStates.forEach { add(buildJsonObject { put("roundNumber", JsonPrimitive(it.roundNumber)); put("book", JsonPrimitive(it.book)); put("chapter", JsonPrimitive(it.chapter)); put("done", JsonPrimitive(it.done)); put("updatedAt", JsonPrimitive(it.updatedAt)) }) } })
            put("meta", buildJsonArray { meta.forEach { add(buildJsonObject { put("key", JsonPrimitive(it.key)); put("value", JsonPrimitive(it.value)) }) } })
        }.toString()
    }

    /**
     * Streaming restore for large backups. Facts are decoded and inserted in
     * bounded batches inside one Room transaction; malformed input rolls back
     * every delete/insert, preserving the previous Facts data.
     */
    suspend fun restoreBackup(input: InputStream): Int = withContext(Dispatchers.IO) {
        val reader = JsonReader(InputStreamReader(input, Charsets.UTF_8))
        var format: String? = null
        var version: Int? = null
        var sawFacts = false
        var sawRounds = false
        var sawStates = false
        var sawForgot = false
        var sawMeta = false
        var rounds = emptyList<FactsRoundEntity>()
        var states = emptyList<FactsTopicStateEntity>()
        var forgot = emptyList<FactForgotEntity>()
        var meta = emptyList<FactsMetaEntity>()
        var hardMarks: List<FactHardEntity>? = null
        var chapterStates: List<FactsChapterStateEntity>? = null
        val legacyFacts = ArrayList<FactEntity>()
        var factCount = 0

        fun readArray(): JsonArray = readBackupJsonValue(reader).jsonArray
        try {
            db.withTransaction {
                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "format" -> format = reader.nextString()
                        "version" -> version = reader.nextInt()
                        "facts" -> {
                            require(!sawFacts) { "Backup contains duplicate facts arrays." }
                            sawFacts = true
                            dao.clearFacts(); dao.clearFactsRounds(); dao.clearTopicStates()
                            dao.clearAllForgot(); dao.clearMeta(); readerDao.clearHardMarks(); readerDao.clearChapterStates()
                            reader.beginArray()
                            val batch = ArrayList<FactEntity>(25)
                            while (reader.hasNext()) {
                                val fact = parseFactFromBackup(readBackupJsonValue(reader).jsonObject)
                                legacyFacts += fact.copy(image = null)
                                batch += fact
                                factCount++
                                if (batch.size == 25) {
                                    dao.upsertFacts(batch.toList())
                                    batch.clear()
                                }
                            }
                            if (batch.isNotEmpty()) dao.upsertFacts(batch)
                            reader.endArray()
                        }
                        "rounds" -> {
                            sawRounds = true
                            rounds = readArray().map { e -> e.jsonObject.let { FactsRoundEntity(it.getValue("roundNumber").jsonPrimitive.int, it.getValue("startedAt").jsonPrimitive.content.toLong()) } }
                        }
                        "topicStates" -> {
                            sawStates = true
                            states = readArray().map { e -> e.jsonObject.let { FactsTopicStateEntity(it.getValue("roundNumber").jsonPrimitive.int, it.getValue("book").jsonPrimitive.content, it.getValue("topic").jsonPrimitive.content, it.getValue("done").jsonPrimitive.boolean, it.getValue("updatedAt").jsonPrimitive.content.toLong(), it["chapter"]?.jsonPrimitive?.intOrNull ?: 0) } }
                        }
                        "forgot" -> {
                            sawForgot = true
                            forgot = readArray().map { e -> e.jsonObject.let { FactForgotEntity(it.getValue("factId").jsonPrimitive.content, it.getValue("markedAt").jsonPrimitive.content.toLong()) } }
                        }
                        "meta" -> {
                            sawMeta = true
                            meta = readArray().map { e -> e.jsonObject.let { FactsMetaEntity(it.getValue("key").jsonPrimitive.content, it.getValue("value").jsonPrimitive.content) } }
                        }
                        "hardMarks" -> hardMarks = readArray().map { e -> e.jsonObject.let { FactHardEntity(it.getValue("factId").jsonPrimitive.content, it.getValue("roundNumber").jsonPrimitive.int, it.getValue("markedAt").jsonPrimitive.content.toLong()) } }
                        "chapterStates" -> chapterStates = readArray().map { e -> e.jsonObject.let { FactsChapterStateEntity(it.getValue("roundNumber").jsonPrimitive.int, it.getValue("book").jsonPrimitive.content, it.getValue("chapter").jsonPrimitive.int, it.getValue("done").jsonPrimitive.boolean, it.getValue("updatedAt").jsonPrimitive.content.toLong()) } }
                        "studied" -> {
                            val rows = readArray().mapNotNull { e ->
                                val o = e.jsonObject
                                val id = o["factId"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                                val at = o["markedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                                FactStudiedEntity(id, at)
                            }
                            // Replace marks when the key is present (even if empty).
                            dao.clearAllStudied()
                            if (rows.isNotEmpty()) dao.upsertStudiedAll(rows)
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()
                require(format == "mcqbooks-facts-backup" && version == 1) { "This is not a supported Facts backup." }
                require(sawFacts && sawRounds && sawStates && sawForgot && sawMeta) { "Backup is missing a required section." }
                rounds.forEach { dao.upsertFactsRound(it) }
                states.forEach { dao.upsertTopicState(it) }
                forgot.forEach { dao.upsertForgot(it) }
                meta.forEach { dao.upsertMeta(it) }
                (hardMarks ?: forgot.map { FactHardEntity(it.factId, 1, it.markedAt) }).forEach { readerDao.upsertHardMark(it) }
                (chapterStates ?: legacyDoneChapterStates(states, legacyFacts)).forEach { readerDao.upsertChapterState(it) }
            }
        } finally {
            reader.close()
        }
        factCount
    }

    suspend fun restoreBackup(text: String): Int = withContext(Dispatchers.IO) {
        val root = Json.parseToJsonElement(text).jsonObject
        require(root["format"]?.jsonPrimitive?.contentOrNull == "mcqbooks-facts-backup" && root["version"]?.jsonPrimitive?.intOrNull == 1) { "This is not a supported Facts backup." }
        fun arr(key: String): JsonArray = root[key] as? JsonArray ?: error("Backup is missing '$key'.")
        val factsRows = arr("facts").map { parseFactFromBackup(it.jsonObject) }
        val rounds = arr("rounds").map { e -> e.jsonObject.let { FactsRoundEntity(it.getValue("roundNumber").jsonPrimitive.int, it.getValue("startedAt").jsonPrimitive.content.toLong()) } }
        val states = arr("topicStates").map { e -> e.jsonObject.let { FactsTopicStateEntity(it.getValue("roundNumber").jsonPrimitive.int, it.getValue("book").jsonPrimitive.content, it.getValue("topic").jsonPrimitive.content, it.getValue("done").jsonPrimitive.boolean, it.getValue("updatedAt").jsonPrimitive.content.toLong(), it["chapter"]?.jsonPrimitive?.intOrNull ?: 0) } }
        val forgot = arr("forgot").map { e -> e.jsonObject.let { FactForgotEntity(it.getValue("factId").jsonPrimitive.content, it.getValue("markedAt").jsonPrimitive.content.toLong()) } }
        val meta = arr("meta").map { e -> e.jsonObject.let { FactsMetaEntity(it.getValue("key").jsonPrimitive.content, it.getValue("value").jsonPrimitive.content) } }
        val hardMarks = (root["hardMarks"] as? JsonArray)?.map { e -> e.jsonObject.let { FactHardEntity(it.getValue("factId").jsonPrimitive.content, it.getValue("roundNumber").jsonPrimitive.int, it.getValue("markedAt").jsonPrimitive.content.toLong()) } } ?: forgot.map { FactHardEntity(it.factId, 1, it.markedAt) }
        val chapterStates = (root["chapterStates"] as? JsonArray)?.map { e -> e.jsonObject.let { FactsChapterStateEntity(it.getValue("roundNumber").jsonPrimitive.int, it.getValue("book").jsonPrimitive.content, it.getValue("chapter").jsonPrimitive.int, it.getValue("done").jsonPrimitive.boolean, it.getValue("updatedAt").jsonPrimitive.content.toLong()) } } ?: legacyDoneChapterStates(states, factsRows)
        db.withTransaction {
            dao.clearFacts(); dao.clearFactsRounds(); dao.clearTopicStates(); dao.clearAllForgot(); dao.clearMeta(); readerDao.clearHardMarks(); readerDao.clearChapterStates()
            if (factsRows.isNotEmpty()) dao.upsertFacts(factsRows)
            rounds.forEach { dao.upsertFactsRound(it) }
            states.forEach { dao.upsertTopicState(it) }
            forgot.forEach { dao.upsertForgot(it) }
            meta.forEach { dao.upsertMeta(it) }
            hardMarks.forEach { readerDao.upsertHardMark(it) }
            chapterStates.forEach { readerDao.upsertChapterState(it) }
            restoreStudiedFromJson(root)
        }
        factsRows.size
    }

}

/** Decode one JSON value at a time from the streaming backup reader. */
private fun readBackupJsonValue(reader: JsonReader): JsonElement = when (reader.peek()) {
    JsonToken.BEGIN_OBJECT -> {
        reader.beginObject()
        val values = linkedMapOf<String, JsonElement>()
        while (reader.hasNext()) values[reader.nextName()] = readBackupJsonValue(reader)
        reader.endObject()
        JsonObject(values)
    }
    JsonToken.BEGIN_ARRAY -> {
        reader.beginArray()
        val values = ArrayList<JsonElement>()
        while (reader.hasNext()) values += readBackupJsonValue(reader)
        reader.endArray()
        JsonArray(values)
    }
    JsonToken.STRING -> JsonPrimitive(reader.nextString())
    JsonToken.NUMBER -> Json.parseToJsonElement(reader.nextString())
    JsonToken.BOOLEAN -> JsonPrimitive(reader.nextBoolean())
    JsonToken.NULL -> { reader.nextNull(); JsonNull }
    else -> error("Unexpected token in Facts backup: ${reader.peek()}")
}

internal fun factToBackupJson(f: FactEntity) = buildJsonObject {
    put("id", JsonPrimitive(f.id)); put("book", JsonPrimitive(f.book)); put("topic", JsonPrimitive(f.topic)); put("page", JsonPrimitive(f.page))
    put("text", JsonPrimitive(f.text)); put("stars", JsonPrimitive(f.stars)); put("chapter", JsonPrimitive(f.chapter)); put("chapterTitle", JsonPrimitive(f.chapterTitle))
    put("type", JsonPrimitive(f.type)); put("drugs", JsonPrimitive(f.drugs))
    put("table", JsonPrimitive(f.tableName)); put("row", JsonPrimitive(f.rowName)); put("col", JsonPrimitive(f.colName)); put("final70", JsonPrimitive(f.final70))
    put("mine", JsonPrimitive(f.mine)); f.q?.let { put("q", JsonPrimitive(it)) }; f.image?.let { put("image", JsonPrimitive(it)) }
    put("overridesJson", JsonPrimitive(f.overridesJson)); put("deleted", JsonPrimitive(f.deleted)); put("sortOrder", JsonPrimitive(f.sortOrder)); put("importedAt", JsonPrimitive(f.importedAt))
}

internal fun parseFactFromBackup(o: JsonObject): FactEntity = FactEntity(
    o.getValue("id").jsonPrimitive.content, o.getValue("book").jsonPrimitive.content, o.getValue("topic").jsonPrimitive.content,
    o.getValue("page").jsonPrimitive.int, o.getValue("text").jsonPrimitive.content, o.getValue("stars").jsonPrimitive.int,
    o.getValue("type").jsonPrimitive.content, o.getValue("drugs").jsonPrimitive.content, o.getValue("table").jsonPrimitive.content,
    o.getValue("row").jsonPrimitive.content, o.getValue("col").jsonPrimitive.content, o.getValue("final70").jsonPrimitive.boolean,
    o.getValue("mine").jsonPrimitive.boolean, o["q"]?.jsonPrimitive?.intOrNull, o["image"]?.jsonPrimitive?.contentOrNull,
    o.getValue("overridesJson").jsonPrimitive.content, o.getValue("deleted").jsonPrimitive.boolean,
    o.getValue("sortOrder").jsonPrimitive.content.toLong(), o.getValue("importedAt").jsonPrimitive.content.toLong(),
).copy(chapter = o["chapter"]?.jsonPrimitive?.intOrNull ?: 0, chapterTitle = o["chapterTitle"]?.jsonPrimitive?.contentOrNull.orEmpty())
