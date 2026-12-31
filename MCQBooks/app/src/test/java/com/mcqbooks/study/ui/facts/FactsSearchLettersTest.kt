package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.data.db.FactEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FactsSearchLettersTest {
    private fun entry(text: String) = searchEntries(
        listOf(
            FactEntity(
                id = "1", book = "Book", topic = "Topic", page = 1, text = text, stars = 1,
                type = "other", drugs = "", tableName = "", rowName = "", colName = "",
                final70 = false, mine = false, q = null, image = null, overridesJson = "{}",
                deleted = false, sortOrder = 1, importedAt = 0,
            ),
        ),
    ).single()

    private fun found(text: String, query: String) = entry(text).matches(SearchCriteria(query = query), emptySet())

    @Test
    fun arabicAndPersianLettersAreTheSame() {
        // Arabic yeh and kaf in the text, Persian in the search, and the other way round.
        assertTrue(found("\u0643\u0644\u064A\u0647", "\u06A9\u0644\u06CC\u0647"))
        assertTrue(found("\u06A9\u0644\u06CC\u0647", "\u0643\u0644\u064A\u0647"))
        assertTrue(found("Acute Kidney injury", "kidney"))
        assertFalse(found("\u06A9\u0644\u06CC\u0647", "\u06A9\u0628\u062F"))
    }
}
