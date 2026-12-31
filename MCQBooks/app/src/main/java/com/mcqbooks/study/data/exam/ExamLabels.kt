package com.mcqbooks.study.data.exam

/** Option letters of the books. Questions starred from exams keep their own numbers (1-4). */
val PERSIAN_LABELS = listOf("الف", "ب", "ج", "د")
private val LATIN_LABELS = listOf("A", "B", "C", "D")

/** True for a question copied from an exam. */
fun isExamStar(questionId: String) = questionId.startsWith("exam_")

/** The letters the editor shows for a question with these options and this saved answer. */
fun editorLabels(options: List<Pair<String, String>>, answerLabel: String?): List<String> {
    val own = options.map { it.first }
    if (own.any { it !in PERSIAN_LABELS }) return own
    val number = answerLabel?.substringBefore(')')?.trim()?.toIntOrNull()
    if (own.isEmpty() && number != null) return (1..maxOf(4, number)).map { it.toString() }
    return PERSIAN_LABELS
}

/** Which of [labels] the saved answer ("2", "ب) text", "B") means, or null. */
fun answerKey(answerLabel: String?, labels: List<String>): String? {
    val answer = answerLabel?.trim().orEmpty()
    if (answer.isEmpty()) return null
    labels.sortedByDescending { it.length }.firstOrNull { answer.startsWith(it) }?.let { return it }
    val letter = answer.substringBefore(')').trim()
    val index = listOf(PERSIAN_LABELS.indexOf(letter), LATIN_LABELS.indexOf(letter.uppercase()),
        (letter.toIntOrNull() ?: 0) - 1).firstOrNull { it >= 0 } ?: return null
    return labels.getOrNull(index)
}
