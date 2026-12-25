package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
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
    ) = FactEntity(
        id, "Test book", "Test topic", 1, text, 2, "other", "",
        table, row, col, true, false, null, image, "{}", false, order, 1L,
    ).copy(chapter = 1, chapterTitle = "Respiratory")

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
        assertTrue(summary.tablePages >= 1)
        assertEquals("Before the answer after", stripHiddenFactMarkup("Before {{the answer}} after"))
    }
}
