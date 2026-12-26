package com.mcqbooks.study.data.importer

import android.content.Context
import com.mcqbooks.study.data.db.AppDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonNull
import java.io.File

internal data class RecoveredQuestionDraft(
    val chapter: Int,
    val number: Int,
    val chapterTitle: String,
    val stem: String,
    val options: List<Pair<String, String>>,
    val answerLabel: String?,
    val source: String,
)

/** Parses only explicit source material; it never invents missing question content or an answer. */
internal class QuestionRecoveryService(context: Context, private val database: AppDatabase) {
    private val root = libraryDir(context.applicationContext)

    fun automatic(bookDir: String, chapter: Int, number: Int): RecoveredQuestionDraft {
        val folder = File(root, bookDir)
        val source = File(folder, "source.md")
        val manifest = File(folder, "import_manifest.json")
        require(source.isFile && manifest.isFile) { "Original Markdown source is not available for this book" }
        val manifestObject = Json.parseToJsonElement(manifest.readText(Charsets.UTF_8)) as? JsonObject
            ?: error("Import manifest is invalid")
        val missing = manifestObject["missing_questions"] as? JsonArray ?: JsonArray(emptyList())
        val slot = missing.mapNotNull { it as? JsonObject }.firstOrNull {
            it.int("chapter_no") == chapter && it.int("number") == number
        } ?: error("The manifest no longer contains missing question $number in chapter $chapter")
        val start = slot.int("source_line_start") ?: error("Missing source start line")
        val end = slot.int("source_line_end") ?: error("Missing source end line")
        val lines = source.readText(Charsets.UTF_8).removePrefix("\uFEFF").lines()
        require(start >= 1 && end >= start && start <= lines.size) { "The source line range is invalid" }
        val excerpt = lines.subList(start - 1, end.coerceAtMost(lines.size))
        return parseLines(excerpt, chapter, number, slot.string("chapter_title").orEmpty(), "Markdown lines $start-$end")
    }

    fun fromAiJson(json: String, chapter: Int, number: Int): RecoveredQuestionDraft {
        val obj = Json.parseToJsonElement(json.trim()) as? JsonObject ?: error("AI response must be one JSON object")
        val question = obj.string("question") ?: obj.string("stem") ?: error("JSON is missing question text")
        val optionsObject = obj["options"] as? JsonObject ?: error("JSON is missing an options object")
        val options = optionsObject.entries.mapNotNull { (key, value) ->
            val text = (value as? JsonPrimitive)?.content?.trim().orEmpty()
            if (text.isBlank()) null else key.uppercase() to text
        }.sortedBy { it.first }
        require(options.size >= 2) { "At least two non-empty options are required" }
        val answer = obj.string("answer")?.trim()?.uppercase()?.takeIf { it.isNotBlank() && it != "NULL" }
        return RecoveredQuestionDraft(
            chapter = chapter,
            number = number,
            chapterTitle = obj.string("chapter_title").orEmpty(),
            stem = question.trim(), options = options, answerLabel = answer,
            source = obj.string("source").orEmpty(),
        )
    }

    private fun parseLines(
        lines: List<String>, chapter: Int, number: Int, title: String, source: String,
    ): RecoveredQuestionDraft {
        val optionPattern = Regex("^\\s*(?:\\(?([A-Da-d])\\)?[.)、:–-]?|\\(?((?:الف|ب|ج|د))\\)?[).、:–-])\\s*(.+?)\\s*$")
        val answerPattern = Regex("(?i)(?:answer|correct\\s*answer|پاسخ|جواب)\\s*[:：=\\-]?\\s*([A-Da-d]|الف|ب|ج|د)")
        val stem = StringBuilder()
        val options = linkedMapOf<String, String>()
        var answer: String? = null
        val expandedLines = lines.flatMap { raw ->
            raw.replace(Regex("""(?i)<br\s*/?>|</t[dh]>|</tr>"""), "\n")
                .split('\n')
                .map { cell ->
                    cell.replace(Regex("<[^>]+>"), " ")
                        .replace("**", "")
                        .replace("__", "")
                        .replace("`", "")
                        .trim()
                }
        }
        expandedLines.forEach { raw ->
            val line = raw.trim().removePrefix("|").removeSuffix("|").trim()
                .replace(Regex("^[-*•]\\s+"), "")
            if (line.isBlank() || line.startsWith("#") || line.matches(Regex("[-|: ]+"))) return@forEach
            answerPattern.find(line)?.let { match ->
                answer = normalizeOption(match.groupValues[1])
                return@forEach
            }
            val match = optionPattern.matchEntire(line)
            if (match != null) {
                val key = normalizeOption(match.groupValues[1].ifBlank { match.groupValues[2] })
                options.putIfAbsent(key, match.groupValues[3].trim())
            } else if (options.isEmpty()) {
                val cleaned = line.replace(Regex("^\\s*(?:Q(?:uestion)?\\s*)?${number}[.)、:]\\s*", RegexOption.IGNORE_CASE), "")
                if (cleaned.isNotBlank()) {
                    if (stem.isNotEmpty()) stem.append(' ')
                    stem.append(cleaned)
                }
            }
        }
        require(stem.isNotBlank()) { "Could not identify the complete question stem in the source excerpt" }
        require(options.size >= 2) { "Could not identify at least two answer options in the source excerpt" }
        return RecoveredQuestionDraft(chapter, number, title, stem.toString(), options.entries.map { it.key to it.value }, answer, source)
    }

    private fun normalizeOption(value: String): String = when (value.trim().lowercase()) {
        "a", "الف" -> "A"
        "b", "ب" -> "B"
        "c", "ج" -> "C"
        "d", "د" -> "D"
        else -> value.trim().uppercase()
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()

    companion object {
        const val AI_PROMPT = """
You are transcribing one printed multiple-choice question from the attached photo. Preserve the wording exactly; do not solve, paraphrase, or invent missing text. Return ONLY one valid JSON object in this schema:
{
  "chapter_title": "chapter title if visible, otherwise empty",
  "question": "complete question stem",
  "options": {"A": "...", "B": "...", "C": "...", "D": "..."},
  "answer": null,
  "source": "optional source/reference printed with the question"
}
Include only options actually visible. Use null for answer unless the correct answer is explicitly marked in the photo. If any text is unreadable, use [unclear] rather than guessing. Do not include markdown fences or any text outside the JSON object.
"""
    }
}
