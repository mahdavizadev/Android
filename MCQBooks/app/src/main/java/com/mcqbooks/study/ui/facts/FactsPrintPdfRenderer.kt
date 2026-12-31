package com.mcqbooks.study.ui.facts

import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.Base64
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.displayFinal70
import com.mcqbooks.study.data.facts.displayStars
import com.mcqbooks.study.data.facts.displayText
import com.mcqbooks.study.data.facts.final70PdfFacts
import com.mcqbooks.study.data.facts.final70PdfTableCells
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import java.util.Locale
import com.mcqbooks.study.data.plan.bookNameOrder

internal enum class FactsPrintSelection { FINAL_70, TABLES, BOTH }

/** A starred question chosen for the end of the PDF. */
internal class StarredPrint(val book: String, val title: String, val image: java.io.File?, val answer: String?, val answerImage: java.io.File?)

internal class FactsPrintPdfRenderer(
    private val textSizePt: Int = 8,
    private val selection: FactsPrintSelection = FactsPrintSelection.FINAL_70,
    private val imageLoader: (String) -> String? = { null },
    private val joinBooks: Boolean = false,
    private val face: Typeface? = null,
    /** Throws when a newer page count replaces this one. */
    private val checkCancelled: () -> Unit = {},
    private val starred: List<StarredPrint> = emptyList(),
    /** Move the #alg lines to their own section at the very end, in book order. */
    private val algorithmsAtEnd: Boolean = false,
) {
    init { require(textSizePt in 7..11) }

    fun measure(facts: List<FactEntity>, hardIds: Set<String>): FactsFinal70PdfSummary {
        val (doc, summary) = build(facts, hardIds)
        doc.close()
        return summary
    }

    fun write(facts: List<FactEntity>, hardIds: Set<String>, output: OutputStream): FactsFinal70PdfSummary {
        val (doc, summary) = build(facts, hardIds)
        try { if (summary.totalPages > 0) doc.writeTo(output); output.flush() } finally { doc.close() }
        return summary
    }

    private fun build(facts: List<FactEntity>, hardIds: Set<String>): Pair<PdfDocument, FactsFinal70PdfSummary> {
        val doc = PdfDocument()
        val cursor = Cursor(doc, textSizePt, face, checkCancelled)
        try {
            return doc to draw(cursor, facts, hardIds)
        } catch (error: Throwable) {
            cursor.finish()
            doc.close()
            throw error
        }
    }

    private fun draw(cursor: Cursor, facts: List<FactEntity>, hardIds: Set<String>): FactsFinal70PdfSummary {
        val lines = final70PdfFacts(facts)
        val cells = final70PdfTableCells(facts)

        val (algorithms, others) =
            if (algorithmsAtEnd) splitAlgorithms(lines) else emptyList<FactEntity>() to lines
        if (selection != FactsPrintSelection.TABLES) drawLines(cursor, others.groupBy { it.book }, hardIds)

        val finalPages = cursor.pageCount
        val finalBookPages = cursor.bookPages()
        val finalChapterPages = cursor.chapterPages()
        if (selection != FactsPrintSelection.FINAL_70 && cells.isNotEmpty()) {
            cursor.belowColumns()
            val chosen = cells.filter { !it.deleted && it.displayFinal70() }
            if (joinBooks) {
                cursor.clearChapter()
                cursor.tableText("All books", "All books", 15f, true, 6f)
                chosen.groupBy { it.tableName.trim().lowercase(Locale.ROOT) }.toSortedMap().forEach { (_, tableCells) ->
                    val name = tableCells.firstOrNull()?.tableName?.trim().orEmpty()
                    val printableRows = tableCells.map { fact ->
                        fact.copy(rowName = "${fact.book} · p.${fact.page} · ${fact.rowName}")
                    }
                    cursor.table(name, printableRows, hardIds, "All books")
                    tableCells.forEach { drawImage(cursor, it, "All books", true) }
                }
            } else {
                chosen.groupBy { it.book }.toSortedMap().forEach { (book, bookCells) ->
                    cursor.clearChapter()
                    cursor.tableText(embeddedBidiText(book), book, 15f, true, 6f)
                    bookCells.groupBy { it.tableName.trim().lowercase(Locale.ROOT) }.toSortedMap().forEach { (_, tableCells) ->
                        val name = tableCells.firstOrNull()?.tableName?.trim().orEmpty()
                        cursor.table(name, tableCells, hardIds, book)
                        tableCells.forEach { drawImage(cursor, it, book, true) }
                    }
                }
            }
        }
        val tableEnd = cursor.pageCount
        if (starred.isNotEmpty()) drawStarred(cursor)
        val starredEnd = cursor.pageCount
        var bookPages = finalBookPages
        var chapterPages = finalChapterPages
        if (selection != FactsPrintSelection.TABLES && algorithms.isNotEmpty()) {
            cursor.clearChapter()
            cursor.columnsHere()
            cursor.columnText("Algorithms", algorithms.first().book, textSizePt + 3f, true, 3f)
            cursor.startExtraCount()
            drawLines(cursor, algorithms.groupBy { it.book }.toSortedMap(bookNameOrder), hardIds)
            bookPages = cursor.addExtraBookPages(finalBookPages)
            chapterPages = cursor.addExtraChapterPages(finalChapterPages)
        }
        cursor.finish()
        val tablePages = (tableEnd - finalPages).coerceAtLeast(0)
        val linePages = if (selection == FactsPrintSelection.TABLES) 0 else finalPages + (cursor.pageCount - starredEnd)
        return FactsFinal70PdfSummary(cursor.pageCount, bookPages, chapterPages, linePages, tablePages, cursor.bookPages(), starredEnd - tableEnd)
    }

    private fun drawLines(cursor: Cursor, books: Map<String, List<FactEntity>>, hardIds: Set<String>) {
        books.forEach { (book, bookFacts) ->
            cursor.clearChapter()
            cursor.columnText(embeddedBidiText(book), book, textSizePt + 3f, true, 3f)
            val chapters = bookFacts.groupBy { it.chapter }.entries.sortedWith(
                compareBy({ e -> e.value.minOfOrNull { it.page } ?: Int.MAX_VALUE }, { it.key })
            )
            chapters.forEach { (chapter, chapterFacts) ->
                cursor.chapter(book, chapter)
                val title = chapterFacts.firstOrNull { it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty()
                cursor.columnText(embeddedBidiText(if (chapter == 0) "Facts" else if (title.isBlank()) "Chapter $chapter" else "Chapter $chapter: $title"), book, textSizePt + 1f, true, 2f, band = true)
                var topic: String? = null
                var number = 1
                chapterFacts.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id })).forEach { fact ->
                    checkCancelled()
                    if (topic != fact.topic) {
                        cursor.topicHeading(fact.topic, fact.page, book, textSizePt - .5f, 1f)
                        topic = fact.topic
                    }
                    val prefix = (if (fact.id in hardIds) "▲ " else "") + "★".repeat(fact.displayStars().coerceIn(1, 3)) + "  "
                    cursor.fact(number++, prefix + fact.displayText(), book)
                    drawImage(cursor, fact, book, false)
                }
            }
        }
    }

    /** Questions in two columns, then all the answers from a new page, so they do not give it away. */
    private fun drawStarred(cursor: Cursor) {
        cursor.clearChapter()
        cursor.columnsHere()
        cursor.columnText("Starred questions", starred.first().book, textSizePt + 3f, true, 3f)
        starred.forEachIndexed { i, q ->
            checkCancelled()
            q.image?.let { picture(it) }?.let { cursor.question("${i + 1}. ${q.title}", it, q.book) }
        }
        cursor.startNewPage()
        cursor.columnText("Answers", starred.first().book, textSizePt + 3f, true, 3f)
        starred.forEachIndexed { i, q ->
            val pictured = if (q.answer == null) q.answerImage?.let { picture(it) } else null
            if (pictured != null) cursor.question("${i + 1}.", pictured, q.book)
            else cursor.columnText("${i + 1}. ${q.answer ?: "no answer saved"}", q.book, textSizePt.toFloat(), false, 1f)
        }
    }

    /** Read at about the size it prints, to keep the file small. */
    private fun picture(file: java.io.File): android.graphics.Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = max(1, size.outWidth / 700) })
    }

    private fun drawImage(cursor: Cursor, fact: FactEntity, book: String, table: Boolean) {
        val encoded = (fact.image ?: imageLoader(fact.id))?.takeIf { it.isNotBlank() } ?: return
        val bytes = runCatching { Base64.decode(encoded.substringAfter("base64,", encoded), Base64.DEFAULT) }.getOrNull() ?: return
        val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull() ?: return
        cursor.image(bitmap, book, table)
    }

    private class Cursor(
        private val doc: PdfDocument,
        private val bodySize: Int,
        private val face: Typeface?,
        private val checkCancelled: () -> Unit,
    ) {
        companion object {
            const val W = 595
            const val H = 842
            const val M = 12f
            const val TOP = 12f
            const val BOTTOM = 828f
            const val FULL = W - 2 * M
            const val GAP = 10f
            const val COL = (FULL - GAP) / 2f
            /** Room at the side of a column for the line number. */
            const val GUTTER = 13f
        }
        private var page: PdfDocument.Page? = null
        private var canvas: Canvas? = null
        private var y = TOP
        private var column = 0 // 0 = right column, 1 = left column
        private var pageTop = TOP
        private var columnsBottom = 0f
        private var lastBook = ""
        var pageCount = 0
            private set
        private val books = linkedMapOf<String, MutableSet<Int>>()
        private val chapters = linkedMapOf<String, MutableSet<Int>>()
        private var activeChapter: String? = null
        private val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.LTGRAY; strokeWidth = .55f }
        private val footer = pdfTextPaint(face, false).apply { color = Color.DKGRAY; textSize = 7f; textAlign = Paint.Align.CENTER }

        private fun start() {
            pageCount++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageCount).create())
            canvas = page!!.canvas
            y = TOP
            column = 0
            columnsBottom = 0f
            if (pageCount == 1) drawKey()
            pageTop = y
        }
        /** The meaning of every mark, once, at the top of the first page. */
        private fun drawKey() {
            val key = layout(
                "★ ★★ ★★★ importance (three is highest)  ·  ▲ marked Hard  ·  #2 two exam questions need the line  ·  Bold: key word\n" +
                    "#alg algorithm  ·  #gl guideline  ·  #tbl table  ·  #up update  ·  p. page in the book  ·  small side number: line in the chapter",
                FULL - 8f, 6.5f, false, false,
            )
            val box = Paint().apply { color = Color.rgb(238, 238, 238) }
            canvas!!.drawRect(M, y, W - M, y + key.height + 5f, box)
            canvas!!.save()
            canvas!!.translate(M + 4f, y + 2.5f)
            key.draw(canvas!!)
            canvas!!.restore()
            y += key.height + 9f
        }
        private fun used() { columnsBottom = max(columnsBottom, y) }
        /** Starts a two-column block below whatever is on the page. */
        fun columnsHere() { belowColumns(); pageTop = y }
        /** A title and its picture, kept in one column. */
        fun question(title: String, bitmap: android.graphics.Bitmap, book: String) {
            ensure()
            val size = bodySize - .5f
            val titleHeight = layout(styled(title), COL - GUTTER, size, true, containsPersianArabic(title), alignRight = true).height
            val height = bitmap.height * min(1f, COL / bitmap.width.toFloat())
            if (y + titleHeight + 2f + height > BOTTOM) switchColumn()
            columnText(title, book, size, true, 1f)
            image(bitmap, book, false)
        }
        private fun rule() {
            if (columnsBottom > pageTop) canvas?.drawLine(W / 2f, pageTop, W / 2f, columnsBottom, divider)
            columnsBottom = 0f
        }
        /** Full-width content starts under both columns of the current page. */
        fun belowColumns() {
            if (page == null) { start(); return }
            column = 0
            if (columnsBottom > 0f) y = columnsBottom + 6f
            rule()
            if (y > BOTTOM - 80f) startNewPage()
        }
        private fun end() {
            val p = page ?: return
            rule()
            val label = if (lastBook.isBlank() || lastBook == "All books") "$pageCount" else "$lastBook · $pageCount"
            canvas?.drawText(label, W / 2f, 837f, footer)
            doc.finishPage(p)
            page = null
            canvas = null
        }
        fun finish() = end()
        fun startNewPage() { if (page != null) end(); start() }
        private fun ensure() { if (page == null) start() }
        private fun x(): Float = if (column == 0) M + COL + GAP else M
        private fun switchColumn() {
            if (column == 0) { column = 1; y = pageTop } else { end(); start() }
        }
        private fun mark(book: String) {
            lastBook = book
            books.getOrPut(book) { linkedSetOf() }.add(pageCount)
            activeChapter?.let { chapters.getOrPut(it) { linkedSetOf() }.add(pageCount) }
            if (countExtra) {
                extraBooks.getOrPut(book) { linkedSetOf() }.add(pageCount)
                activeChapter?.let { extraChapters.getOrPut(it) { linkedSetOf() }.add(pageCount) }
            }
        }
        private var countExtra = false
        private val extraBooks = linkedMapOf<String, MutableSet<Int>>()
        private val extraChapters = linkedMapOf<String, MutableSet<Int>>()
        fun startExtraCount() { countExtra = true }
        fun addExtraBookPages(base: Map<String, Int>) = added(base, extraBooks)
        fun addExtraChapterPages(base: Map<String, Int>) = added(base, extraChapters)
        private fun added(base: Map<String, Int>, extra: Map<String, Set<Int>>) =
            (base.keys + extra.keys).associateWith { (base[it] ?: 0) + (extra[it]?.size ?: 0) }
        fun bookPages() = books.mapValues { it.value.size }
        fun chapterPages() = chapters.mapValues { it.value.size }
        fun clearChapter() { activeChapter = null }
        fun chapter(book: String, chapter: Int) { activeChapter = factsPdfChapterKey(book, chapter) }

        private fun styled(raw: String): CharSequence {
            val rtl = containsPersianArabic(raw)
            // Arrow reversal is display-only; stored fact text is never modified.
            val display = pdfDisplayText(raw)
            val cleaned = stripHiddenFactMarkup(display)
            val out = SpannableStringBuilder()
            var from = 0
            while (from < display.length) {
                val start = display.indexOf("{{", from)
                if (start < 0) { out.append(readerBidiText(display.substring(from), rtl)); break }
                out.append(readerBidiText(display.substring(from, start), rtl))
                val close = display.indexOf("}}", start + 2)
                if (close < 0) { out.append(readerBidiText(display.substring(start + 2), rtl)); break }
                val answer = readerBidiText(display.substring(start + 2, close), rtl)
                val at = out.length
                out.append(answer)
                if (answer.isNotEmpty()) out.setSpan(StyleSpan(Typeface.BOLD), at, out.length, 0)
                from = close + 2
            }
            return if (out.toString().trim() == cleaned) out else SpannableStringBuilder(readerBidiText(cleaned, rtl))
        }

        private fun layout(
            value: CharSequence,
            width: Float,
            size: Float,
            bold: Boolean,
            rtl: Boolean,
            alignRight: Boolean = false,
        ): StaticLayout = buildPdfParagraphLayout(value, width, size, bold, rtl, alignRight, face, tight = true)

        private fun draw(
            value: CharSequence,
            left: Float,
            top: Float,
            width: Float,
            size: Float,
            bold: Boolean = false,
            alignRight: Boolean = false,
        ): Int {
            val rtl = containsPersianArabic(value.toString())
            val l = layout(value, width, size, bold, rtl, alignRight)
            canvas!!.save()
            canvas!!.clipRect(left, top, left + width, BOTTOM)
            canvas!!.translate(left, top)
            l.draw(canvas!!)
            canvas!!.restore()
            return l.height
        }

        fun columnText(value: String, book: String, size: Float, bold: Boolean = false, gap: Float = 3f, band: Boolean = false) {
            ensure()
            val width = COL - GUTTER
            val h = layout(styled(value), width, size, bold, containsPersianArabic(value), alignRight = true).height.toFloat()
            if (y + h + gap > BOTTOM) switchColumn()
            if (band) canvas!!.drawRect(x(), y, x() + COL, y + h, Paint().apply { color = Color.rgb(228, 228, 228) })
            draw(styled(value), x(), y, width, size, bold, alignRight = true)
            mark(book)
            y += h + gap
            used()
        }

        /** Draw topic title on the right and its page label separately on the left. */
        fun topicHeading(title: String, pageNumber: Int, book: String, size: Float, gap: Float) {
            ensure()
            val pageLabel = "p.$pageNumber"
            val pagePaint = pdfTextPaint(face, true).apply {
                color = Color.BLACK
                textSize = size
            }
            val pageWidth = pagePaint.measureText(pageLabel) + 8f
            val titleWidth = COL - GUTTER - pageWidth
            val titleLayout = layout(styled(title), titleWidth, size, true, containsPersianArabic(title), alignRight = true)
            val pageLayout = layout(pageLabel, pageWidth, size, false, false).also { it.paint.color = Color.GRAY }
            val height = max(titleLayout.height, pageLayout.height).toFloat()
            if (y + height + gap > BOTTOM) switchColumn()
            val left = x()
            canvas!!.save()
            canvas!!.clipRect(left + pageWidth, y, left + COL - GUTTER, BOTTOM)
            canvas!!.translate(left + pageWidth, y)
            titleLayout.draw(canvas!!)
            canvas!!.restore()
            canvas!!.save()
            canvas!!.clipRect(left, y, left + pageWidth, BOTTOM)
            canvas!!.translate(left, y)
            pageLayout.draw(canvas!!)
            canvas!!.restore()
            mark(book)
            y += height + gap
            used()
        }

        fun fact(number: Int, raw: String, book: String) {
            ensure()
            val textWidth = COL - GUTTER
            // Stars are smaller and grey so the text stands out.
            val content = SpannableStringBuilder(styled(raw))
            val from = content.indexOf('★')
            if (from >= 0) {
                var to = from
                while (to < content.length && content[to] == '★') to++
                content.setSpan(ForegroundColorSpan(Color.GRAY), from, to, 0)
                content.setSpan(RelativeSizeSpan(.8f), from, to, 0)
            }
            val rtl = containsPersianArabic(raw)
            val l = layout(content, textWidth, bodySize.toFloat(), false, rtl)
            if (y + l.height + 2f > BOTTOM) switchColumn()
            val colX = x()
            draw(content, colX, y, textWidth, bodySize.toFloat())
            val numberPaint = pdfTextPaint(face, false).apply {
                color = Color.DKGRAY; textSize = 6.5f; textAlign = Paint.Align.RIGHT
            }
            canvas!!.drawText(number.toString(), colX + COL - 1f, y + bodySize, numberPaint)
            y += l.height + 2f
            canvas!!.drawLine(colX, y - 1f, colX + COL - 1f, y - 1f, divider)
            mark(book)
            used()
        }

        fun image(bitmap: android.graphics.Bitmap, book: String, table: Boolean) {
            ensure()
            val maxWidth = if (table) FULL else COL
            val scale = min(min(1f, maxWidth / bitmap.width.toFloat()), (BOTTOM - TOP) / bitmap.height.toFloat())
            val w = bitmap.width * scale
            val h = bitmap.height * scale
            if (y + h > BOTTOM) { if (table) startNewPage() else switchColumn() }
            val left = if (table) M else x()
            canvas!!.drawBitmap(bitmap, null, RectF(left, y, left + w, y + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            y += h + 2f
            mark(book)
            if (!table) used()
            bitmap.recycle()
        }

        fun tableText(value: String, book: String, size: Float, bold: Boolean, gap: Float) {
            ensure()
            if (column != 0) startNewPage()
            val h = draw(styled(value), M, y, FULL, size, bold, alignRight = true)
            y += h + gap
            mark(book)
        }

        fun table(title: String, source: List<FactEntity>, hardIds: Set<String>, book: String) {
            if (source.isEmpty()) return
            if (page == null || column != 0) { if (page != null) startNewPage() else ensure() }
            fun norm(value: String) = value.trim().lowercase(Locale.ROOT)
            val columns = source.sortedBy { it.sortOrder }.distinctBy { norm(it.colName) }.map { it.colName.trim() }
            val rows = source.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id })).distinctBy { norm(it.rowName) }.map { it.rowName.trim() }
            val rowWidth = min(112f, FULL * .22f)
            val widths = listOf(rowWidth - 20f, 20f) + List(columns.size) { (FULL - rowWidth) / max(1, columns.size) }
            val titleH = layout(styled(title), FULL, bodySize + 1f, true, containsPersianArabic(title), alignRight = true).height
            val firstRowH = rows.firstOrNull()?.let { row ->
                val rowCells = source.filter { norm(it.rowName) == norm(row) }.associateBy { norm(it.colName) }
                (listOf(row, "1") + columns.map { rowCells[norm(it)]?.displayText().orEmpty() }).mapIndexed { i, v ->
                    layout(styled(v), widths[i] - 6f, bodySize.toFloat(), i == 0, containsPersianArabic(v)).height
                }.maxOrNull() ?: 16
            } ?: 16
            if (y + titleH + bodySize + 14 + firstRowH + 10 > BOTTOM) startNewPage()
            val actualTitleH = draw(styled(title), M, y, FULL, bodySize + 1f, true, alignRight = true)
            y += actualTitleH + 2f
            val header = listOf("Row", "№") + columns
            drawTableRow(header, widths, book, true)
            rows.forEachIndexed { index, row ->
                checkCancelled()
                val rowCells = source.filter { norm(it.rowName) == norm(row) }.associateBy { norm(it.colName) }
                val values = listOf(row, isolateLtr((index + 1).toString())) + columns.map { col ->
                    rowCells[norm(col)]?.let { cell ->
                        (if (cell.id in hardIds) "▲ " else "") + cell.displayText()
                    }.orEmpty()
                }
                drawTableRow(values, widths, book, false, header, shaded = index % 2 == 1)
            }
            y += 6f
        }

        private fun drawTableRow(values: List<String>, widths: List<Float>, book: String, header: Boolean, repeatHeader: List<String>? = null, shaded: Boolean = false) {
            val layouts = values.mapIndexed { i, v ->
                layout(styled(v), widths[i] - 6f, if (header) bodySize - 1f else bodySize.toFloat(), header || i == 1, containsPersianArabic(v))
            }
            val height = (layouts.maxOfOrNull { it.height } ?: 10).toFloat() + 3f
            if (y + height > BOTTOM) {
                startNewPage()
                if (repeatHeader != null) drawTableRow(repeatHeader, widths, book, true)
            }
            var right = W - M
            values.indices.forEach { i ->
                val width = widths[i]
                val left = right - width
                if (header || shaded) canvas!!.drawRect(left, y, right, y + height, Paint().apply {
                    color = if (header) Color.rgb(222, 222, 222) else Color.rgb(244, 244, 244)
                })
                canvas!!.drawRect(left, y, right, y + height, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GRAY; style = Paint.Style.STROKE; strokeWidth = .55f
                })
                canvas!!.save()
                canvas!!.clipRect(left + 3f, y + 1f, right - 3f, y + height - 1f)
                canvas!!.translate(left + 3f, y + 1.5f)
                layouts[i].draw(canvas!!)
                canvas!!.restore()
                right = left
            }
            mark(book)
            y += height
        }
    }
}


