package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val factTypes = setOf("number", "drug", "sign", "most-common", "exception", "criteria", "pathology", "other")
private val jsonParser = Json { ignoreUnknownKeys = true }

data class ImportedFact(
    val id: String, val book: String, val topic: String, val page: Int, val text: String,
    val stars: Int, val type: String, val drugs: String, val table: String, val row: String,
    val col: String, val final70: Boolean, val mine: Boolean, val q: Int?, val image: String?,
    val chapter: Int = 0, val chapterTitle: String = "",
) {
    fun toEntity(sortOrder: Long, now: Long): FactEntity = FactEntity(
        id, book, topic, page, text, stars, type, drugs, table, row, col,
        final70, mine, q, image, "{}", false, sortOrder, now,
    ).copy(chapter = chapter, chapterTitle = chapterTitle)
}

data class FactsImportBatch(val facts: List<ImportedFact>, val removeIds: Set<String>)
data class FactsImportConflict(
    val id: String,
    val mineText: String,
    val mineFinal70: Boolean,
    val fileText: String,
    val fileFinal70: Boolean,
    val fileRemoved: Boolean = false,
    val incoming: ImportedFact? = null,
)
data class FactsImportSummary(
    val new: Int,
    val updated: Int,
    val unchanged: Int,
    val keptWithChanges: Int,
    val removed: Int,
    val editedRemoved: Int,
    val keptOnRemoveIds: List<String> = emptyList(),
    val conflicts: List<FactsImportConflict> = emptyList(),
)

