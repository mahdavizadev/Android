package com.mcqbooks.study.data.progress

import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.exam.isExamStar
import java.io.File
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A question added on the phone (by hand, by search or from an exam), with its picture files. */
data class AddedQuestion(
    val id: String,
    val chapter: Int,
    val sortKey: Long,
    val answer: String?,
    val image: String,
    val answerImage: String?,
    val page: Int?,
    val box: String?,
    val flags: String,
    /** File contents in Base64, by path inside the book folder. */
    val files: Map<String, String>,
)

private fun sidecarOf(image: String) = image.substringBeforeLast('.') + ".json"

/** The pictures an exam question's text file lists. They are needed to draw it again. */
private fun picturesIn(sidecar: File): List<String> = runCatching {
    val root = Json.parseToJsonElement(sidecar.readText()) as JsonObject
    (root["pictures"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }
}.getOrDefault(emptyList())

/** Null when the picture is missing: there is nothing to save then. */
internal fun addedQuestionOf(row: QuestionEntity, bookDir: File): AddedQuestion? {
    val image = row.imagePath ?: return null
    if (!File(bookDir, image).isFile) return null
    val files = (listOfNotNull(image, sidecarOf(image), row.answerImagePath) + picturesIn(File(bookDir, sidecarOf(image))))
        .map { it to File(bookDir, it) }.filter { it.second.isFile }
        .associate { it.first to Base64.getEncoder().encodeToString(it.second.readBytes()) }
    return AddedQuestion(row.questionId, row.chapter, row.sortKey, row.answerLabel, image,
        row.answerImagePath, row.page, row.boxJson, row.flagsJson, files)
}

/** Writes [bytes] at [path] without replacing a different file. Returns the path used. */
private fun keepFile(bookDir: File, path: String, bytes: ByteArray): String {
    require(File(bookDir, path).canonicalPath.startsWith(bookDir.canonicalPath + File.separator)) { "bad path $path" }
    var used = path
    var copy = 1
    while (File(bookDir, used).let { it.exists() && !it.readBytes().contentEquals(bytes) }) {
        used = path.substringBeforeLast('.') + "~" + copy++ + "." + path.substringAfterLast('.')
    }
    File(bookDir, used).apply { parentFile?.mkdirs() }.writeBytes(bytes)
    return used
}

/**
 * The row to write for [saved], with its files put back. Null when this phone already has its own
 * version, which is never replaced. [existing] is the row with the same id, for example the automatic cut.
 */
internal fun restoredRow(bookId: Long, bookDir: File, saved: AddedQuestion, existing: QuestionEntity?): QuestionEntity? {
    if (existing?.origin == ORIGIN_MANUAL) return null
    fun bytes(path: String) = saved.files[path]?.let { runCatching { Base64.getDecoder().decode(it) }.getOrNull() }
    val image = keepFile(bookDir, saved.image, bytes(saved.image) ?: return null)
    bytes(sidecarOf(saved.image))?.let { File(bookDir, sidecarOf(image)).writeBytes(it) }
    val answerImage = saved.answerImage?.let { path -> bytes(path)?.let { keepFile(bookDir, path, it) } }
    saved.files.keys.filter { it != saved.image && it != sidecarOf(saved.image) && it != saved.answerImage }
        .forEach { path -> if (!File(bookDir, path).exists()) bytes(path)?.let { keepFile(bookDir, path, it) } }
    // Text books keep the number on the card. An exam question has none there.
    val card = if (isExamStar(saved.id)) null else bytes(sidecarOf(saved.image))?.let { text ->
        runCatching { ((Json.parseToJsonElement(text.decodeToString()) as JsonObject)["number"] as JsonPrimitive).content.toInt() }.getOrNull()
    }?.takeIf { it > 0 }
    val base = existing ?: QuestionEntity(
        bookId = bookId, questionId = saved.id, chapter = saved.chapter,
        // Without a number, renumbering puts it after the last one of its chapter.
        number = card ?: 1_000_000, position = 1_000_000,
        imagePath = image, answerLabel = saved.answer, answerImagePath = answerImage, flagsJson = saved.flags,
    )
    return base.copy(
        chapter = saved.chapter, sortKey = saved.sortKey, imagePath = image, answerLabel = saved.answer,
        answerImagePath = answerImage, page = saved.page, boxJson = saved.box, flagsJson = saved.flags,
        origin = ORIGIN_MANUAL,
    )
}

internal fun addedToJson(added: List<AddedQuestion>) = JsonArray(added.map { q ->
    buildJsonObject {
        put("id", q.id); put("chapter", q.chapter); put("sortKey", q.sortKey)
        q.answer?.let { put("answer", it) }
        put("image", q.image)
        q.answerImage?.let { put("answerImage", it) }
        q.page?.let { put("page", it) }
        q.box?.let { put("box", it) }
        put("flags", q.flags)
        put("files", JsonObject(q.files.mapValues { JsonPrimitive(it.value) }))
    }
})

internal fun parseAdded(json: JsonElement?): List<AddedQuestion> = (json as? JsonArray).orEmpty().mapNotNull { value ->
    val item = value as? JsonObject ?: return@mapNotNull null
    fun text(key: String) = (item[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    AddedQuestion(
        id = text("id") ?: return@mapNotNull null,
        chapter = text("chapter")?.toIntOrNull() ?: return@mapNotNull null,
        sortKey = text("sortKey")?.toLongOrNull() ?: 0L,
        answer = text("answer"),
        image = text("image") ?: return@mapNotNull null,
        answerImage = text("answerImage"),
        page = text("page")?.toIntOrNull(),
        box = text("box"),
        flags = text("flags") ?: "[]",
        files = (item["files"] as? JsonObject).orEmpty().mapValues { (it.value as? JsonPrimitive)?.content.orEmpty() },
    )
}
