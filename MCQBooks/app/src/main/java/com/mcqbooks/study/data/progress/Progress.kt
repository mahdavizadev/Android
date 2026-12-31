package com.mcqbooks.study.data.progress

import com.mcqbooks.study.data.repo.withUserAnswer
import com.mcqbooks.study.data.repo.flagsFromJson
import com.mcqbooks.study.data.repo.USER_ANSWER_FLAG
import com.mcqbooks.study.data.db.BookEntity
import com.mcqbooks.study.data.db.ChapterMetaEntity
import com.mcqbooks.study.data.db.QuestionStatEntity
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StudyRoundEntity
import com.mcqbooks.study.data.db.RoundVisitEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.session.answeredCount
import com.mcqbooks.study.data.session.decodeIds
import com.mcqbooks.study.data.session.encodeIds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Stars and seen state of one question, keyed by its id inside the book. */
data class ProgressEntry(
    val id: String,
    val starred: Boolean,
    val seen: Boolean,
    val lastSeenAt: Long?,
    /** Sessions in which it was answered. 0 in files from before 1.8.0. */
    val answered: Int = 0,
    /** Right/wrong history; null in files from before 1.12.0. Its bookId is not used. */
    val history: QuestionStatEntity? = null,
    /** True when the user chose the answer; [answer] is null when they cleared it. */
    val answerChosen: Boolean = false,
    val answer: String? = null,
)

/**
 * Books are matched by name, not by database id, so a backup works on another phone.
 * The last three fields are optional in the file: removed question ids, typed chapter totals
 * and chapters marked as verified.
 */
data class RoundProgress(val roundNumber: Int, val scopeQuestionIds: List<String>, val startedAt: Long, val completedAt: Long?)
data class VisitProgress(val roundNumber: Int, val questionId: String, val visitedAt: Long)
data class StarProgress(val roundNumber: Int, val questionId: String, val starred: Boolean, val changedAt: Long)

data class TextBookBackupData(
    val sourceJson: String,
    val localEditsJson: String?,
    val expectedCounts: Map<Int, Int>,
)

data class ProgressBook(
    val name: String,
    val entries: List<ProgressEntry>,
    val removed: List<String> = emptyList(),
    val actualCounts: Map<Int, Int> = emptyMap(),
    val forcedVerified: Set<Int> = emptySet(),
    val rounds: List<RoundProgress> = emptyList(),
    val visits: List<VisitProgress> = emptyList(),
    val starEvents: List<StarProgress> = emptyList(),
    val textSourceJson: String? = null,
    val localTextEditsJson: String? = null,
    val textExpectedCounts: Map<Int, Int> = emptyMap(),
    val manualExpectedCounts: Map<Int, Int?> = emptyMap(),
    /** The name the book was imported with, when it was renamed. */
    val originalName: String? = null,
    /** Questions added on the phone, with their pictures. */
    val added: List<AddedQuestion> = emptyList(),
)

sealed interface ProgressParse {
    /** [plan] is the daily plan settings, absent in files from before 1.12.0. */
    data class Success(val books: List<ProgressBook>, val plan: String? = null, val calendar: String? = null) : ProgressParse
    data class Invalid(val reason: String) : ProgressParse
}

/**
 * Books that have at least one starred or seen question, a removed question,
 * a typed total or a verified chapter. [rows] may include removed rows.
 */
