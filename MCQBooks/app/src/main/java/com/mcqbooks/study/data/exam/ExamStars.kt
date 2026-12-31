package com.mcqbooks.study.data.exam

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.ORIGIN_MANUAL
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.db.StarEventEntity
import com.mcqbooks.study.data.importer.TextPackageQuestion
import com.mcqbooks.study.data.importer.renderQuestionPicture
import com.mcqbooks.study.data.repo.flagsFromJson
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Chapter of a book that holds the questions starred from exams. */
const val EXAM_CHAPTER = 999

/** Copies an exam question into a chosen book as a starred question. */
class ExamStars(private val db: AppDatabase, private val libraryDir: File, private val image: (String) -> File) {
    private fun rowId(q: Q) = "exam_" + q.id

    suspend fun books(): List<Pair<Long, String>> = db.bookDao().observeLibraryRows().first().map { it.id to it.name }

    suspend fun starredIn(q: Q): Set<Long> =
        books().map { it.first }.filter { db.questionDao().find(it, rowId(q))?.starred == true }.toSet()

    suspend fun set(bookId: Long, q: Q, star: Boolean) = withContext(Dispatchers.IO) {
        val dao = db.questionDao()
        val id = rowId(q)
        var row = dao.find(bookId, id)
        if (row == null) {
            if (!star) return@withContext
            val dirName = requireNotNull(db.bookDao().findById(bookId)) { "Book not found" }.dirName
            val folder = File(libraryDir, "$dirName/exam_stars").apply { mkdirs() }
            val name = q.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val options = q.options.joinToString("\n\n") { "${it.first}) ${it.second}" }
            render(q.stem + "\n\n" + options, q.stemImages, File(folder, "$name.png"))
            val explained = q.explanation.isNotBlank() || q.explanationImages.isNotEmpty()
            if (explained) render(q.explanation, q.explanationImages, File(folder, "${name}_answer.png"))
            writeSidecar(File(folder, "$name.json"), id, q.stem, q)
            val all = dao.allForBook(bookId)
            row = QuestionEntity(
                bookId = bookId, questionId = id, chapter = EXAM_CHAPTER,
                number = (all.filter { it.chapter == EXAM_CHAPTER }.maxOfOrNull { it.number } ?: 0) + 1,
                position = (all.maxOfOrNull { it.position } ?: 0) + 1,
                imagePath = "exam_stars/$name.png", answerLabel = q.correct?.toString(),
                answerImagePath = if (explained) "exam_stars/${name}_answer.png" else null,
                flagsJson = "[]", sortKey = 1_000_000_000_000L + System.currentTimeMillis() / 1000,
                origin = ORIGIN_MANUAL,
            )
            dao.upsert(listOf(row))
        }
        if (row.starred == star) return@withContext
        if (star) dao.addStarHit(bookId, id) else dao.setStarred(bookId, id, false)
        val round = db.studyRoundDao().latest(bookId)?.roundNumber ?: 1
        db.studyRoundDao().insertStarEvent(
            StarEventEntity(bookId = bookId, questionId = id, roundNumber = round, starred = star, changedAt = System.currentTimeMillis()),
        )
    }

    /** The question as text, so it can be edited. Its pictures are copied into the book. */
    private fun writeSidecar(sidecar: File, id: String, stem: String, q: Q) {
        val pictures = JSONArray()
        q.stemImages.forEachIndexed { i, path ->
            val from = image(path)
            if (!from.isFile) return@forEachIndexed
            val copy = File(sidecar.parentFile, "${sidecar.nameWithoutExtension}_p${i + 1}.${from.extension.ifEmpty { "png" }}")
            from.copyTo(copy, overwrite = true)
            pictures.put("exam_stars/${copy.name}")
        }
        sidecar.writeText(
            JSONObject().put("qid", id).put("number", 1).put("chapter_title", "From exams")
                .put("question", stem).put("source", q.id).put("pictures", pictures)
                .put("options", JSONArray().apply {
                    q.options.forEach { put(JSONObject().put("label", it.first.toString()).put("text", it.second)) }
                }).toString(),
        )
    }

    /**
     * Gives an exam question in a book its text again, from the exam bank: when it has no text file
     * (older versions, questions with pictures) or an earlier edit saved it without options.
     * In the second case the lost correct answer and the picture come back too.
     */
    internal suspend fun repair(row: QuestionEntity, bookDir: File, q: Q) {
        val path = row.imagePath?.takeIf { it.startsWith("exam_stars/") } ?: return
        val sidecar = File(bookDir, path.substringBeforeLast('.') + ".json")
        val old = sidecar.takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
        if (old != null && (old.optJSONArray("options")?.length() ?: 0) > 0) return
        sidecar.parentFile?.mkdirs()
        val stem = old?.optString("question")?.takeIf { it.isNotBlank() } ?: q.stem
        writeSidecar(sidecar, row.questionId, stem, q)
        if (old == null) return
        val answer = row.answerLabel ?: q.correct?.toString()
        val flags = flagsFromJson(row.flagsJson).filterNot { it == "options<4" || (answer != null && it == "answer_missing") }
        val fixed = row.copy(answerLabel = answer, flagsJson = JSONArray(flags).toString())
        renderQuestionPicture(
            TextPackageQuestion(row.questionId, row.chapter, row.number, "From exams", stem, q.id,
                q.options.map { it.first.toString() to it.second }, answer, flags),
            bookDir, path, JSONObject(sidecar.readText()),
        )
        db.questionDao().upsert(listOf(fixed))
    }

    private fun render(text: String, pictures: List<String>, to: File) {
        val width = 1440
        val margin = 72
        val inner = width - margin * 2
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 46f }
        val persian = text.any { it in '\u0600'..'\u06FF' }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, inner)
            .setTextDirection(if (persian) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setLineSpacing(12f, 1.12f).build()
        val bitmaps = pictures.mapNotNull { BitmapFactory.decodeFile(image(it).path) }.map {
            val scale = minOf(1f, inner.toFloat() / it.width)
            Bitmap.createScaledBitmap(it, (it.width * scale).toInt(), (it.height * scale).toInt(), true)
        }
        val height = margin * 2 + layout.height + bitmaps.sumOf { it.height + margin / 2 }
        val page = Bitmap.createBitmap(width, height.coerceIn(420, 16000), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(page)
        canvas.drawColor(Color.WHITE)
        canvas.translate(margin.toFloat(), margin.toFloat())
        layout.draw(canvas)
        var y = layout.height + margin / 2f
        bitmaps.forEach { canvas.drawBitmap(it, 0f, y, null); y += it.height + margin / 2f }
        to.outputStream().use { check(page.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not save picture" } }
        page.recycle()
    }
}
