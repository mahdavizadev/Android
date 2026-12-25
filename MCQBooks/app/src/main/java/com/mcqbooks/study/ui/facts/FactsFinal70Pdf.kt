package com.mcqbooks.study.ui.facts

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.util.Base64
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.displayFinal70
import com.mcqbooks.study.data.facts.displayStars
import com.mcqbooks.study.data.facts.displayText
import com.mcqbooks.study.data.facts.final70PdfFacts
import com.mcqbooks.study.data.facts.final70PdfText
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min

internal data class FactsFinal70PdfSummary(
    val totalPages: Int,
    val pagesByBook: Map<String, Int>,
    val pagesByChapter: Map<String, Int>,
    val final70Pages: Int = totalPages,
    val tablePages: Int = 0,
) {
    val pagesRemaining: Int get() = 70 - final70Pages
}

internal class FactsFinal70PdfRenderer(private val textSizePt: Int = 11) {
    init { require(textSizePt in 10..12) }

    fun measure(facts: List<FactEntity>, hardIds: Set<String>): FactsFinal70PdfSummary {
        val (document, summary) = build(facts, hardIds)
        document.close()
        return summary
    }

    fun write(facts: List<FactEntity>, hardIds: Set<String>, output: OutputStream): FactsFinal70PdfSummary {
        val (document, summary) = build(facts, hardIds)
        try {
            document.writeTo(output)
            output.flush()
        } finally {
            document.close()
        }
        return summary
    }

