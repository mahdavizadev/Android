package com.mcqbooks.study.data.importer

import com.mcqbooks.study.data.parse.BookParser
import com.mcqbooks.study.data.parse.ParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPackageParserTest {
    @Test
    fun parsesExtractorJsonAndLinksAnswersByQid() {
        val json = """
            {
              "questions": [{
                "qid": "PULM-C01-Q001", "chapter_no": 1, "chapter_title": "ریه",
                "number": 1, "question": "کدام گزینه صحیح است؟", "source": "بورد داخلی",
                "option_a": "اول", "option_b": "دوم", "option_c": "سوم", "option_d": "چهارم"
              }],
              "answers": [{
                "qid": "PULM-C01-Q001", "answer": "ب", "answer_text": "دوم", "status": "ok"
              }]
            }
        """.trimIndent()
        val report = "Chapter 01 | ریه\n  expected=1 found=1 -> PASS"

        val book = TextPackageParser.parseJson(json, "Pulmonology", report)

        assertEquals("Pulmonology", book.name)
        assertEquals(1, book.questions.size)
        assertEquals("ب) دوم", book.questions.single().answerLabel)
        assertEquals("ریه", book.questions.single().chapterTitle)
        assertEquals(4, book.questions.single().options.size)
        assertEquals(1, book.expectedCounts[1])
        val converted = BookParser.parse(
            TextPackageParser.toBookJson(book, listOf("images/q1.png")),
            "fallback",
        ) as ParseResult.Success
        assertEquals("PULM-C01-Q001", converted.book.questions.single().id)
        assertEquals("images/q1.png", converted.book.questions.single().image)
        assertEquals(1, converted.book.expectedCounts[1])
    }

    @Test
    fun missingAnswersAndDuplicateQuestionIdsAreFlaggedOrSkipped() {
        val json = """
            {"questions": [
              {"qid":"A-C01-Q001","chapter_no":1,"number":1,"question":"A?","option_a":"x"},
              {"qid":"A-C01-Q001","chapter_no":1,"number":1,"question":"duplicate"}
            ], "answers": []}
        """.trimIndent()
        val book = TextPackageParser.parseJson(json, "A", review = "qid,flags\nA-C01-Q001,answer_missing")
        assertEquals(1, book.questions.size)
        assertTrue("answer_missing" in book.questions.single().flags)
        assertTrue(book.warnings.any { "duplicate" in it })
        assertTrue(book.warnings.none { "flagged" in it })

        val suspicious = TextPackageParser.parseJson(json, "A", review = "qid,flags\nA-C01-Q001,suspicious_stem;answer_missing")
        assertTrue("suspicious_stem" in suspicious.questions.single().flags)
        assertTrue(suspicious.warnings.any { "flagged" in it })
    }

    @Test
    fun parsesExtractorAnkiTextAndPreservesAnswerText() {
        val text = listOf(
            "#separator:tab",
            "#html:true",
            "#guid column:1",
            "#tags column:4",
            listOf("Q-C02-Q007", "Question?<br><br>الف) A<br>ب) B", "<b>ب</b>) B", "Ch02_Heart").joinToString("\t"),
        ).joinToString("\n")
        val book = TextPackageParser.parseAnki(text, "Cardiology")
        assertEquals(1, book.questions.size)
        assertEquals(2, book.questions.single().chapter)
        assertEquals(7, book.questions.single().number)
        assertEquals("Question?\n\nالف) A\nب) B", book.questions.single().stem)
        assertEquals("ب) B", book.questions.single().answerLabel)
    }
    @Test
    fun embeddedManifestOverridesValidationReportAndIncludesZeroQuestionChapters() {
        val json = """
            {
              "manifest": {"schema_version":1,"book_id":"book-1","book_prefix":"GI","total_questions":3,
                "chapters":[
                  {"chapter_number":26,"chapter_name":"GI chapter","expected_question_count":2,"start_page":12,"end_page":40},
                  {"chapter_number":27,"chapter_name":"Empty chapter","expected_question_count":1}
                ]},
              "questions":[{"qid":"GI-C26-Q001","chapter_no":26,"number":1,"question":"Q?"}],
              "answers":[]
            }
        """.trimIndent()
        val book = TextPackageParser.parseJson(json, "GI", "Chapter 26 | old\n expected=9 found=1 -> FAIL")
        assertEquals(mapOf(26 to 2, 27 to 1), book.expectedCounts)
        assertEquals("GI chapter", book.questions.single().chapterTitle)
        assertTrue(book.warnings.any { it.contains("Chapter 27") && it.contains("found 0") })
        assertTrue(book.warnings.none { it.contains("expected 9") })
        val saved = TextPackageParser.toBookJson(book, listOf("images/text_1.png"))
        val parsed = BookParser.parse(saved, "GI") as ParseResult.Success
        assertEquals(mapOf(26 to 2, 27 to 1), parsed.book.expectedCounts)
    }

    @Test
    fun fileWithoutManifestKeepsValidationReportCounts() {
        val json = """{"questions":[{"qid":"GI-C01-Q001","chapter_no":1,"number":1,"question":"Q?"}],"answers":[],"unknown_extra":{"anything":true}}"""
        val book = TextPackageParser.parseJson(json, "GI", "Chapter 01 | GI\n expected=4 found=1 -> FAIL")
        assertEquals(mapOf(1 to 4), book.expectedCounts)
        assertTrue(book.warnings.any { it.contains("Chapter 1") })
    }

    @Test
    fun invalidManifestWarnsButDoesNotBlockImportAndFallsBackToReport() {
        val json = """{"manifest":{"schema_version":9,"chapters":[]},"questions":[{"qid":"GI-C01-Q001","chapter_no":1,"number":1,"question":"Q?"}],"answers":[]}"""
        val book = TextPackageParser.parseJson(json, "GI", "Chapter 01 | GI\n expected=2 found=1 -> FAIL")
        assertEquals(1, book.questions.size)
        assertEquals(mapOf(1 to 2), book.expectedCounts)
        assertTrue(book.warnings.any { it.contains("manifest is invalid") })
    }

    @Test
    fun manualExpectedCountsHavePriorityOverManifestAndReport() {
        val chosen = expectedCountsWithPriority(
            manifest = mapOf(1 to 8, 2 to 0),
            report = mapOf(1 to 6, 2 to 4, 3 to 2),
            manual = mapOf(1 to 10, 2 to null),
        )
        assertEquals(mapOf(1 to 10, 3 to 2), chosen)
    }

}
