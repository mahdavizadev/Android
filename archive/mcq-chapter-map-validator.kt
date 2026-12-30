package com.mcqbooks.study.ui.library

import org.json.JSONObject

/** Client-side structural validation; the extractor repeats all checks against the actual PDF. */
internal object ChapterMapValidator {
    fun validate(raw: String): String? = try {
        val root = JSONObject(raw.trim())
        require(root.optInt("schema_version", -1) == 1) { "Unsupported schema_version; expected 1." }
        require(root.optInt("pdf_page_count", 0) > 0) { "pdf_page_count must be a positive integer." }
        require(root.optInt("total_questions", -1) >= 0) { "total_questions must be non-negative." }
        val chapters = root.optJSONArray("chapters")
            ?: error("The chapters array is missing.")
        require(chapters.length() > 0) { "Add at least one chapter." }
        val ranges = mutableListOf<Triple<Int, Int, Int>>()
        val numbers = mutableSetOf<Int>()
        var expected = 0
        for (i in 0 until chapters.length()) {
            val item = chapters.optJSONObject(i) ?: error("Chapter " + (i + 1) + " must be an object.")
            val number = item.optInt("chapter_number", -1)
            val name = item.optString("chapter_name").trim()
            val start = item.optInt("start_pdf_page", -1)
            val end = item.optInt("end_pdf_page", -1)
            val count = item.optInt("expected_question_count", -1)
            require(number > 0 && numbers.add(number)) { "Chapter numbers must be unique and positive." }
            require(name.isNotEmpty()) { "Chapter " + number + " needs a name." }
            require(start > 0 && end >= start) { "Chapter " + number + " has an invalid page range." }
            require(count >= 0) { "Chapter " + number + " has an invalid expected question count." }
            ranges += Triple(start, end, number)
            expected += count
        }
        require(numbers.sorted() == (1..numbers.size).toList()) { "Chapter numbers must be sequential from 1." }
        val sorted = ranges.sortedBy { it.first }
        for (i in 1 until sorted.size) {
            require(sorted[i].first > sorted[i - 1].second) { "Chapter page ranges overlap." }
        }
        require(expected == root.optInt("total_questions", -1)) {
            "Chapter expected counts must add up to total_questions (" + expected + ")."
        }
        null
    } catch (e: Exception) {
        e.message ?: "Invalid chapter map JSON."
    }
}
