package com.mcqbooks.study.data.importer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject

internal object TextPackageImageRenderer {
    fun render(
        q: TextPackageQuestion, destination: File,
        pictures: List<File> = emptyList(), rightToLeft: Boolean = true,
    ) {
        val content = buildString {
            if (q.chapterTitle.isNotBlank()) append(q.chapterTitle.trim()).append("\n\n")
            append(q.number).append(". ").append(q.stem.trim())
            q.options.forEach { (letter, option) -> append("\n\n").append(letter).append(") ").append(option) }
            if (q.source.isNotBlank()) append("\n\n(").append(q.source.trim()).append(")")
        }
        val width = 1440
        val margin = 72
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 46f
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(content, 0, content.length, paint, width - margin * 2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setTextDirection(if (rightToLeft) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
            .setLineSpacing(12f, 1.12f)
            .setIncludePad(true)
            .build()
        require(layout.height + margin * 2 <= 16000) { "Question ${q.number} is too long to render as one page" }
        val inner = width - margin * 2
        val images = pictures.mapNotNull { BitmapFactory.decodeFile(it.path) }.map {
            val scale = minOf(1f, inner.toFloat() / it.width)
            Bitmap.createScaledBitmap(it, (it.width * scale).toInt(), (it.height * scale).toInt(), true)
        }
        val height = (layout.height + margin * 2 + images.sumOf { it.height + margin / 2 }).coerceIn(420, 16000)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.translate(margin.toFloat(), margin.toFloat())
            layout.draw(canvas)
            canvas.restore()
            var y = margin + layout.height + margin / 2f
            images.forEach { canvas.drawBitmap(it, margin.toFloat(), y, null); y += it.height + margin / 2f }
            destination.parentFile?.mkdirs()
            FileOutputStream(destination).use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not encode question ${q.number}" }
            }
        } finally { bitmap.recycle() }
    }
}

/** Draws the picture of an edited question. Exam questions keep the pictures listed in [sidecar]. */
internal fun renderQuestionPicture(q: TextPackageQuestion, bookDir: File, image: String, sidecar: JSONObject) {
    if (!image.startsWith("exam_stars/")) return TextPackageImageRenderer.render(q, File(bookDir, image))
    val list = sidecar.optJSONArray("pictures")
    val pictures = (0 until (list?.length() ?: 0)).map { File(bookDir, list!!.getString(it)) }
    // A missing picture would disappear from the new drawing, so the old one is kept.
    if (pictures.any { !it.isFile }) return
    val persian = (q.stem + q.options.joinToString { it.second }).any { it in '\u0600'..'\u06FF' }
    TextPackageImageRenderer.render(q, File(bookDir, image), pictures, persian)
}
