package com.mcqbooks.study.data.facts

import com.mcqbooks.study.data.db.FactEntity
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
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
data class FactsImportSummary(val new: Int, val updated: Int, val unchanged: Int, val keptWithChanges: Int, val removed: Int, val editedRemoved: Int)

object FactsImportParser {
    fun parse(files: List<String>): FactsImportBatch {
        require(files.isNotEmpty()) { "Choose at least one facts JSON file." }
        val all = ArrayList<ImportedFact>()
        val ids = HashSet<String>()
        val removals = LinkedHashSet<String>()
        files.forEachIndexed { fileIndex, text ->
            val root = try { jsonParser.parseToJsonElement(text).jsonObject }
            catch (e: Exception) { throw IllegalArgumentException("File ${fileIndex + 1}: invalid JSON (${e.message ?: "parse error"}).") }
            require(root["format"]?.jsonPrimitive?.contentOrNull == "mcqbooks-facts") { "File ${fileIndex + 1}: format must be mcqbooks-facts." }
            require(root["version"]?.jsonPrimitive?.intOrNull == 1) { "File ${fileIndex + 1}: unsupported facts version." }
            val rows = root["facts"] as? JsonArray ?: throw IllegalArgumentException("File ${fileIndex + 1}: facts must be a list.")
            rows.forEachIndexed { rowIndex, element ->
                val label = "File ${fileIndex + 1}, record ${rowIndex + 1}"
                val obj = element as? JsonObject ?: throw IllegalArgumentException("$label: expected an object.")
                fun str(key: String, required: Boolean = false): String {
                    val value = obj[key]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (required && value.isBlank()) throw IllegalArgumentException("$label: '$key' cannot be empty.")
                    return value
                }
                fun bool(key: String, default: Boolean = false): Boolean = obj[key]?.jsonPrimitive?.booleanOrNull ?: default
                val id = str("id", true)
                if (!ids.add(id)) throw IllegalArgumentException("$label: duplicate id '$id' in the selected files.")
                val book = str("book", true)
                val topic = str("topic", true)
                val factText = str("text", true)
                val stars = obj["stars"]?.jsonPrimitive?.intOrNull ?: 0
                if (stars !in 1..3) throw IllegalArgumentException("$label: stars must be 1, 2 or 3.")
                val type = str("type", true)
                if (type !in factTypes) throw IllegalArgumentException("$label: invalid type '$type'.")
                val table = str("table")
                val row = str("row")
                val col = str("col")
                if (listOf(table, row, col).count { it.isNotBlank() } !in listOf(0, 3)) {
                    throw IllegalArgumentException("$label: table, row and col must either all be filled or all be empty.")
                }
                val page = obj["page"]?.jsonPrimitive?.intOrNull ?: 0
                val q = obj["q"]?.jsonPrimitive?.intOrNull ?: 0
                if (page < 0 || q < 0) throw IllegalArgumentException("$label: page and q cannot be negative.")
                val image = str("image").takeIf { it.isNotBlank() }
                if (image != null) {
                    val bytes = try { java.util.Base64.getMimeDecoder().decode(image) } catch (_: Exception) { throw IllegalArgumentException("$label: image is not valid base64 JPEG.") }
                    if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) {
                        throw IllegalArgumentException("$label: image must be a JPEG encoded as base64.")
                    }
                }
                all += ImportedFact(id, book, topic, page, factText, stars, type, str("drugs"), table, row, col,
                    bool("final70"), bool("mine"), q, image)
            }
            val remove = root["remove"]
            if (remove != null) {
                val array = remove as? JsonArray ?: throw IllegalArgumentException("File ${fileIndex + 1}: remove must be a list of ids.")
                array.forEach { item ->
                    val id = item.jsonPrimitive.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: throw IllegalArgumentException("File ${fileIndex + 1}: remove contains an empty id.")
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
