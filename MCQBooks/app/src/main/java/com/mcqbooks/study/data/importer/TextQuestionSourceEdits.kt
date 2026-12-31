package com.mcqbooks.study.data.importer

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun qidIndex(rows: JSONArray, qid: String): Int {
    for (index in 0 until rows.length()) if (rows.optJSONObject(index)?.optString("qid") == qid) return index
    return -1
}

/** Applies locally edited/added questions and deletion tombstones over a newly selected source file. */
fun applyLocalTextQuestionEdits(sourceText: String, editsText: String): String {
    val source = JSONObject(sourceText)
    val edits = JSONObject(editsText)
    var currentQuestions = source.optJSONArray("questions") ?: JSONArray()
    var currentAnswers = source.optJSONArray("answers") ?: JSONArray()
    val deleted = edits.optJSONArray("deleted") ?: JSONArray()
    for (index in 0 until deleted.length()) {
        val qid = deleted.optString(index)
        currentQuestions = removeQid(currentQuestions, qid)
        currentAnswers = removeQid(currentAnswers, qid)
    }
    val changed = edits.optJSONArray("edits") ?: JSONArray()
    for (index in 0 until changed.length()) {
        val edit = changed.optJSONObject(index) ?: continue
        val qid = edit.optString("qid").takeIf { it.isNotBlank() } ?: continue
        if (containsQid(deleted, qid)) continue
        val at = qidIndex(currentQuestions, qid)
        if (at >= 0) currentQuestions.put(at, JSONObject(edit.toString())) else currentQuestions.put(JSONObject(edit.toString()))
        val answer = edit.optString("answer")
        val answerAt = qidIndex(currentAnswers, qid)
        if (answer.isBlank()) {
            currentAnswers = removeQid(currentAnswers, qid)
        } else {
            val answerRecord = JSONObject().put("qid", qid).put("answer", answer)
                .put("answer_text", edit.optString("answer_text")).put("status", "manual")
            if (answerAt >= 0) currentAnswers.put(answerAt, answerRecord) else currentAnswers.put(answerRecord)
        }
    }
    source.put("questions", currentQuestions)
    source.put("answers", currentAnswers)
    return source.toString()
}

private fun containsQid(rows: JSONArray, qid: String): Boolean =
    (0 until rows.length()).any { rows.optString(it) == qid }

private fun removeQid(rows: JSONArray, qid: String): JSONArray = JSONArray().apply {
    for (index in 0 until rows.length()) {
        val item = rows.optJSONObject(index)
        if (item?.optString("qid") != qid) put(rows.get(index))
    }
}

/** Puts the phone's edits over a book that was read from a TXT file, which has no source JSON. */
internal fun withLocalEdits(book: TextPackageBook, editsText: String): TextPackageBook {
    val removed = JSONObject(editsText).optJSONArray("deleted") ?: JSONArray()
    // Fails when there is nothing but deletions: then there are no edited questions.
    val edited = runCatching {
        TextPackageParser.parseJson(applyLocalTextQuestionEdits("""{"questions":[]}""", editsText), book.name).questions
    }.getOrDefault(emptyList())
    val deleted = (0 until removed.length()).mapTo(HashSet()) { removed.optString(it) }
    return book.copy(questions = mergeEdited(book.questions, edited, deleted))
}

internal fun mergeEdited(
    questions: List<TextPackageQuestion>, edited: List<TextPackageQuestion>, deleted: Set<String>,
): List<TextPackageQuestion> {
    val changes = edited.associateBy { it.id }
    val ids = questions.mapTo(HashSet()) { it.id }
    return questions.filter { it.id !in deleted }.map { old ->
        val new = changes[old.id] ?: return@map old
        val answer = new.answerLabel ?: old.answerLabel
        new.copy(
            answerLabel = answer,
            // A TXT question never had options, so that is not a new problem.
            flags = new.flags.filterNot {
                (it == "answer_missing" && answer != null) || (it == "options<4" && old.options.isEmpty() && new.options.isEmpty())
            },
        )
    } + edited.filter { it.id !in ids }
}

/** Stores a durable local override so importing the original extractor JSON cannot undo edits. */
fun recordLocalTextQuestionEdit(directory: File, record: JSONObject, answer: String?, answerText: String?) {
    val file = File(directory, "local_question_edits.json")
    val root = if (file.isFile) runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrNull() ?: JSONObject() else JSONObject()
    val edits = root.optJSONArray("edits") ?: JSONArray()
    val qid = record.optString("qid")
    val at = qidIndex(edits, qid)
    val saved = JSONObject(record.toString()).put("answer", answer.orEmpty()).put("answer_text", answerText.orEmpty())
    if (at >= 0) edits.put(at, saved) else edits.put(saved)
    root.put("format", 1).put("edits", edits)
    root.put("deleted", removeString(root.optJSONArray("deleted") ?: JSONArray(), qid))
    file.writeText(root.toString(), Charsets.UTF_8)
}

fun recordDeletedTextQuestion(directory: File, qid: String) {
    val file = File(directory, "local_question_edits.json")
    val root = if (file.isFile) runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrNull() ?: JSONObject() else JSONObject()
    val deleted = root.optJSONArray("deleted") ?: JSONArray()
    if (!containsQid(deleted, qid)) deleted.put(qid)
    root.put("format", 1).put("deleted", deleted).put("edits", removeQid(root.optJSONArray("edits") ?: JSONArray(), qid))
    file.writeText(root.toString(), Charsets.UTF_8)
}

private fun removeString(rows: JSONArray, value: String): JSONArray = JSONArray().apply {
    for (index in 0 until rows.length()) if (rows.optString(index) != value) put(rows.optString(index))
}