/**
 * Build a PDF paragraph layout. ALIGN_NORMAL follows the paragraph's natural start edge;
 * for RTL text this is the right edge, including every wrapped line.
 */
internal fun buildPdfParagraphLayout(
    value: CharSequence,
    width: Float,
    size: Float,
    bold: Boolean,
    rtl: Boolean,
    alignRight: Boolean = false,
    face: Typeface? = null,
    tight: Boolean = false,
): StaticLayout {
    val paint = pdfTextPaint(face, bold).apply {
        color = Color.BLACK
        textSize = size
    }
    // Persian fonts ask for very tall lines. Bring them down to 1.33 of the text size, never looser.
    val natural = paint.fontMetrics.let { (it.descent - it.ascent) / size }
    val spacing = if (tight && natural > 1.33f) 1.33f / natural else 1f
    return StaticLayout.Builder.obtain(value, 0, value.length, paint, width.toInt().coerceAtLeast(30))
        .setAlignment(if (alignRight && !rtl) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL)
        .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR)
        .setIncludePad(false).setLineSpacing(0f, spacing)
        .setBreakStrategy(Layout.BREAK_STRATEGY_HIGH_QUALITY).build()
}

/** Display-only arrow direction correction for Persian RTL print paragraphs. */
internal fun pdfDisplayText(value: String): String =
    if (containsPersianArabic(value)) value.replace("→", "←").replace("⇒", "⇐") else value