fun progressBooksOf(
    books: List<BookEntity>,
    rows: List<QuestionEntity>,
    metas: List<ChapterMetaEntity> = emptyList(),
    rounds: List<StudyRoundEntity> = emptyList(),
    visits: List<RoundVisitEntity> = emptyList(),
    starEvents: List<StarEventEntity> = emptyList(),
    textBooks: Map<Long, TextBookBackupData> = emptyMap(),
    manualCounts: Map<Long, Map<Int, Int?>> = emptyMap(),
    stats: List<QuestionStatEntity> = emptyList(),
    originalNames: Map<Long, String> = emptyMap(),
    added: Map<Long, List<AddedQuestion>> = emptyMap(),
): List<ProgressBook> {
    val statById = stats.associateBy { it.bookId to it.questionId }
    val byBook = rows.groupBy { it.bookId }
    val metaByBook = metas.groupBy { it.bookId }
    val roundsByBook = rounds.groupBy { it.bookId }
    val visitsByBook = visits.groupBy { it.bookId }
    val starsByBook = starEvents.groupBy { it.bookId }
    return books
        .sortedBy { it.name.lowercase() }
        .mapNotNull { book ->
            val mine = byBook[book.id].orEmpty()
            val used = mine.filter {
                it.starred || it.answeredCount > 0 || (book.id to it.questionId) in statById ||
                    USER_ANSWER_FLAG in flagsFromJson(it.flagsJson)
            }
            val removed = mine.filter { it.removed }.map { it.questionId }
            val bookMetas = metaByBook[book.id].orEmpty()
            val actual = bookMetas
                .mapNotNull { meta -> meta.actualCount?.let { meta.chapter to it } }
                .toMap()
            val forced = bookMetas.filter { it.forcedVerified }.map { it.chapter }.toSet()
            val roundHistory = roundsByBook[book.id].orEmpty().map {
                RoundProgress(it.roundNumber, decodeIds(it.scopeQuestionIds), it.startedAt, it.completedAt)
            }
            val visitHistory = visitsByBook[book.id].orEmpty().map {
                VisitProgress(it.roundNumber, it.questionId, it.visitedAt)
            }
            val starHistory = starsByBook[book.id].orEmpty().map {
                StarProgress(it.roundNumber, it.questionId, it.starred, it.changedAt)
            }
            val textData = textBooks[book.id]
            if (used.isEmpty() && removed.isEmpty() && actual.isEmpty() && forced.isEmpty() &&
                roundHistory.isEmpty() && visitHistory.isEmpty() && starHistory.isEmpty() && textData == null &&
                manualCounts[book.id].isNullOrEmpty() && added[book.id].isNullOrEmpty()) {
                null
            } else {
                ProgressBook(
                    name = book.name,
                    entries = used.map {
                        val chosen = USER_ANSWER_FLAG in flagsFromJson(it.flagsJson)
                        ProgressEntry(it.questionId, it.starred, it.seen, it.lastSeenAt, it.answeredCount,
                            statById[book.id to it.questionId], chosen, it.answerLabel.takeIf { chosen })
                    },
                    removed = removed,
                    actualCounts = actual,
                    forcedVerified = forced,
                    rounds = roundHistory,
                    visits = visitHistory,
                    starEvents = starHistory,
                    textSourceJson = textData?.sourceJson,
                    localTextEditsJson = textData?.localEditsJson,
                    textExpectedCounts = textData?.expectedCounts.orEmpty(),
                    manualExpectedCounts = manualCounts[book.id].orEmpty(),
                    originalName = originalNames[book.id]?.takeIf { it != book.name },
                    added = added[book.id].orEmpty(),
                )
            }
        }
}

fun progressToJson(books: List<ProgressBook>, exportedAt: Long, plan: String? = null, calendar: String? = null): String =
    buildJsonObject {
        put("format", 1)
        put("app", "mcq-books")
        put("exportedAt", exportedAt)
        plan?.let { put("plan", it) }
        calendar?.let { put("calendar", it) }
        putJsonArray("books") {
            books.forEach { book ->
                addJsonObject {
                    put("book", book.name)
                    book.originalName?.let { put("originalName", it) }
                    if (book.added.isNotEmpty()) put("added", addedToJson(book.added))
                    putJsonArray("questions") {
                        book.entries.forEach { entry ->
                            addJsonObject {
                                put("id", entry.id)
                                put("starred", entry.starred)
                                put("seen", entry.seen)
                                if (entry.answerChosen) put("chosenAnswer", entry.answer.orEmpty())
                                if (entry.answered > 0) put("answered", entry.answered)
                                if (entry.lastSeenAt != null) put("lastSeenAt", entry.lastSeenAt)
                                entry.history?.let { h ->
                                    put("history", buildJsonObject {
                                        put("answered", h.answered); put("wrong", h.wrong); put("recent", h.recent)
                                        put("lastAt", h.lastAt); put("lastDay", h.lastDay)
                                        put("streak", h.streak); put("prevStreak", h.prevStreak)
                                    })
                                }
                            }
                        }
                    }
                    if (book.removed.isNotEmpty()) {
                        put("removed", JsonArray(book.removed.map { JsonPrimitive(it) }))
                    }
                    if (book.actualCounts.isNotEmpty()) {
                        put(
                            "actualCounts",
                            JsonObject(
                                book.actualCounts.entries.associate { it.key.toString() to JsonPrimitive(it.value) },
                            ),
                        )
                    }
                    if (book.forcedVerified.isNotEmpty()) {
                        put("forcedVerified", JsonArray(book.forcedVerified.sorted().map { JsonPrimitive(it) }))
                    }
                    if (book.rounds.isNotEmpty()) {
                        putJsonArray("rounds") {
                            book.rounds.forEach { round -> addJsonObject {
                                put("number", round.roundNumber)
                                put("scope", JsonArray(round.scopeQuestionIds.map(::JsonPrimitive)))
                                put("startedAt", round.startedAt)
                                round.completedAt?.let { put("completedAt", it) }
                            } }
                        }
                    }
                    if (book.visits.isNotEmpty()) {
                        putJsonArray("roundVisits") {
                            book.visits.forEach { visit -> addJsonObject {
                                put("round", visit.roundNumber); put("id", visit.questionId); put("at", visit.visitedAt)
                            } }
                        }
                    }
                    if (book.starEvents.isNotEmpty()) {
                        putJsonArray("starHistory") {
                            book.starEvents.forEach { event -> addJsonObject {
                                put("round", event.roundNumber); put("id", event.questionId)
                                put("starred", event.starred); put("at", event.changedAt)
                            } }
                        }
                    }
                    book.textSourceJson?.let { put("textSourceJson", it) }
                    book.localTextEditsJson?.let { put("localTextEditsJson", it) }
                    if (book.textExpectedCounts.isNotEmpty()) {
                        put("textExpectedCounts", JsonObject(book.textExpectedCounts.mapKeys { it.key.toString() }.mapValues { JsonPrimitive(it.value) }))
                    }
                    if (book.manualExpectedCounts.isNotEmpty()) {
                        put("manualExpectedCounts", JsonObject(book.manualExpectedCounts.mapKeys { it.key.toString() }.mapValues { (_, value) -> value?.let { JsonPrimitive(it) } ?: JsonNull }))
                    }
                }
            }
        }
    }.toString()

