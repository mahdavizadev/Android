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
) {
    fun toEntity(sortOrder: Long, now: Long): FactEntity = FactEntity(
        id, book, topic, page, text, stars, type, drugs, table, row, col,
        final70, mine, q, image, "{}", false, sortOrder, now,
    )
}

data class FactsImportBatch(val facts: List<ImportedFact>, val removeIds: Set<String>)
data class FactsImportSummary(val new: Int, val updated: Int, val unchanged: Int, val keptWithChanges: Int, val removed: Int, val editedRemoved: Int, val keptOnRemoveIds: List<String> = emptyList())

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
                    val image = str("image").takeIf { it.isNotBlank() }
                    if (image != null) {
                        val bytes = try { java.util.Base64.getMimeDecoder().decode(image) }
                        catch (_: Exception) { throw IllegalArgumentException("'image' is not valid base64 JPEG.") }
                        if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte() ||
                            bytes[bytes.lastIndex - 1] != 0xFF.toByte() || bytes.last() != 0xD9.toByte()) {
                            throw IllegalArgumentException("'image' must be a complete JPEG encoded as base64.")
                        }
                    }
                    all += ImportedFact(id, book, topic, page, factText, stars, type, drugs, table, row, col, final70, mine, q, image)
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


/** Reconcile editable fields against the imported baseline; retain unrelated overrides. */
fun factOverridesAfterEdit(existing: FactEntity, text: String, stars: Int, type: String, drugs: String): String {
    val overrides = runCatching {
        jsonParser.parseToJsonElement(existing.overridesJson).jsonObject.toMutableMap()
    }.getOrDefault(mutableMapOf())
    if (text == existing.text) overrides.remove("text") else overrides["text"] = kotlinx.serialization.json.JsonPrimitive(text)
    if (stars == existing.stars) overrides.remove("stars") else overrides["stars"] = kotlinx.serialization.json.JsonPrimitive(stars)
    if (type == existing.type) overrides.remove("type") else overrides["type"] = kotlinx.serialization.json.JsonPrimitive(type)
    if (drugs == existing.drugs) overrides.remove("drugs") else overrides["drugs"] = kotlinx.serialization.json.JsonPrimitive(drugs)
    return JsonObject(overrides).toString()
}

/** A user-created or user-edited fact must never be removed by an import directive. */
fun shouldKeepFactOnImportRemoval(existing: FactEntity): Boolean = existing.mine || existing.hasUserChanges()


data class LastFactsRange(val book: String, val fromPage: Int, val toPage: Int)
data class LastFactsTopic(val book: String, val topic: String)
data class LastFactsReview(
    val book: String,
    val topic: String,
    val fromPage: Int,
    val toPage: Int,
    val ranges: List<LastFactsRange> = listOf(LastFactsRange(book, fromPage, toPage)),
    val topics: List<LastFactsTopic> = listOf(LastFactsTopic(book, topic)),
    val topicIndex: Int = 0,
)

fun encodeLastFactsReview(review: LastFactsReview): String = kotlinx.serialization.json.buildJsonObject {
    put("book", kotlinx.serialization.json.JsonPrimitive(review.book))
    put("topic", kotlinx.serialization.json.JsonPrimitive(review.topic))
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
        }) }
    })
}.toString()

fun decodeLastFactsReview(raw: String): LastFactsReview? = runCatching {
    val obj = jsonParser.parseToJsonElement(raw).jsonObject
    val book = obj.getValue("book").jsonPrimitive.content
    val topic = obj.getValue("topic").jsonPrimitive.content
    val from = obj.getValue("fromPage").jsonPrimitive.int
    val to = obj.getValue("toPage").jsonPrimitive.int
    val ranges = (obj["ranges"] as? JsonArray)?.map { it.jsonObject.let {
        LastFactsRange(it.getValue("book").jsonPrimitive.content, it.getValue("fromPage").jsonPrimitive.int, it.getValue("toPage").jsonPrimitive.int)
    } } ?: listOf(LastFactsRange(book, from, to))
    val topics = (obj["topics"] as? JsonArray)?.map { it.jsonObject.let {
        LastFactsTopic(it.getValue("book").jsonPrimitive.content, it.getValue("topic").jsonPrimitive.content)
    } } ?: listOf(LastFactsTopic(book, topic))
    LastFactsReview(book, topic, from, to, ranges, topics, (obj["topicIndex"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, (topics.size - 1).coerceAtLeast(0)))
}.getOrNull()
