package com.mcqbooks.study.data.parse

import com.mcqbooks.study.data.repo.NormBox
import com.mcqbooks.study.data.repo.PageInfo
import com.mcqbooks.study.data.repo.columnOf
import com.mcqbooks.study.data.repo.pageOfId
import com.mcqbooks.study.data.repo.sortKey
import com.mcqbooks.study.data.repo.sortKeyFromId
import com.mcqbooks.study.data.repo.yPerMille
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

data class ParsedQuestion(
    val id: String,
    val chapter: Int,
    val number: Int,
    val image: String?,
    /** Opaque label: only displayed, never interpreted. */
    val answer: String?,
    val answerImage: String?,
    val flags: List<String>,
    /** Format 2: the old style id (ch03_q012), used to keep stars when a book is re-cut. */
    val legacyId: String? = null,
    /** Format 2: 0-based page index of the first piece. Null in format 1. */
    val page: Int? = null,
    val box: NormBox? = null,
    /** Format 2: from the id. Format 1: the list index. */
    val sortKey: Long = 0L,
)

data class ParsedChapter(val chapter: Int, val preview: String?, val page: Int?)

data class ParsedBook(
    val name: String,
    val style: String?,
    val questions: List<ParsedQuestion>,
    /** Entries ignored because they had no usable or unique id. */
    val skipped: Int,
    /** 1 or 2. */
    val format: Int = 1,
    val pages: List<PageInfo> = emptyList(),
    val chapters: List<ParsedChapter> = emptyList(),
    /** Expected question counts from a structured text extraction audit. */
    val expectedCounts: Map<Int, Int> = emptyMap(),
)

sealed interface ParseResult {
    data class Success(val book: ParsedBook) : ParseResult
    data class UnsupportedFormat(val found: String) : ParseResult
    data class Invalid(val reason: String) : ParseResult
}

/** Reads book.json (format 1 and 2) tolerantly: unknown fields are ignored, missing ones get defaults. */
object BookParser {

    fun parse(text: String, fallbackName: String): ParseResult {
        val root = try {
            Json.parseToJsonElement(text.removePrefix("\uFEFF"))
        } catch (e: Exception) {
            return ParseResult.Invalid("not valid JSON")
        }
        if (root !is JsonObject) return ParseResult.Invalid("not a JSON object")

        val format = root["format"].asText()
        val formatNumber = format?.toIntOrNull()
        if (formatNumber != 1 && formatNumber != 2) {
            return ParseResult.UnsupportedFormat(format ?: "missing")
        }
        val entries = root["questions"] as? JsonArray
            ?: return ParseResult.Invalid("no questions list")

        val pages = if (formatNumber == 2) parsePages(root["pages"]) else emptyList()
        val chapters = if (formatNumber == 2) parseChapters(root["chapters"]) else emptyList()
        val expectedCounts = (root["expected_counts"] as? JsonObject)?.mapNotNull { (key, value) ->
            val chapter = key.toIntOrNull() ?: return@mapNotNull null
            val count = (value as? JsonPrimitive)?.content?.toIntOrNull() ?: return@mapNotNull null
            if (chapter > 0 && count >= 0) chapter to count else null
        }?.toMap().orEmpty()

        val questions = ArrayList<ParsedQuestion>(entries.size)
        val ids = HashSet<String>()
        var skipped = 0
        for (entry in entries) {
            val question = (entry as? JsonObject)?.let { parseQuestion(it, questions.size, formatNumber, pages) }
            if (question == null || !ids.add(question.id)) {
                skipped++
            } else {
                questions.add(question)
            }
        }

        return ParseResult.Success(
            ParsedBook(
                name = root["book"].asText()?.trim() ?: fallbackName,
                style = root["style"].asText(),
                questions = questions,
                skipped = skipped,
                format = formatNumber,
                pages = pages,
                chapters = chapters,
                expectedCounts = expectedCounts,
            ),
        )
    }

    private fun parsePages(element: JsonElement?): List<PageInfo> {
        val array = element as? JsonArray ?: return emptyList()
        // Unusable entries keep their place, because a page is addressed by its index.
        return array.map { entry ->
            val obj = entry as? JsonObject
            PageInfo(
                name = obj?.get("name").asText().orEmpty(),
                chapter = obj?.get("chapter").asText()?.toIntOrNull() ?: 0,
            )
        }
    }

    private fun parseChapters(element: JsonElement?): List<ParsedChapter> {
        val obj = element as? JsonObject ?: return emptyList()
        val result = ArrayList<ParsedChapter>()
        for ((key, value) in obj) {
            val chapter = key.toIntOrNull() ?: continue
            val info = value as? JsonObject
            result.add(
                ParsedChapter(
                    chapter = chapter,
                    preview = safePath(info?.get("preview").asText()),
                    page = info?.get("page").asText()?.toIntOrNull(),
                ),
            )
        }
        return result.sortedBy { it.chapter }
    }

    private fun parseQuestion(json: JsonObject, index: Int, format: Int, pages: List<PageInfo>): ParsedQuestion? {
        val chapterField = json["chapter"].asText()?.toIntOrNull()
        val number = json["number"].asText()?.toIntOrNull()
        val id = json["id"].asText()
            ?: if (chapterField != null && number != null) "ch${chapterField}_q$number" else return null

        var page: Int? = null
        var box: NormBox? = null
        var key = index.toLong()
        var chapter = chapterField ?: 0
        if (format == 2) {
            val source = (json["source"] as? JsonArray)?.firstNotNullOfOrNull { it as? JsonObject }
            page = source?.get("page_index").asText()?.toIntOrNull() ?: pageOfId(id)
            box = parseBox(source?.get("box"))
            key = sortKeyFromId(id) ?: when {
                page != null && box != null -> sortKey(page, columnOf(box), yPerMille(box))
                page != null -> sortKey(page, 0, 0)
                else -> index.toLong()
            }
            // The chapter of a question is the chapter of its page.
            page?.let { p -> pages.getOrNull(p)?.let { chapter = it.chapter } }
        }

        return ParsedQuestion(
            id = id,
            chapter = chapter,
            number = number ?: 0,
            image = safePath(json["image"].asText()),
            answer = json["answer"].asText(),
            answerImage = safePath(json["answer_image"].asText()),
            flags = (json["flags"] as? JsonArray)?.mapNotNull { it.asText() }.orEmpty(),
            legacyId = if (format == 2) json["legacy_id"].asText() else null,
            page = page,
            box = box,
            sortKey = key,
        )
    }

    private fun parseBox(element: JsonElement?): NormBox? {
        val array = element as? JsonArray ?: return null
        if (array.size < 4) return null
        val values = FloatArray(4)
        for (i in 0 until 4) {
            val primitive = array[i] as? JsonPrimitive ?: return null
            if (primitive is JsonNull) return null
            values[i] = (primitive.content.toFloatOrNull() ?: return null).coerceIn(0f, 1f)
        }
        return NormBox(values[0], values[1], values[2], values[3])
    }

    /** The text of a string or number; null for null, blank, objects and lists. */
    private fun JsonElement?.asText(): String? {
        if (this !is JsonPrimitive || this is JsonNull) return null
        return content.takeIf { it.isNotBlank() }
    }

    /** Accepts only paths that stay inside the book folder. */
    private fun safePath(path: String?): String? {
        if (path == null) return null
        val parts = path.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        return parts.joinToString("/")
    }
}