/** Reads a progress file tolerantly: unusable entries are skipped; old files without the extras work. */
fun parseProgress(text: String): ProgressParse {
    val root = try {
        Json.parseToJsonElement(text.removePrefix("\uFEFF"))
    } catch (e: Exception) {
        return ProgressParse.Invalid("not valid JSON")
    }
    if (root !is JsonObject) return ProgressParse.Invalid("not a JSON object")
    if (root["format"].asText()?.toIntOrNull() != 1) return ProgressParse.Invalid("unsupported format")
    val bookList = root["books"] as? JsonArray ?: return ProgressParse.Invalid("no books list")

    val books = ArrayList<ProgressBook>()
    for (bookJson in bookList) {
        val book = bookJson as? JsonObject ?: continue
        val name = book["book"].asText() ?: continue
        val list = book["questions"] as? JsonArray ?: continue
        val entries = ArrayList<ProgressEntry>()
        for (entryJson in list) {
            val entry = entryJson as? JsonObject ?: continue
            val id = entry["id"].asText() ?: continue
            entries.add(
                ProgressEntry(
                    id = id,
                    starred = entry["starred"].asText() == "true",
                    seen = entry["seen"].asText() == "true",
                    lastSeenAt = entry["lastSeenAt"].asText()?.toLongOrNull(),
                    answered = entry["answered"].asText()?.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                    history = parseHistory(id, entry["history"] as? JsonObject),
                    answerChosen = entry["chosenAnswer"] != null,
                    answer = entry["chosenAnswer"].asText()?.takeIf { it.isNotBlank() },
                ),
            )
        }
        val removed = (book["removed"] as? JsonArray)?.mapNotNull { it.asText() }.orEmpty()
        val actual = LinkedHashMap<Int, Int>()
        (book["actualCounts"] as? JsonObject)?.forEach { (key, value) ->
            val chapter = key.toIntOrNull()
            val count = value.asText()?.toIntOrNull()
            if (chapter != null && count != null && count >= 0) actual[chapter] = count
        }
        val forced = (book["forcedVerified"] as? JsonArray)
            ?.mapNotNull { it.asText()?.toIntOrNull() }?.toSet().orEmpty()
        val rounds = (book["rounds"] as? JsonArray).orEmpty().mapNotNull { value ->
            val item = value as? JsonObject ?: return@mapNotNull null
            val number = item["number"].asText()?.toIntOrNull() ?: return@mapNotNull null
            val scope = (item["scope"] as? JsonArray)?.mapNotNull { it.asText() }.orEmpty()
            val started = item["startedAt"].asText()?.toLongOrNull() ?: 0L
            RoundProgress(number, scope, started, item["completedAt"].asText()?.toLongOrNull())
        }
        val visits = (book["roundVisits"] as? JsonArray).orEmpty().mapNotNull { value ->
            val item = value as? JsonObject ?: return@mapNotNull null
            val round = item["round"].asText()?.toIntOrNull() ?: return@mapNotNull null
            val id = item["id"].asText() ?: return@mapNotNull null
            VisitProgress(round, id, item["at"].asText()?.toLongOrNull() ?: 0L)
        }
        val starEvents = (book["starHistory"] as? JsonArray).orEmpty().mapNotNull { value ->
            val item = value as? JsonObject ?: return@mapNotNull null
            val round = item["round"].asText()?.toIntOrNull() ?: return@mapNotNull null
            val id = item["id"].asText() ?: return@mapNotNull null
            StarProgress(round, id, item["starred"].asText() == "true", item["at"].asText()?.toLongOrNull() ?: 0L)
        }
        val textExpected = (book["textExpectedCounts"] as? JsonObject)?.mapNotNull { (key, value) ->
            val chapter = key.toIntOrNull() ?: return@mapNotNull null
            val count = value.asText()?.toIntOrNull() ?: return@mapNotNull null
            if (chapter > 0 && count >= 0) chapter to count else null
        }?.toMap().orEmpty()
        val manualExpected = (book["manualExpectedCounts"] as? JsonObject)?.mapNotNull { (key, value) ->
            val chapter = key.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val count = if (value is JsonNull) null else value.asText()?.toIntOrNull()?.takeIf { it >= 0 }
            if (value !is JsonNull && count == null) null else chapter to count
        }?.toMap().orEmpty()
        books.add(ProgressBook(
            name, entries, removed, actual, forced, rounds, visits, starEvents,
            book["textSourceJson"].asText(), book["localTextEditsJson"].asText(), textExpected, manualExpected, originalName = book["originalName"].asText(), added = parseAdded(book["added"])))
    }
    return ProgressParse.Success(books, root["plan"].asText(), root["calendar"].asText())
}

