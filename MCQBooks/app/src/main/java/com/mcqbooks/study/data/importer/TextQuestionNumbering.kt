package com.mcqbooks.study.data.importer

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

/** The image-based crop warning has no meaning for generated text-question cards. */
fun shouldShowCropWarning(imagePath: String?): Boolean =
    imagePath?.startsWith("images/text_") != true
