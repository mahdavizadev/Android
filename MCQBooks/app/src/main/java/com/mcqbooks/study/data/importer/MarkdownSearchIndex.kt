package com.mcqbooks.study.data.importer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

enum class SearchMatchKind { EXTRACTED, MISSING_SLOT, SOURCE_ONLY }

data class QuestionSearchResult(
    val bookId: Long,
    val bookName: String,
    val chapter: Int?,
    val chapterTitle: String,
    val questionNumber: Int?,
    val questionId: String?,
    val kind: SearchMatchKind,
    val lineNumber: Int,
    val excerpt: String,
)

/** Searches the original Markdown as well as the extractor's source-line manifest. */
internal object MarkdownSearchIndex {
    private data class SourceQuestion(
        val id: String,
        val chapter: Int,
        val title: String,
        val number: Int,
        val start: Int,
        val end: Int,
    )

    private data class MissingSlot(
        val chapter: Int,
        val title: String,
        val number: Int,
        val start: Int,
        val end: Int,
    )

    fun search(
        query: String,
        sourceText: String,
        manifestText: String,
        bookId: Long,
        bookName: String,
        limit: Int = 60,
    ): List<QuestionSearchResult> {
        val normalizedQuery = normalize(query)
        val tokens = normalizedQuery.split(Regex("\\s+")).filter { it.isNotBlank() }.distinct()
        if (tokens.isEmpty()) return emptyList()

        val manifest = runCatching { Json.parseToJsonElement(manifestText) as? JsonObject }.getOrNull()
            ?: return emptyList()
        val questions = (manifest["questions"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { item ->
            val row = item as? JsonObject ?: return@mapNotNull null
            val id = row.string("qid") ?: return@mapNotNull null
            val chapter = row.int("chapter_no") ?: return@mapNotNull null
            val number = row.int("number") ?: return@mapNotNull null
            val start = row.int("source_line_start") ?: return@mapNotNull null
            val end = row.int("source_line_end") ?: return@mapNotNull null
            SourceQuestion(id, chapter, row.string("chapter_title").orEmpty(), number, start, end)
        }
        val missing = (manifest["missing_questions"] as? JsonArray ?: JsonArray(emptyList())).mapNotNull { item ->
            val row = item as? JsonObject ?: return@mapNotNull null
            val chapter = row.int("chapter_no") ?: return@mapNotNull null
            val number = row.int("number") ?: return@mapNotNull null
            val start = row.int("source_line_start") ?: return@mapNotNull null
            val end = row.int("source_line_end") ?: return@mapNotNull null
            MissingSlot(chapter, row.string("chapter_title").orEmpty(), number, start, end)
        }

        val questionByLine = HashMap<Int, SourceQuestion>()
        questions.forEach { question ->
            for (line in question.start..question.end) questionByLine.putIfAbsent(line, question)
        }
        val missingByLine = HashMap<Int, MissingSlot>()
        missing.forEach { slot ->
            for (line in slot.start..slot.end) missingByLine.putIfAbsent(line, slot)
        }

        val lines = sourceText.removePrefix("\uFEFF").lines()
        val found = LinkedHashMap<String, QuestionSearchResult>()
        for (index in lines.indices) {
            val contextStart = (index - 2).coerceAtLeast(0)
            val contextEnd = (index + 2).coerceAtMost(lines.lastIndex)
            val excerpt = lines.subList(contextStart, contextEnd + 1).joinToString("\n").trim()
            val normalizedExcerpt = normalize(excerpt)
            if (!tokens.all { normalizedExcerpt.contains(it) }) continue

            var bestIndex = -1
            var bestScore = -1
            for (candidate in contextStart..contextEnd) {
                val candidateText = normalize(lines[candidate])
                val tokenCount = tokens.count { candidateText.contains(it) }
                if (tokenCount == 0) continue
                val candidateLine = candidate + 1
                val priority = when {
                    questionByLine.containsKey(candidateLine) -> 2
                    missingByLine.containsKey(candidateLine) -> 1
                    else -> 0
                }
                val score = tokenCount * 10 + priority
                if (score > bestScore) {
                    bestScore = score
                    bestIndex = candidate
                }
            }
            if (bestIndex != index) continue

            val lineNumber = bestIndex + 1
            val extracted = questionByLine[lineNumber]
            val gap = if (extracted == null) missingByLine[lineNumber] else null
            val result = when {
                extracted != null -> QuestionSearchResult(
                    bookId, bookName, extracted.chapter, extracted.title, extracted.number,
                    extracted.id, SearchMatchKind.EXTRACTED, lineNumber, excerpt,
                )
                gap != null -> QuestionSearchResult(
                    bookId, bookName, gap.chapter, gap.title, gap.number,
                    null, SearchMatchKind.MISSING_SLOT, lineNumber, excerpt,
                )
                else -> QuestionSearchResult(
                    bookId, bookName, null, "", null, null,
                    SearchMatchKind.SOURCE_ONLY, lineNumber, excerpt,
                )
            }
            val key = when (result.kind) {
                SearchMatchKind.EXTRACTED -> "q:${result.questionId}"
                SearchMatchKind.MISSING_SLOT -> "m:${result.chapter}:${result.questionNumber}"
                SearchMatchKind.SOURCE_ONLY -> "s:${(lineNumber - 1) / 5}"
            }
            if (key !in found) found[key] = result
            if (found.size >= limit) break
        }
        return found.values.toList()
    }

    private val SPACES = Regex("\\s+")

    internal fun normalize(value: String): String = buildString(value.length) {
        value.forEach { original ->
            val ch = when (original) {
                'ي' -> 'ی'
                'ك' -> 'ک'
                '۰' -> '0'; '۱' -> '1'; '۲' -> '2'; '۳' -> '3'; '۴' -> '4'
                '۵' -> '5'; '۶' -> '6'; '۷' -> '7'; '۸' -> '8'; '۹' -> '9'
                '٠' -> '0'; '١' -> '1'; '٢' -> '2'; '٣' -> '3'; '٤' -> '4'
                '٥' -> '5'; '٦' -> '6'; '٧' -> '7'; '٨' -> '8'; '٩' -> '9'
                else -> original
            }
            if (ch == '\u200c' || ch == '\u200e' || ch == '\u200f' || ch == '\u202a' || ch == '\u202c') return@forEach
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) return@forEach
            append(ch)
        }
    }.lowercase().replace(SPACES, " ").trim()

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? = string(key)?.toIntOrNull()

}