private fun parseHistory(id: String, json: JsonObject?): QuestionStatEntity? {
    if (json == null) return null
    fun number(key: String) = json[key].asText()?.toLongOrNull()?.coerceAtLeast(0)
    return QuestionStatEntity(
        bookId = 0, questionId = id,
        answered = number("answered")?.toInt() ?: return null,
        wrong = number("wrong")?.toInt() ?: 0,
        recent = json["recent"].asText().orEmpty(),
        lastAt = number("lastAt") ?: 0,
        lastDay = number("lastDay") ?: 0,
        streak = number("streak")?.toInt() ?: 0,
        prevStreak = number("prevStreak")?.toInt() ?: 0,
    )
}

private fun JsonElement?.asText(): String? {
    if (this !is JsonPrimitive || this is JsonNull) return null
    return content.takeIf { it.isNotBlank() }
}

/**
 * The rows to write when a progress file is loaded into a book. It only ever adds:
 * a question becomes starred or seen if either side says so, and nothing is removed.
 * Only rows that actually change are returned; ids the book does not have are ignored.
 */
fun mergeProgress(existing: List<QuestionEntity>, entries: List<ProgressEntry>): List<QuestionEntity> {
    val rows = existing.associateBy { it.questionId }.toMutableMap()
    val changed = LinkedHashMap<String, QuestionEntity>()
    for (entry in entries) {
        val row = rows[entry.id] ?: continue
        val answered = maxOf(row.answeredCount, entry.answered, if (entry.seen) 1 else 0)
        val merged = row.copy(
            starred = row.starred || entry.starred,
            seen = row.seen || entry.seen || answered > 0,
            starHits = maxOf(row.starHits, if (row.starred || entry.starred) 1 else 0),
            seenCount = answered,
            lastSeenAt = listOfNotNull(row.lastSeenAt, entry.lastSeenAt).maxOrNull(),
        ).let {
            // An answer chosen on this phone stays; the file only fills in.
            if (entry.answerChosen && USER_ANSWER_FLAG !in flagsFromJson(it.flagsJson)) withUserAnswer(it, entry.answer) else it
        }
        if (merged != row) {
            rows[entry.id] = merged
            changed[entry.id] = merged
        }
    }
    return changed.values.toList()
}

/** Marks the listed questions as removed (soft, restorable). Never restores and never deletes. */
fun mergeRemoved(existing: List<QuestionEntity>, removedIds: Collection<String>): List<QuestionEntity> {
    if (removedIds.isEmpty()) return emptyList()
    val ids = removedIds.toSet()
    return existing.filter { it.questionId in ids && !it.removed }.map { it.copy(removed = true, number = 0) }
}

/** Typed totals are only filled in where empty; a verified flag is only ever switched on. */
fun mergeChapterMeta(
    bookId: Long,
    existing: List<ChapterMetaEntity>,
    actualCounts: Map<Int, Int>,
    forcedVerified: Set<Int>,
): List<ChapterMetaEntity> {
    val byChapter = existing.associateBy { it.chapter }
    val changed = ArrayList<ChapterMetaEntity>()
    for (chapter in (actualCounts.keys + forcedVerified).sorted()) {
        val old = byChapter[chapter] ?: ChapterMetaEntity(bookId, chapter)
        val merged = old.copy(
            actualCount = old.actualCount ?: actualCounts[chapter],
            forcedVerified = old.forcedVerified || chapter in forcedVerified,
        )
        if (merged != byChapter[chapter]) changed.add(merged)
    }
    return changed
}
