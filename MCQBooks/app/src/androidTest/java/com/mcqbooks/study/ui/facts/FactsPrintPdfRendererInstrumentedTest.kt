package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FactsPrintPdfRendererInstrumentedTest {
    private fun fact(
        id: String,
        text: String,
        order: Long,
        table: String = "",
        row: String = "",
        col: String = "",
        image: String? = null,
        topic: String = "Test topic",
        page: Int = 1,
    ) = FactEntity(
        id, "Test book", topic, page, text, 2, "other", "",
        table, row, col, true, false, null, image, "{}", false, order, 1L,
    ).copy(chapter = 1, chapterTitle = "Respiratory")


    @Test
    fun createsVisualPdfPageForPersianBidiAcceptanceExamples() {
        val sample = listOf(
            fact("aep", "پنومونی ائوزینوفیلیک حاد (AEP)", 1, topic = "پنومونی ائوزینوفیلیک حاد (AEP)", page = 121),
            fact("ards", "شدت ARDS: خفیف 200-300، شدید <100", 2, topic = "پنومونی ائوزینوفیلیک حاد (AEP)", page = 121),
            fact("three-lines", "خط اول برای بررسی عملکرد ریه\\nخط دوم شامل hypoxemia و PaCO2\\nخط سوم پایان متن", 3, topic = "پنومونی ائوزینوفیلیک حاد (AEP)", page = 121),
            fact("d-dimer", "تست D-dimer", 4, topic = "تست D-dimer", page = 142),
            fact("copd", "COPD: ائوزینوفیل ≥100 → افزودن ICS", 5, topic = "تست D-dimer", page = 142),
        )
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val pdfFile = File(context.cacheDir, "facts-print-test-page.pdf")
        val imageFile = File(context.cacheDir, "facts-print-test-page.png")
        check(imageFile.parentFile?.mkdirs() == true || imageFile.parentFile?.isDirectory == true) {
            "Could not create instrumentation cache directory: ${imageFile.parent}"
        }
        pdfFile.outputStream().use { output -> FactsPrintPdfRenderer(10, FactsPrintSelection.FINAL_70).write(sample, emptySet(), output) }
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertTrue(renderer.pageCount >= 1)
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    imageFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                }
            }
        }
        assertTrue(imageFile.exists() && imageFile.length() > 1000)
        println("FACTS_PRINT_TEST_PAGE=" + imageFile.absolutePath)
    }

    @Test
    fun longPersianMixedWithEnglishWrapsEveryLineToTheRightEdge() {
        val width = 180f
        val text = ("در بیمار مبتلا به hypoxemia، مقدار PaCO2 و A-a gradient باید بررسی شود؛ " +
            "تشخیص و درمان بر اساس clinical findings انجام می‌شود. ").repeat(5)
        val layout = buildPdfParagraphLayout(text, width, 10f, false, rtl = true)

        assertTrue("The sample must wrap onto multiple lines", layout.lineCount > 1)
        for (line in 0 until layout.lineCount) {
            assertEquals("Line $line must end at the right edge", layout.width.toFloat(), layout.getLineRight(line), 0.5f)
        }

        // English book/chapter headings also sit at the right edge without forcing RTL glyph order.
        val bookTitle = buildPdfParagraphLayout("01 Pulmonology", width, 12f, true, rtl = false, alignRight = true)
        assertEquals(width, bookTitle.getLineRight(0), 0.5f)
    }

    @Test
    fun shortPersianEnglishLinesHaveARepeatableFullPageCapacityAtTenPoints() {
        val renderer = FactsPrintPdfRenderer(10, FactsPrintSelection.FINAL_70)
        var low = 0
        var high = 200
        while (low < high) {
            val mid = (low + high + 1) / 2
            val sample = (1..mid).map { index ->
                fact("short-$index", "تشخیص DVT (deep vein thrombosis) است؛ پاسخ {{آمبولی ریه}}", index.toLong())
            }
            if (renderer.measure(sample, emptySet()).final70Pages <= 1) low = mid else high = mid - 1
        }
        assertTrue(low > 0)
        println("FACTS_PDF_SHORT_LINE_CAPACITY_AT_10PT=$low")
    }

    @Test
    fun syntheticPersianLongLineFourColumnTableAndPictureRenderSeparately() {
        val picture = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR4nGNgYAAAAAMAASsJTYQAAAAASUVORK5CYII="
        val sample = listOf(
            fact("short-fa", "تشخیص DVT (deep vein thrombosis) است؛ پاسخ {{آمبولی ریه}}", 1),
            fact("long-fa", ("در بررسی hypoxemia و A-a gradient، پاسخ {{افزایش گرادیان}} است. ").repeat(8), 2),
            fact("cell-1", "Mechanism", 3, "Four-column comparison", "Row A", "Mechanism", picture),
            fact("cell-2", "Low", 4, "Four-column comparison", "Row A", "PaCO2"),
            fact("cell-3", "High", 5, "Four-column comparison", "Row A", "A-a gradient"),
            fact("cell-4", "Normal", 6, "Four-column comparison", "Row A", "Oxygen response"),
        )
        val summary = FactsPrintPdfRenderer(10, FactsPrintSelection.BOTH).measure(sample, emptySet())
        assertTrue(summary.final70Pages >= 1)
        // Tables may share the last page of the lines.
        assertTrue(summary.totalPages >= summary.final70Pages)
        assertEquals("Before the answer after", stripHiddenFactMarkup("Before {{the answer}} after"))
    }

    @Test
    fun pageCountsWithTheChosenFont() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val long = "در بیمار مبتلا به hypoxemia، مقدار PaCO2 و A-a gradient باید بررسی شود. "
        val sample = (1..400).map { fact("l$it", long.repeat(1 + it % 3), it.toLong(), page = 1 + it / 20) } +
            (1..120).map { fact("c$it", "Low PaCO2 و درمان", 1000L + it, "Table ${it / 30}", "Row ${(it - 1) / 3}", "Col ${it % 3}") }
        fun count(font: com.mcqbooks.study.data.settings.AppFont) = FactsPrintPdfRenderer(
            10, FactsPrintSelection.BOTH, face = factsPdfTypeface(context, font),
        ).measure(sample, emptySet())
        val line = com.mcqbooks.study.data.settings.AppFont.entries.joinToString("; ") {
            val c = count(it)
            assertTrue(c.totalPages > 0)
            "$it lines=${c.final70Pages} tables=${c.tablePages} total=${c.totalPages}"
        }
        android.util.Log.i("FACTS_PAGES", line)
    }

    @Test
    fun linesMarkedInTheAppAreVisibleInThePdfWithEveryFont() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Marked with the 70 button: the import said no, the saved change says yes.
        val sample = (1..12).map {
            fact("m$it", "تشخیص DVT (deep vein thrombosis) است؛ پاسخ {{آمبولی ریه}}", it.toLong())
                .copy(final70 = false, overridesJson = """{"final70":true}""")
        }
        val results = com.mcqbooks.study.data.settings.AppFont.entries.map { font ->
            val file = File(context.cacheDir, "ink-$font.pdf")
            file.outputStream().use {
                FactsPrintPdfRenderer(10, FactsPrintSelection.FINAL_70, face = factsPdfTypeface(context, font))
                    .write(sample, emptySet(), it)
            }
            var ink = 0
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    renderer.openPage(0).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(android.graphics.Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        // Right column, above the footer.
                        for (x in page.width / 2 until page.width - 50) for (y in 30 until 500) {
                            if (android.graphics.Color.red(bitmap.getPixel(x, y)) < 128) ink++
                        }
                        bitmap.recycle()
                    }
                }
            }
            "$font ink=$ink bytes=${file.length()}" to ink
        }
        val report = results.joinToString("; ") { it.first }
        android.util.Log.i("FACTS_INK", report)
        assertTrue(report, results.all { it.second > 1500 })
    }

    @Test
    fun pdfPaintsShareOneFontPerWeight() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val face = factsPdfTypeface(context, com.mcqbooks.study.data.settings.AppFont.VAZIRMATN)
        for (bold in listOf(false, true)) {
            org.junit.Assert.assertSame(pdfTextPaint(face, bold).typeface, pdfTextPaint(face, bold).typeface)
        }
    }

    @Test(expected = kotlinx.coroutines.CancellationException::class)
    fun aStoppedCountEndsCleanly() {
        FactsPrintPdfRenderer(checkCancelled = { throw kotlinx.coroutines.CancellationException() })
            .measure(listOf(fact("a", "text", 1)), emptySet())
    }
}
