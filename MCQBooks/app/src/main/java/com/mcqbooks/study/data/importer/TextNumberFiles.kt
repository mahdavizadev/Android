package com.mcqbooks.study.data.importer

import android.content.Context
import androidx.room.withTransaction
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.repo.flagsFromJson
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Writes new question numbers into the cards and files of a text book, so the cards show the same numbers. */
internal suspend fun writeTextNumbers(
    database: AppDatabase, bookId: Long, dir: File, chapter: Int, numbering: List<TextQuestionNumber>,
) {
    val source = File(dir, "questions_answers.json")
    val sourceRoot = if (source.isFile) JSONObject(source.readText(Charsets.UTF_8)) else JSONObject()
    val sourceRows = sourceRoot.optJSONArray("questions") ?: JSONArray()
    val bookFile = File(dir, "book.json")
    val bookRoot = if (bookFile.isFile) JSONObject(bookFile.readText(Charsets.UTF_8)) else JSONObject()
    val bookRows = bookRoot.optJSONArray("questions") ?: JSONArray()
    val localEditsFile = File(dir, "local_question_edits.json")
    val localEditsRoot = if (localEditsFile.isFile) JSONObject(localEditsFile.readText(Charsets.UTF_8)) else JSONObject()
    val localEdits = localEditsRoot.optJSONArray("edits") ?: JSONArray()
    for (numbered in numbering) {
        val row = database.questionDao().find(bookId, numbered.qid) ?: continue
        val image = row.imagePath ?: continue
        val sidecar = File(dir, image.removeSuffix(".png") + ".json")
        if (sidecar.isFile) {
            val json = JSONObject(sidecar.readText(Charsets.UTF_8)).put("number", numbered.number)
            sidecar.writeText(json.toString(), Charsets.UTF_8)
            val options = json.optJSONArray("options")?.let { array -> (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let { it.optString("label") to it.optString("text") }
            } }.orEmpty()
            renderQuestionPicture(
                TextPackageQuestion(numbered.qid, chapter, numbered.number, json.optString("chapter_title"),
                    json.optString("question"), json.optString("source"), options, row.answerLabel, flagsFromJson(row.flagsJson)),
                dir, image, json,
            )
        }

        for (index in 0 until sourceRows.length()) {
            val item = sourceRows.optJSONObject(index) ?: continue
            if (item.optString("qid") == numbered.qid) {
                if (item.optInt("number", numbered.number) != numbered.number) {
                    item.put("number", numbered.number)
                    val labels = listOf("الف", "ب", "ج", "د")
                    val answerLetter = labels.firstOrNull { row.answerLabel?.startsWith(it) == true }
                    val sidecarOptions = sidecarOptionsFor(dir, image)
                    val answerText = sidecarOptions.firstOrNull { it.first == answerLetter }?.second
                    val editRecord = JSONObject(item.toString()).put("answer", answerLetter.orEmpty()).put("answer_text", answerText.orEmpty())
                    val editIndex = (0 until localEdits.length()).firstOrNull { localEdits.optJSONObject(it)?.optString("qid") == numbered.qid }
                    if (editIndex == null) localEdits.put(editRecord) else localEdits.put(editIndex, editRecord)
                }
                break
            }
        }
        for (index in 0 until bookRows.length()) {
            val item = bookRows.optJSONObject(index) ?: continue
            if (item.optString("id") == numbered.qid) { item.put("number", numbered.number); break }
        }
        for (index in 0 until localEdits.length()) {
            val item = localEdits.optJSONObject(index) ?: continue
            if (item.optString("qid") == numbered.qid) { item.put("number", numbered.number); break }
        }
    }
    sourceRoot.put("questions", sourceRows)
    if (source.isFile) source.writeText(sourceRoot.toString(), Charsets.UTF_8)
    if (bookFile.isFile) { bookRoot.put("questions", bookRows); bookFile.writeText(bookRoot.toString(), Charsets.UTF_8) }
    if (localEditsFile.isFile || localEdits.length() > 0) {
        localEditsRoot.put("format", 1).put("edits", localEdits)
        if (!localEditsRoot.has("deleted")) localEditsRoot.put("deleted", JSONArray())
        localEditsFile.writeText(localEditsRoot.toString(), Charsets.UTF_8)
    }
}

private fun sidecarOptionsFor(dir: File, image: String): List<Pair<String, String>> {
    val file = File(dir, image.removeSuffix(".png") + ".json")
    val json = runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrNull() ?: return emptyList()
    val array = json.optJSONArray("options") ?: return emptyList()
    return (0 until array.length()).mapNotNull { index ->
        array.optJSONObject(index)?.let { it.optString("label") to it.optString("text") }
    }
}

private fun cardNumber(dir: File, image: String, questionId: String): Int? = runCatching {
    val json = JSONObject(File(dir, image.removeSuffix(".png") + ".json").readText(Charsets.UTF_8))
    json.optInt("number").takeIf { json.optString("qid") == questionId }
}.getOrNull()

/** Run once after the update: gives every text book back the numbers its cards show. */
internal suspend fun repairTextNumbers(context: Context, database: AppDatabase) {
    database.bookDao().all().filter { it.style == "text" }.forEach { book ->
        val dir = File(libraryDir(context), book.dirName)
        val dao = database.questionDao()
        val rows = dao.allForBook(book.id)
        val changes = numbersFromCards(rows.map { row ->
            CardRow(
                row.questionId, row.chapter, row.number, row.sortKey, row.removed, row.origin == ORIGIN_MANUAL,
                row.imagePath?.let { cardNumber(dir, it, row.questionId) },
            )
        })
        database.withTransaction {
            rows.forEach { row -> changes[row.questionId]?.let { dao.setNumbering(book.id, row.questionId, it, row.position) } }
        }
    }
}