object FactsImportParser {
    fun parse(files: List<String>): FactsImportBatch {
        require(files.isNotEmpty()) { "Choose at least one facts JSON file." }
        val all = ArrayList<ImportedFact>()
        val ids = HashSet<String>()
        val removals = LinkedHashSet<String>()
        files.forEachIndexed { fileIndex, text ->
            val fileLabel = "File ${fileIndex + 1}"
            val root = try { jsonParser.parseToJsonElement(text).jsonObject }
            catch (e: Exception) { throw IllegalArgumentException("$fileLabel: invalid JSON (${e.message ?: "parse error"}).") }
            val format = (root["format"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            require(format == "mcqbooks-facts") { "$fileLabel: format must be mcqbooks-facts." }
            val version = (root["version"] as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
            require(version == 1) { "$fileLabel: unsupported facts version." }
            val rows = root["facts"] as? JsonArray ?: throw IllegalArgumentException("$fileLabel: facts must be a list.")
            rows.forEachIndexed { rowIndex, element ->
                val label = "$fileLabel, record ${rowIndex + 1}"
                try {
                    val obj = element as? JsonObject ?: throw IllegalArgumentException("expected an object.")
                    fun str(key: String, required: Boolean = false): String {
                        val elementValue = obj[key]
                        val primitive = elementValue as? kotlinx.serialization.json.JsonPrimitive
                        if (elementValue != null && primitive == null) throw IllegalArgumentException("'$key' must be text.")
                        if (primitive != null && !primitive.isString) throw IllegalArgumentException("'$key' must be text.")
                        val value = primitive?.contentOrNull.orEmpty()
                        if (required && value.isBlank()) throw IllegalArgumentException("'$key' cannot be empty.")
                        return value
                    }
                    fun integer(key: String, default: Int? = null): Int {
                        val elementValue = obj[key] ?: return default ?: throw IllegalArgumentException("'$key' is required.")
                        val value = (elementValue as? kotlinx.serialization.json.JsonPrimitive)?.intOrNull
                            ?: throw IllegalArgumentException("'$key' must be an integer.")
                        return value
                    }
                    fun bool(key: String): Boolean = (obj[key] as? kotlinx.serialization.json.JsonPrimitive)?.booleanOrNull
                        ?: throw IllegalArgumentException("'$key' must be true or false.")

                    val id = str("id", true)
                    if (!ids.add(id)) throw IllegalArgumentException("duplicate id '$id' in the selected files.")
                    val book = str("book", true)
                    val topic = str("topic", true)
                    val factText = str("text", true)
                    val page = integer("page")
                    val stars = integer("stars")
                    if (stars !in 1..3) throw IllegalArgumentException("'stars' must be 1, 2 or 3.")
                    val type = str("type", true)
                    if (type !in factTypes) throw IllegalArgumentException("invalid type '$type'.")
                    val drugs = str("drugs")
                    val table = str("table")
                    val row = str("row")
                    val col = str("col")
                    if (listOf(table, row, col).count { it.isNotBlank() } !in listOf(0, 3)) {
                        throw IllegalArgumentException("'table', 'row' and 'col' must either all be filled or all be empty.")
                    }
                    val final70 = bool("final70")
                    val mine = bool("mine")
                    val q = integer("q", 0)
                    if (page < 0 || q < 0) throw IllegalArgumentException("'page' and 'q' cannot be negative.")
                    val chapter = integer("chapter", 0)
                    if (chapter < 0) throw IllegalArgumentException("chapter cannot be negative.")
                    val chapterTitle = str("chapterTitle")
                    val image = str("image").takeIf { it.isNotBlank() }
                    if (image != null) {
                        val bytes = try { java.util.Base64.getMimeDecoder().decode(image) }
                        catch (_: Exception) { throw IllegalArgumentException("'image' is not valid base64 JPEG.") }
                        if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte() ||
                            bytes[bytes.lastIndex - 1] != 0xFF.toByte() || bytes.last() != 0xD9.toByte()) {
                            throw IllegalArgumentException("'image' must be a complete JPEG encoded as base64.")
                        }
                    }
                    all += ImportedFact(id, book, topic, page, factText, stars, type, drugs, table, row, col, final70, mine, q, image, chapter, chapterTitle)
                } catch (e: IllegalArgumentException) {
                    throw IllegalArgumentException("$label: ${e.message ?: "invalid record"}")
                } catch (e: Exception) {
                    throw IllegalArgumentException("$label: invalid field value (${e.message ?: "unknown error"}).")
                }
            }
            val remove = root["remove"]
            if (remove != null) {
                val array = remove as? JsonArray ?: throw IllegalArgumentException("$fileLabel: remove must be a list of ids.")
                array.forEach { item ->
                    val primitive = item as? kotlinx.serialization.json.JsonPrimitive
                    val id = primitive?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: throw IllegalArgumentException("$fileLabel: remove contains an empty or non-text id.")
                    removals += id
                }
            }
        }
        return FactsImportBatch(all, removals)
    }
}

public fun FactEntity.hasUserChanges(): Boolean = runCatching {
    val obj = jsonParser.parseToJsonElement(overridesJson).jsonObject
    obj.isNotEmpty()
}.getOrDefault(false)

public fun FactEntity.displayText(): String = overrideString("text", text)
public fun FactEntity.displayDrugs(): String = overrideString("drugs", drugs)
public fun FactEntity.displayType(): String = overrideString("type", type)
public fun FactEntity.displayStars(): Int = overrideInt("stars", stars)
public fun FactEntity.displayFinal70(): Boolean = overrideBoolean("final70", final70)
private fun FactEntity.overrideString(key: String, fallback: String): String = runCatching {
    jsonParser.parseToJsonElement(overridesJson).jsonObject[key]?.jsonPrimitive?.contentOrNull ?: fallback
}.getOrDefault(fallback)
private fun FactEntity.overrideInt(key: String, fallback: Int): Int = runCatching {
    jsonParser.parseToJsonElement(overridesJson).jsonObject[key]?.jsonPrimitive?.intOrNull ?: fallback
}.getOrDefault(fallback)
private fun FactEntity.overrideBoolean(key: String, fallback: Boolean): Boolean = runCatching {
    jsonParser.parseToJsonElement(overridesJson).jsonObject[key]?.jsonPrimitive?.booleanOrNull ?: fallback
}.getOrDefault(fallback)


enum class FactMergeKind { NEW, UPDATED, UNCHANGED }
data class FactMergeResult(val fact: FactEntity, val kind: FactMergeKind, val keptUserChanges: Boolean)

fun normalizedFactOverrides(existing: FactEntity, text: String, stars: Int, type: String, drugs: String): String {
    val values = mapOf("text" to kotlinx.serialization.json.JsonPrimitive(text),
        "stars" to kotlinx.serialization.json.JsonPrimitive(stars),
        "type" to kotlinx.serialization.json.JsonPrimitive(type),
        "drugs" to kotlinx.serialization.json.JsonPrimitive(drugs))
    val imported = mapOf("text" to existing.text, "stars" to existing.stars,
        "type" to existing.type, "drugs" to existing.drugs)
    val overrides = runCatching { jsonParser.parseToJsonElement(existing.overridesJson).jsonObject.toMutableMap() }
        .getOrDefault(mutableMapOf())
    values.forEach { (key, value) ->
        if (when (key) {
            "text" -> text == imported.getValue(key)
            "stars" -> stars == imported.getValue(key)
            "type" -> type == imported.getValue(key)
            else -> drugs == imported.getValue(key)
        }) overrides.remove(key) else overrides[key] = value
    }
    return JsonObject(overrides).toString()
}

/** Chapters represented by re-imported IDs that previously belonged to this topic. */
fun importedChaptersForTopic(
    existing: Map<String, FactEntity>,
    incoming: List<ImportedFact>,
    book: String,
    topic: String,
): Set<Int> = incoming.asSequence().filter { row ->
    val old = existing[row.id]
    old != null && old.book == book && old.topic == topic && row.book == book && row.topic == topic
}.map { it.chapter }.toSet()

fun mergeImportedFact(existing: FactEntity?, incoming: ImportedFact, nextOrder: Long, now: Long): FactMergeResult {
    if (existing == null) return FactMergeResult(incoming.toEntity(nextOrder, now), FactMergeKind.NEW, false)
    if (existing.mine) return FactMergeResult(existing, FactMergeKind.UNCHANGED, existing.hasUserChanges())
    val candidate = incoming.toEntity(existing.sortOrder, existing.importedAt).copy(
        overridesJson = existing.overridesJson, deleted = existing.deleted,
    )
    val oldBase = existing.copy(overridesJson = "{}", deleted = false)
    val newBase = candidate.copy(overridesJson = "{}", deleted = false)
    return FactMergeResult(candidate, if (oldBase == newBase) FactMergeKind.UNCHANGED else FactMergeKind.UPDATED, existing.hasUserChanges())
}


/** Returns a review choice when a saved text/Final 70 edit conflicts with the incoming file. */
fun factsImportConflict(existing: FactEntity, incoming: ImportedFact?): FactsImportConflict? {
    if (!existing.hasUserChanges()) return null
    if (incoming == null) {
        if (!shouldKeepFactOnImportRemoval(existing)) return null
        return FactsImportConflict(
            id = existing.id, mineText = existing.displayText(), mineFinal70 = existing.displayFinal70(),
            fileText = "remove", fileFinal70 = false, fileRemoved = true,
        )
    }
    if (existing.displayText() == incoming.text && existing.displayFinal70() == incoming.final70) return null
    return FactsImportConflict(
        id = existing.id, mineText = existing.displayText(), mineFinal70 = existing.displayFinal70(),
        fileText = incoming.text, fileFinal70 = incoming.final70, incoming = incoming,
    )
}

/** A user-created or user-edited fact must never be removed by an import directive. */
fun shouldKeepFactOnImportRemoval(existing: FactEntity): Boolean = existing.mine || existing.hasUserChanges()


data class LastFactsRange(val book: String, val fromPage: Int, val toPage: Int)
data class LastFactsTopic(val book: String, val topic: String, val chapter: Int = 0)
data class LastFactsReview(
    val book: String,
    val topic: String,
    val fromPage: Int,
    val toPage: Int,
    val ranges: List<LastFactsRange> = listOf(LastFactsRange(book, fromPage, toPage)),
    val topics: List<LastFactsTopic> = listOf(LastFactsTopic(book, topic)),
    val topicIndex: Int = 0,
    val chapter: Int = 0,
)

fun encodeLastFactsReview(review: LastFactsReview): String = kotlinx.serialization.json.buildJsonObject {
    put("book", kotlinx.serialization.json.JsonPrimitive(review.book))
    put("topic", kotlinx.serialization.json.JsonPrimitive(review.topic))
    put("chapter", kotlinx.serialization.json.JsonPrimitive(review.chapter))
    put("fromPage", kotlinx.serialization.json.JsonPrimitive(review.fromPage))
    put("toPage", kotlinx.serialization.json.JsonPrimitive(review.toPage))
    put("topicIndex", kotlinx.serialization.json.JsonPrimitive(review.topicIndex))
    put("ranges", kotlinx.serialization.json.buildJsonArray {
        review.ranges.forEach { add(kotlinx.serialization.json.buildJsonObject {
            put("book", kotlinx.serialization.json.JsonPrimitive(it.book))
            put("fromPage", kotlinx.serialization.json.JsonPrimitive(it.fromPage))
            put("toPage", kotlinx.serialization.json.JsonPrimitive(it.toPage))
        }) }
    })
    put("topics", kotlinx.serialization.json.buildJsonArray {
        review.topics.forEach { add(kotlinx.serialization.json.buildJsonObject {
            put("book", kotlinx.serialization.json.JsonPrimitive(it.book))
            put("topic", kotlinx.serialization.json.JsonPrimitive(it.topic))
            put("chapter", kotlinx.serialization.json.JsonPrimitive(it.chapter))
        }) }
    })
}.toString()

fun decodeLastFactsReview(raw: String): LastFactsReview? = runCatching {
    val obj = jsonParser.parseToJsonElement(raw).jsonObject
    val ranges = (obj["ranges"] as? JsonArray)?.map { it.jsonObject.let {
        LastFactsRange(
            it.getValue("book").jsonPrimitive.content,
            (it["fromPage"] ?: it["from"])!!.jsonPrimitive.int,
            (it["toPage"] ?: it["to"])!!.jsonPrimitive.int,
        )
    } }.orEmpty()
    val topics = (obj["topics"] as? JsonArray)?.map { it.jsonObject.let {
        LastFactsTopic(it.getValue("book").jsonPrimitive.content, it.getValue("topic").jsonPrimitive.content, it["chapter"]?.jsonPrimitive?.intOrNull ?: 0)
    } }.orEmpty()
    val index = (obj["topicIndex"] ?: obj["index"])?.jsonPrimitive?.intOrNull ?: 0
    val selectedTopic = topics.getOrNull(index.coerceIn(0, (topics.size - 1).coerceAtLeast(0)))
    val book = obj["book"]?.jsonPrimitive?.contentOrNull ?: selectedTopic?.book ?: ranges.firstOrNull()?.book ?: error("Review has no book.")
    val topic = obj["topic"]?.jsonPrimitive?.contentOrNull ?: selectedTopic?.topic ?: error("Review has no topic.")
    val currentRange = ranges.firstOrNull { it.book == book } ?: ranges.firstOrNull()
    val from = obj["fromPage"]?.jsonPrimitive?.intOrNull ?: currentRange?.fromPage ?: 0
    val to = obj["toPage"]?.jsonPrimitive?.intOrNull ?: currentRange?.toPage ?: 0
    val safeRanges = ranges.ifEmpty { listOf(LastFactsRange(book, from, to)) }
    val safeTopics = topics.ifEmpty { listOf(LastFactsTopic(book, topic)) }
    LastFactsReview(book, topic, from, to, safeRanges, safeTopics, index.coerceIn(0, (safeTopics.size - 1).coerceAtLeast(0)), obj["chapter"]?.jsonPrimitive?.intOrNull ?: selectedTopic?.chapter ?: 0)
}.getOrNull()
