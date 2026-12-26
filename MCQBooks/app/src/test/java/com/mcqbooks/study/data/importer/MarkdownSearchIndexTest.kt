package com.mcqbooks.study.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownSearchIndexTest {
    private val manifest = """
        {
          "questions": [{
            "qid": "PULM-C01-Q001", "chapter_no": 1, "chapter_title": "ریه",
            "number": 1, "source_line_start": 3, "source_line_end": 5,
            "question": "Bronchial asthma is associated with wheezing"
          }],
          "missing_questions": [{
            "chapter_no": 1, "chapter_title": "ریه", "number": 2,
            "source_line_start": 6, "source_line_end": 9,
            "status": "unresolved"
          }]
        }
    """.trimIndent()

    private val source = listOf(
        "# Pulmonology",
        "## Asthma",
        "1- Bronchial asthma is associated with wheezing",
        "الف) option one",
        "ب) option two",
        "Some source text about pulmonary embolism",
        "Pulmonary embolism can present with pleuritic chest pain",
        "Additional context from the original book",
        "Answer key follows",
    ).joinToString("\n")

    @Test
    fun searchIdentifiesAlreadyExtractedQuestion() {
        val results = MarkdownSearchIndex.search("bronchial asthma", source, manifest, 7L, "Pulmonology")
        assertEquals(1, results.size)
        assertEquals(SearchMatchKind.EXTRACTED, results.single().kind)
        assertEquals(1, results.single().questionNumber)
        assertEquals("PULM-C01-Q001", results.single().questionId)
    }

    @Test
    fun searchIdentifiesExpectedQuestionMissingFromExtraction() {
        val results = MarkdownSearchIndex.search("pulmonary embolism", source, manifest, 7L, "Pulmonology")
        assertEquals(1, results.size)
        assertEquals(SearchMatchKind.MISSING_SLOT, results.single().kind)
        assertEquals(2, results.single().questionNumber)
    }

    @Test
    fun normalizesPersianArabicLettersAndDigits() {
        assertEquals("ی ک 123", MarkdownSearchIndex.normalize("ي ك ۱۲۳"))
        assertTrue(MarkdownSearchIndex.normalize("کلیه‌ها").contains("کلیه"))
    }
}