    private fun build(facts: List<FactEntity>, hardIds: Set<String>): Pair<PdfDocument, FactsFinal70PdfSummary> {
        val document = PdfDocument()
        val cursor = PdfCursor(document, textSizePt)
        val chosen = final70PdfFacts(facts)

        chosen.groupBy { it.book }.forEach { (book, bookFacts) ->
            cursor.clearChapter()
            cursor.text(book, book, 16f, bold = true, gap = 7f)
            val chapters = bookFacts.groupBy { it.chapter }.entries.sortedWith(
                compareBy({ entry -> entry.value.minOfOrNull { it.page } ?: Int.MAX_VALUE }, { it.key })
            )
            chapters.forEach { (chapterNumber, chapterFacts) ->
                cursor.chapter(book, chapterNumber)
                val chapterTitle = chapterFacts.firstOrNull { it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty()
                val chapterHeading = if (chapterNumber == 0) "Facts" else
                    if (chapterTitle.isBlank()) "Chapter $chapterNumber" else "Chapter $chapterNumber: $chapterTitle"
                cursor.text(chapterHeading, book, 13f, bold = true, gap = 5f)
                val ordered = chapterFacts.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id }))
                val emittedTables = mutableSetOf<String>()
                var lastTopic: String? = null
                ordered.forEach { fact ->
                    val topicPageKey = "${fact.topic}\u0000${fact.page}"
                    if (lastTopic != topicPageKey) {
                        cursor.text(fact.topic, book, 11f, bold = true, gap = 1f)
                        cursor.text("p.${fact.page}", book, 9f, gap = 3f)
                        lastTopic = topicPageKey
                    }
                    if (fact.tableName.isBlank()) {
                        val stars = "★".repeat(fact.displayStars().coerceIn(1, 3))
                        val hard = if (fact.id in hardIds) "▲ " else ""
                        cursor.text("$hard$stars  ${clean(fact.displayText())}", book, textSizePt.toFloat(), gap = 5f)
                        drawImageIfPresent(cursor, fact, book)
                    } else {
                        val tableKey = fact.tableName.trim().lowercase()
                        if (emittedTables.add(tableKey)) {
                            val cells = ordered.filter { it.tableName.trim().equals(fact.tableName.trim(), true) }
                            cursor.table(fact.tableName, cells, hardIds, book, textSizePt.toFloat())
                            cells.forEach { drawImageIfPresent(cursor, it, book) }
                        }
                    }
                }
            }
        }
        cursor.finish()
        return document to FactsFinal70PdfSummary(cursor.pageCount, cursor.pagesByBook(), cursor.pagesByChapter())
    }

    private fun drawImageIfPresent(cursor: PdfCursor, fact: FactEntity, book: String) {
        val encoded = fact.image?.takeIf { it.isNotBlank() } ?: return
        val bytes = runCatching { Base64.decode(encoded.substringAfter("base64,", encoded), Base64.DEFAULT) }.getOrNull() ?: return
        val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() ?: return
        cursor.image(bitmap, book)
    }

    private fun clean(value: String): String = stripHiddenFactMarkup(value)

    private class PdfCursor(private val document: PdfDocument, private val bodySize: Int) {
        companion object {
            private const val PAGE_WIDTH = 595
            private const val PAGE_HEIGHT = 842
            private const val MARGIN = 30f
            private const val TOP = 30f
            private const val BOTTOM = 802f
            private const val CONTENT_WIDTH = PAGE_WIDTH - 60
        }

        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = TOP
        var pageCount: Int = 0
            private set
        private val bookPages = linkedMapOf<String, MutableSet<Int>>()
        private val chapterPages = linkedMapOf<String, MutableSet<Int>>()
        private var activeChapterKey: String? = null
        private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 9f
            textAlign = Paint.Align.CENTER
        }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.LTGRAY
            strokeWidth = 0.6f
            style = Paint.Style.STROKE
        }

        private fun startPage() {
            pageCount++
            page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageCount).create())
            canvas = page!!.canvas
            y = TOP
        }

        private fun finishPage() {
            val current = page ?: return
            canvas?.drawText(pageCount.toString(), PAGE_WIDTH / 2f, 828f, footerPaint)
            document.finishPage(current)
            page = null
            canvas = null
        }

        fun finish() { finishPage() }

        private fun ensurePage() {
            if (page == null) startPage()
        }

        fun clearChapter() { activeChapterKey = null }
        fun chapter(book: String, chapter: Int) { activeChapterKey = factsPdfChapterKey(book, chapter) }

        private fun markBook(book: String) {
            bookPages.getOrPut(book) { linkedSetOf() }.add(pageCount)
            activeChapterKey?.let { chapterPages.getOrPut(it) { linkedSetOf() }.add(pageCount) }
        }

        fun pagesByBook(): Map<String, Int> = bookPages.mapValues { it.value.size }
        fun pagesByChapter(): Map<String, Int> = chapterPages.mapValues { it.value.size }

        fun text(value: String, book: String, size: Float, bold: Boolean = false, gap: Float = 3f) {
            if (value.isBlank()) return
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = size
                typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val displayValue = factsPdfDisplayText(value)
            val layout = StaticLayout.Builder.obtain(displayValue, 0, displayValue.length, paint, CONTENT_WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(if (containsPersianArabic(displayValue)) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
                .setIncludePad(false)
                .setLineSpacing(0f, 1f)
                .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY)
                .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NORMAL)
                .build()

            var firstLine = 0
            while (firstLine < layout.lineCount) {
                ensurePage()
                if (y >= BOTTOM - 2f) { finishPage(); startPage() }
                val available = (BOTTOM - y).toInt().coerceAtLeast(1)
                var lastLine = firstLine
                while (lastLine < layout.lineCount) {
                    val height = layout.getLineBottom(lastLine) - layout.getLineTop(firstLine)
                    if (height > available && lastLine > firstLine) break
                    if (height > available) break
                    lastLine++
                }
                if (lastLine == firstLine) {
                    finishPage()
                    startPage()
                    continue
                }
                val usedHeight = layout.getLineBottom(lastLine - 1) - layout.getLineTop(firstLine)
                canvas!!.save()
                canvas!!.clipRect(MARGIN, y, PAGE_WIDTH - MARGIN, BOTTOM)
                canvas!!.translate(MARGIN, y - layout.getLineTop(firstLine).toFloat())
                layout.draw(canvas!!)
                canvas!!.restore()
                markBook(book)
                y += usedHeight
                firstLine = lastLine
                if (firstLine == layout.lineCount) y += gap
                else { finishPage(); startPage() }
            }
        }

        fun image(bitmap: android.graphics.Bitmap, book: String) {
            val scale = min(min(1f, CONTENT_WIDTH.toFloat() / bitmap.width.toFloat()), (BOTTOM - TOP) / bitmap.height.toFloat())
            val width = bitmap.width * scale
            val height = bitmap.height * scale
            if (height > BOTTOM - TOP) {
                bitmap.recycle()
                return
            }
            ensurePage()
            if (y + height > BOTTOM) { finishPage(); startPage() }
            val dst = RectF(MARGIN, y, MARGIN + width, y + height)
            canvas!!.drawBitmap(bitmap, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            markBook(book)
            y += height + 5f
            bitmap.recycle()
        }

        fun table(title: String, source: List<FactEntity>, hardIds: Set<String>, book: String, size: Float) {
            val cells = source.filter { !it.deleted && it.displayFinal70() }
            if (cells.isEmpty()) return
            text(title, book, size + 1f, bold = true, gap = 3f)
            val columns = cells.sortedBy { it.sortOrder }.map { it.colName }.distinct()
            val rows = cells.map { it.rowName }.distinct()
            val rowWidth = min(105f, CONTENT_WIDTH * 0.25f)
            val dataWidth = (CONTENT_WIDTH - rowWidth) / max(1, columns.size)
            val widths = listOf(rowWidth) + columns.map { dataWidth }
            val headerLayouts = listOf("Row") + columns
            val header = headerLayouts.mapIndexed { index, label -> makeCellLayout(label, widths[index], size - 1f, true) }
            drawTableRow(header, widths, book, size + 3f)
            rows.forEach { rowName ->
                val rowCells = cells.filter { it.rowName == rowName }.associateBy { it.colName }
                val values = listOf(rowName) + columns.map { col ->
                    rowCells[col]?.let { cell ->
                        (if (cell.id in hardIds) "▲ " else "") + final70PdfText(cell.displayText())
                    }.orEmpty()
                }
                val layouts = values.mapIndexed { index, value -> makeCellLayout(value, widths[index], size, index == 0) }
                drawTableRow(layouts, widths, book, size + 3f)
            }
            y += 4f
        }

        private fun makeCellLayout(value: String, width: Float, size: Float, bold: Boolean): StaticLayout {
            val displayValue = factsPdfDisplayText(value)
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = size.coerceAtLeast(8f)
                typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
            return StaticLayout.Builder.obtain(displayValue, 0, displayValue.length, paint, width.toInt().coerceAtLeast(20))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(if (containsPersianArabic(displayValue)) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .setIncludePad(false)
                .setLineSpacing(0f, 1f)
                .build()
        }

        private fun drawTableRow(layouts: List<StaticLayout>, widths: List<Float>, book: String, minHeight: Float) {
            val rowHeight = max(minHeight, layouts.maxOfOrNull { it.height.toFloat() } ?: minHeight) + 8f
            ensurePage()
            if (y + rowHeight > BOTTOM) { finishPage(); startPage() }
            var x = MARGIN
            layouts.forEachIndexed { index, layout ->
                val width = widths[index]
                canvas!!.drawRect(x, y, x + width, y + rowHeight, linePaint)
                canvas!!.save()
                canvas!!.clipRect(x + 3f, y + 3f, x + width - 3f, y + rowHeight - 3f)
                canvas!!.translate(x + 4f, y + 4f)
                layout.draw(canvas!!)
                canvas!!.restore()
                x += width
            }
            markBook(book)
            y += rowHeight
        }
    }
}

internal fun factsPdfChapterKey(book: String, chapter: Int): String = book + "\u0000" + chapter


/** Presentation-only arrow correction for Persian PDF text; stored fact text is never changed. */
internal fun factsPdfDisplayText(value: String): String {
    val rtl = containsPersianArabic(value)
    val arrowsCorrected = if (rtl) value.replace("→", "←").replace("⇒", "⇐") else value
    return readerBidiText(arrowsCorrected, rtl)
}
