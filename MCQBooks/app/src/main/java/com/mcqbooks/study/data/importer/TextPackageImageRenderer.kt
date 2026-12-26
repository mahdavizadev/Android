package com.mcqbooks.study.data.importer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import java.io.File
import java.io.FileOutputStream

internal object TextPackageImageRenderer {
    fun render(q: TextPackageQuestion, destination: File) {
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
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(12f, 1.12f)
            .setIncludePad(true)
            .build()
        val height = (layout.height + margin * 2).coerceAtLeast(420)
        require(height <= 16000) { "Question ${q.number} is too long to render as one page" }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.save()
            canvas.translate(margin.toFloat(), margin.toFloat())
            layout.draw(canvas)
            canvas.restore()
            destination.parentFile?.mkdirs()
            FileOutputStream(destination).use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) { "Could not encode question ${q.number}" }
            }
        } finally { bitmap.recycle() }
    }
}