private val basePaints = HashMap<Pair<Typeface?, Boolean>, TextPaint>()

/**
 * A new paint that shares one font instance per weight. Setting variation settings on every new
 * paint makes a new font each time, which made page counting take minutes.
 */
internal fun pdfTextPaint(face: Typeface?, bold: Boolean): TextPaint = synchronized(basePaints) {
    TextPaint(basePaints.getOrPut(face to bold) { TextPaint(Paint.ANTI_ALIAS_FLAG).apply { useFace(face, bold) } })
}

/** The chosen app font in the PDF; null keeps the phone's font. The app fonts are variable fonts. */
internal fun Paint.useFace(face: Typeface?, bold: Boolean) {
    if (face == null) typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    else {
        typeface = face
        fontVariationSettings = if (bold) "'wght' 700" else "'wght' 400"
    }
}

internal fun factsPdfTypeface(context: android.content.Context, font: com.mcqbooks.study.data.settings.AppFont): Typeface? = when (font) {
    com.mcqbooks.study.data.settings.AppFont.VAZIRMATN -> context.resources.getFont(com.mcqbooks.study.R.font.vazirmatn)
    com.mcqbooks.study.data.settings.AppFont.ESTEDAD -> context.resources.getFont(com.mcqbooks.study.R.font.estedad)
    com.mcqbooks.study.data.settings.AppFont.PHONE -> null
}
