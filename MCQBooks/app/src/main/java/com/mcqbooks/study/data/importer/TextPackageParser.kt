package com.mcqbooks.study.data.importer

import kotlinx.serialization.json.*

internal data class TextPackageQuestion(
    val id: String, val chapter: Int, val number: Int, val chapterTitle: String,
    val stem: String, val source: String, val options: List<Pair<String, String>>,
    val answerLabel: String?, val flags: List<String>,
)

internal data class TextPackageBook(
    val name: String, val questions: List<TextPackageQuestion>,
    val expectedCounts: Map<Int, Int>, val warnings: List<String>,
)

internal data class TextChapterManifest(val expectedCounts: Map<Int, Int>, val chapterNames: Map<Int, String>)

/** Manual values win, then the embedded manifest, then the legacy validation report. */
internal fun expectedCountsWithPriority(
    manifest: Map<Int, Int>, report: Map<Int, Int>, manual: Map<Int, Int?>,
): Map<Int, Int> = (report.keys + manifest.keys + manual.keys).associateWithNotNull { chapter ->
    when {
        manual.containsKey(chapter) -> manual[chapter]
        manifest.containsKey(chapter) -> manifest[chapter]
        else -> report[chapter]
    }
}

private inline fun <K, V : Any> Set<K>.associateWithNotNull(value: (K) -> V?): Map<K, V> =
    mapNotNull { key -> value(key)?.let { key to it } }.toMap()

internal object TextPackageParser {
    private val letters = listOf("الف", "ب", "ج", "د")
    private val optionKeys = listOf("option_a", "option_b", "option_c", "option_d")
    private val expectedPattern = Regex("(?m)^Chapter\\s+(\\d+)\\s*\\|[^\\n]*\\n\\s*expected=(\\d+)")

