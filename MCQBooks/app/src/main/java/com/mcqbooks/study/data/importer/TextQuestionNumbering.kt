package com.mcqbooks.study.data.importer

import com.mcqbooks.study.data.exam.isExamStar

data class TextQuestionNumber(val qid: String, val number: Int)

/**
 * Inserts a new stable qid at [number]. Only the unbroken run of numbers from there moves up, so a
 * missing number takes the new question and no other question changes.
 */
fun insertTextQuestionNumber(
    existing: List<TextQuestionNumber>, number: Int, newQid: String,
): List<TextQuestionNumber> {
    require(newQid.isNotBlank() && existing.none { it.qid == newQid }) { "Question id must be unique" }
    require(number >= 1) { "Question number must be positive" }
    val taken = existing.mapTo(HashSet()) { it.number }
    var free = number
    while (free in taken) free++
    return (existing.map { row -> if (row.number in number until free) row.copy(number = row.number + 1) else row } +
        TextQuestionNumber(newQid, number)).sortedWith(compareBy<TextQuestionNumber>({ it.number }, { it.qid }))
}

/** Removes [qid]; when requested, later display numbers close the gap. Other qids never change. */
fun deleteTextQuestionNumber(
    existing: List<TextQuestionNumber>, qid: String, renumberFollowing: Boolean,
): List<TextQuestionNumber> {
    val removed = existing.firstOrNull { it.qid == qid } ?: return existing
    return existing.filterNot { it.qid == qid }.map { row ->
        if (renumberFollowing && row.number > removed.number) row.copy(number = row.number - 1) else row
    }.sortedWith(compareBy<TextQuestionNumber>({ it.number }, { it.qid }))
}

/** The image-based crop warning has no meaning for generated text-question or exam cards. */
fun shouldShowCropWarning(imagePath: String?): Boolean =
    imagePath == null || !(imagePath.startsWith("images/text_") || imagePath.startsWith("exam_stars/"))

data class TextRow(val qid: String, val chapter: Int, val number: Int, val position: Int, val removed: Boolean)

private val REAL_NUMBERS = 1..999_999

/**
 * A text book keeps the numbers printed on its cards, missing numbers included. Only a question
 * without a number (for example one restored from a progress file) goes after the last of its chapter.
 */
fun missingTextNumbers(rows: List<TextRow>): Map<String, Int> {
    val last = HashMap<Int, Int>()
    rows.filter { !it.removed && it.number in REAL_NUMBERS }.forEach { last[it.chapter] = maxOf(last[it.chapter] ?: 0, it.number) }
    return rows.filter { !it.removed && it.number !in REAL_NUMBERS }.sortedBy { it.position }.associate {
        val next = (last[it.chapter] ?: 0) + 1
        last[it.chapter] = next
        it.qid to next
    }
}

/** [card] is the number written on the question's card, or null when there is no card text. */
data class CardRow(
    val qid: String, val chapter: Int, val number: Int, val sortKey: Long, val removed: Boolean,
    val manual: Boolean, val card: Int?,
)

private const val SORT_STEP = 100_000L

/**
 * Older versions closed the gaps in a text book's numbers, so they no longer matched the cards.
 * Returns the numbers to change.
 */
fun numbersFromCards(rows: List<CardRow>): Map<String, Int> {
    val fixed = HashMap<String, Int>()
    // Exam questions have no number of their own on the card.
    rows.forEach { row -> row.card?.takeIf { it > 0 && !isExamStar(row.qid) }?.let { fixed[row.qid] = it } }
    // Older recovered questions are only a picture. They belong after the question they were added after.
    rows.filter { it.qid.startsWith("r_") && it.card == null }.sortedBy { it.sortKey }.forEach { added ->
        // Importing the book again numbers its own questions 0, 1, 2... and leaves the added one's place.
        val importedAgain = added.sortKey >= SORT_STEP && rows.any { !it.manual && it.sortKey < SORT_STEP }
        val before = rows.filter { it.chapter == added.chapter && !it.removed }.let { chapter ->
            if (importedAgain) chapter.firstOrNull { !it.manual && it.sortKey == added.sortKey / SORT_STEP - 2 }
            else chapter.filter { it.sortKey < added.sortKey }.maxByOrNull { it.sortKey }
        }
        fixed[added.qid] = (before?.let { fixed[it.qid] ?: it.number } ?: 0) + 1
    }
    return rows.mapNotNull { row -> fixed[row.qid]?.takeIf { it != row.number }?.let { row.qid to it } }.toMap()
}
