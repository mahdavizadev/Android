package com.mcqbooks.study.ui.library

import org.json.JSONObject

internal data class ChapterMapChapter(
    val number: Int,
    val name: String,
    val startPage: String,
    val endPage: String,
    val expectedCount: String,
)

internal data class ChapterMapPreview(
    val bookTitle: String,
    val pageCount: Int,
    val totalQuestions: Int,
    val chapters: List<ChapterMapChapter>,
)

/** Client-side review and validation; Python repeats all checks against the actual PDF. */
internal object ChapterMapValidator {
    fun preview(raw: String): ChapterMapPreview? {
        return try {
            val root = JSONObject(raw.trim())
            if (root.optInt("schema_version", -1) != 1) return null
            val chapters = root.optJSONArray("chapters") ?: return null
            if (chapters.length() == 0) return null
            val rows = (0 until chapters.length()).map { index ->
                val item = chapters.optJSONObject(index) ?: return null
                ChapterMapChapter(
                    number = item.optInt("chapter_number", index + 1),
                    name = item.optString("chapter_name", "Chapter ${index + 1}"),
                    startPage = item.opt("start_pdf_page")?.toString()?.takeUnless { it == "null" } ?: "",
                    endPage = item.opt("end_pdf_page")?.toString()?.takeUnless { it == "null" } ?: "",
                    expectedCount = item.opt("expected_question_count")?.toString()?.takeUnless { it == "null" } ?: "",
                )
            }
            ChapterMapPreview(
                bookTitle = root.optString("book_title", "Book"),
                pageCount = root.optInt("pdf_page_count", 0),
                totalQuestions = root.optInt("total_questions", 0),
                chapters = rows,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun updateChapter(raw: String, index: Int, field: String, value: String): String {
        val root = JSONObject(raw.trim())
        val chapters = root.getJSONArray("chapters")
        val chapter = chapters.getJSONObject(index)
        val numeric = field in setOf("start_pdf_page", "end_pdf_page", "expected_question_count")
        chapter.put(field, if (numeric) value.toIntOrNull() ?: value else value)
        return root.toString()
    }

    fun validate(raw: String): String? = try {
        val root = JSONObject(raw.trim())
        require(root.optInt("schema_version", -1) == 1) { "Unsupported schema_version; expected 1." }
        val pageCount = root.optInt("pdf_page_count", 0)
        require(pageCount > 0) { "pdf_page_count must be a positive integer." }
        val total = root.optInt("total_questions", -1)
        require(total >= 0) { "total_questions must be non-negative." }
        val chapters = root.optJSONArray("chapters") ?: error("The chapters array is missing.")
        require(chapters.length() > 0) { "Add at least one chapter." }
        val ranges = mutableListOf<Triple<Int, Int, Int>>()
        val numbers = mutableSetOf<Int>()
        var expected = 0
        for (i in 0 until chapters.length()) {
            val item = chapters.optJSONObject(i) ?: error("Chapter ${i + 1} must be an object.")
            val number = item.optInt("chapter_number", -1)
            val name = item.optString("chapter_name").trim()
            val start = item.optInt("start_pdf_page", -1)
            val end = item.optInt("end_pdf_page", -1)
            val count = item.optInt("expected_question_count", -1)
            require(number > 0 && numbers.add(number)) { "Chapter numbers must be unique and positive." }
            require(name.isNotEmpty()) { "Chapter $number needs a name." }
            require(start in 1..pageCount && end in start..pageCount) {
                "Chapter $number must have a valid page range between 1 and $pageCount."
            }
            require(count >= 0) { "Chapter $number has an invalid expected question count." }
            ranges += Triple(start, end, number)
            expected += count
        }
        require(numbers.sorted() == (1..numbers.size).toList()) { "Chapter numbers must be sequential from 1." }
        val sorted = ranges.sortedBy { it.first }
        for (i in 1 until sorted.size) {
            require(sorted[i].first > sorted[i - 1].second) { "Chapter page ranges overlap. Please correct the start/end pages." }
        }
        require(expected == total) { "Chapter expected counts add up to $expected, but total_questions is $total." }
        null
    } catch (e: Exception) {
        e.message ?: "Invalid chapter map JSON."
    }
}