    fun parseJson(text: String, fallbackName: String, report: String? = null, review: String? = null): TextPackageBook {
        val root = runCatching { Json.parseToJsonElement(text.removePrefix("\uFEFF")) as? JsonObject }
            .getOrNull() ?: error("questions_answers.json is not a valid JSON object")
        val entries = root["questions"] as? JsonArray ?: error("questions_answers.json has no questions array")
        val manifestResult = parseManifest(root["manifest"])
        val reportExpected = expectedPattern.findAll(report.orEmpty()).associate {
            it.groupValues[1].toInt() to it.groupValues[2].toInt()
        }
        val expected = manifestResult.manifest?.expectedCounts ?: reportExpected
        val chapterNames = manifestResult.manifest?.chapterNames.orEmpty()
        val answers = (root["answers"] as? JsonArray ?: JsonArray(emptyList()))
            .mapNotNull { it as? JsonObject }.mapNotNull { obj -> obj.text("qid")?.let { it to obj } }.toMap()
        val reviewFlagsById = review.orEmpty().lineSequence().drop(1).mapNotNull { line ->
            val columns = line.removePrefix("\uFEFF").split(',', limit = 3)
            if (columns.size < 2) null else columns[0].trim() to columns[1].split(';').map { it.trim() }.filter { it.isNotBlank() }
        }.toMap()
        val seen = HashSet<String>()
        val questions = ArrayList<TextPackageQuestion>()
        var skipped = 0
        entries.forEach { element ->
            val obj = element as? JsonObject
            if (obj == null) { skipped++; return@forEach }
            val id = obj.text("qid")?.trim().orEmpty()
            val chapter = obj.int("chapter_no") ?: 0
            val number = obj.int("number") ?: 0
            val stem = obj.text("question")?.trim().orEmpty()
            if (id.isBlank() || chapter < 1 || number < 1 || stem.isBlank() || !seen.add(id)) {
                skipped++
                return@forEach
            }
            val options = letters.zip(optionKeys).mapNotNull { (letter, key) ->
                obj.text(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { letter to it }
            }
            val answer = answers[id]
            val letter = answer?.text("answer")?.trim().orEmpty()
            val answerText = answer?.text("answer_text")?.trim().orEmpty()
            val status = answer?.text("status").orEmpty()
            val flags = buildList {
                if (options.size < 4) add("options<4")
                if (letter.isBlank()) add("answer_missing")
                if (status.startsWith("inferred", true)) add("answer_inferred")
                addAll(reviewFlagsById[id].orEmpty())
            }.distinct()
            val answerLabel = letter.takeIf { it.isNotBlank() }?.let {
                if (answerText.isBlank()) it else "$it) $answerText"
            }
            questions += TextPackageQuestion(
                id, chapter, number, obj.text("chapter_title") ?: chapterNames[chapter].orEmpty(), stem,
                obj.text("source").orEmpty(), options, answerLabel, flags,
            )
        }
        if (questions.isEmpty()) error("No usable questions were found in questions_answers.json")
        val warnings = ArrayList<String>()
        if (manifestResult.warning != null) warnings += manifestResult.warning
        if (skipped > 0) warnings += "$skipped invalid or duplicate question records were skipped."
        val flagged = reviewFlagsById.values.flatten().count { it.isNotBlank() && it != "answer_missing" }
        if (flagged > 0) warnings += "$flagged questions are flagged for review in needs_review.csv."
        val inferredAnswers = questions.count { "answer_inferred" in it.flags }
        if (inferredAnswers > 0) warnings += "$inferredAnswers answers were inferred by the extractor."
        val actual = questions.groupingBy { it.chapter }.eachCount()
        expected.toSortedMap().forEach { (chapter, count) ->
            val found = actual[chapter] ?: 0
            if (found != count) warnings += "Chapter $chapter: expected $count questions but found $found."
        }
        return TextPackageBook(fallbackName.ifBlank { "Imported MCQ Book" }, questions, expected, warnings)
    }

    private data class ManifestResult(val manifest: TextChapterManifest?, val warning: String?)

    private fun parseManifest(element: JsonElement?): ManifestResult {
        if (element == null) return ManifestResult(null, null)
        fun invalid(reason: String) = ManifestResult(null, "The embedded chapter manifest is invalid ($reason); legacy validation-report counts were used when available.")
        val obj = element as? JsonObject ?: return invalid("expected an object")
        fun strictInt(value: JsonElement?): Int? {
            val primitive = value as? JsonPrimitive ?: return null
            if (primitive.isString || primitive is JsonNull) return null
            return primitive.content.toIntOrNull()
        }
        if (strictInt(obj["schema_version"]) != 1) return invalid("unsupported schema_version")
        if (obj["book_id"].asManifestText().isBlank() || obj["book_prefix"].asManifestText().isBlank()) return invalid("book_id/book_prefix is missing")
        val total = strictInt(obj["total_questions"]) ?: return invalid("total_questions must be an integer")
        if (total < 0) return invalid("total_questions cannot be negative")
        val chapters = obj["chapters"] as? JsonArray ?: return invalid("chapters must be an array")
        val counts = LinkedHashMap<Int, Int>()
        val names = LinkedHashMap<Int, String>()
        for (entry in chapters) {
            val chapter = entry as? JsonObject ?: return invalid("chapter entry must be an object")
            val number = strictInt(chapter["chapter_number"]) ?: return invalid("chapter_number must be an integer")
            val count = strictInt(chapter["expected_question_count"]) ?: return invalid("expected_question_count must be an integer")
            if (number < 1 || count < 0) return invalid("chapter number/count is out of range")
            if (counts.put(number, count) != null) return invalid("duplicate chapter_number $number")
            names[number] = chapter["chapter_name"].asManifestText()
        }
        if (counts.values.sum() != total) return invalid("total_questions does not equal the chapter-count sum")
        return ManifestResult(TextChapterManifest(counts, names), null)
    }

    private fun JsonElement?.asManifestText(): String =
        (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.trim().orEmpty()

    fun parseAnki(text: String, fallbackName: String): TextPackageBook {
        val questions = ArrayList<TextPackageQuestion>()
        var skipped = 0
        text.lineSequence().forEach { line ->
            if (line.isBlank() || line.startsWith("#")) return@forEach
            val fields = line.split('\t', limit = 4)
            if (fields.size != 4) { skipped++; return@forEach }
            val id = fields[0].trim()
            val chapter = Regex("Ch(\\d+)").find(fields[3])?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("-C(\\d+)-").find(id)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
            val number = Regex("-Q(\\d+)").find(id)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: questions.size + 1
            val chapterTitle = Regex("Ch(\\d+)_([^\\s]+)").find(fields[3])?.groupValues?.getOrNull(2)?.replace("_", " ").orEmpty()
            val front = decodeHtml(fields[1].replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), "")).trim()
            val back = decodeHtml(fields[2].replace(Regex("(?i)<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), "")).trim()
            if (id.isBlank() || front.isBlank()) { skipped++; return@forEach }
            val answer = back.takeIf { it.isNotBlank() && it != "?" }
            questions += TextPackageQuestion(
                id, chapter, number, chapterTitle, front, "", emptyList(), answer,
                if (answer == null) listOf("answer_missing") else emptyList(),
            )
        }
        if (questions.isEmpty()) error("No Anki question rows were found in this TXT file")
        val warnings = if (skipped > 0) listOf("$skipped malformed Anki rows were skipped.") else emptyList()
        return TextPackageBook(fallbackName.ifBlank { "Imported MCQ Book" }, questions, emptyMap(), warnings)
    }

    fun toBookJson(book: TextPackageBook, images: List<String>): String {
        require(images.size == book.questions.size)
        val rows = book.questions.mapIndexed { i, q ->
            buildJsonObject {
                put("id", q.id); put("chapter", q.chapter); put("number", q.number)
                put("image", images[i])
                put("answer", q.answerLabel?.let(::JsonPrimitive) ?: JsonNull)
                put("flags", JsonArray(q.flags.map { JsonPrimitive(it) }))
            }
        }
        return buildJsonObject {
            put("format", 1); put("book", book.name); put("style", "text")
            put("expected_counts", buildJsonObject {
                book.expectedCounts.toSortedMap().forEach { (chapter, count) -> put(chapter.toString(), count) }
            })
            put("questions", JsonArray(rows))
        }.toString()
    }

    private fun decodeHtml(value: String): String = Regex("&(#x[0-9a-fA-F]+|#\\d+|amp|lt|gt|quot|apos|nbsp);").replace(value) { match ->
        val entity = match.groupValues[1]
        when {
            entity == "amp" -> "&"
            entity == "lt" -> "<"
            entity == "gt" -> ">"
            entity == "quot" -> "\""
            entity == "apos" -> "'"
            entity == "nbsp" -> " "
            entity.startsWith("#x", true) -> entity.substring(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: match.value
            entity.startsWith("#") -> entity.substring(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: match.value
            else -> match.value
        }
    }

    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.takeIf { it.isNotBlank() }
    private fun JsonObject.int(key: String): Int? = text(key)?.toIntOrNull()
}
