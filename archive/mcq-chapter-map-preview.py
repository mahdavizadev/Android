from pathlib import Path

root = Path("MCQBooks/app/src/main/java/com/mcqbooks/study/ui/library")
screen = root / "LibraryScreen.kt"
validator = root / "ChapterMapValidator.kt"

validator.write_text(r'''package com.mcqbooks.study.ui.library

import org.json.JSONObject

internal data class ChapterMapChapter(
    val number: Int,
    val name: String,
    val startPage: String,
    val endPage: String,
    val expectedCount: String,
)

internal data class ChapterMapPreview(
    val bookTitle: String,
    val pageCount: Int,
    val totalQuestions: Int,
    val chapters: List<ChapterMapChapter>,
)

/** Client-side review and validation; Python repeats all checks against the actual PDF. */
internal object ChapterMapValidator {
    fun preview(raw: String): ChapterMapPreview? {
        return try {
            val root = JSONObject(raw.trim())
            if (root.optInt("schema_version", -1) != 1) return null
            val chapters = root.optJSONArray("chapters") ?: return null
            if (chapters.length() == 0) return null
            val rows = (0 until chapters.length()).map { index ->
                val item = chapters.optJSONObject(index) ?: return null
                ChapterMapChapter(
                    number = item.optInt("chapter_number", index + 1),
                    name = item.optString("chapter_name", "Chapter ${index + 1}"),
                    startPage = item.opt("start_pdf_page")?.toString()?.takeUnless { it == "null" } ?: "",
                    endPage = item.opt("end_pdf_page")?.toString()?.takeUnless { it == "null" } ?: "",
                    expectedCount = item.opt("expected_question_count")?.toString()?.takeUnless { it == "null" } ?: "",
                )
            }
            ChapterMapPreview(
                bookTitle = root.optString("book_title", "Book"),
                pageCount = root.optInt("pdf_page_count", 0),
                totalQuestions = root.optInt("total_questions", 0),
                chapters = rows,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun updateChapter(raw: String, index: Int, field: String, value: String): String {
        val root = JSONObject(raw.trim())
        val chapters = root.getJSONArray("chapters")
        val chapter = chapters.getJSONObject(index)
        val numeric = field in setOf("start_pdf_page", "end_pdf_page", "expected_question_count")
        chapter.put(field, if (numeric) value.toIntOrNull() ?: value else value)
        return root.toString()
    }

    fun validate(raw: String): String? = try {
        val root = JSONObject(raw.trim())
        require(root.optInt("schema_version", -1) == 1) { "Unsupported schema_version; expected 1." }
        val pageCount = root.optInt("pdf_page_count", 0)
        require(pageCount > 0) { "pdf_page_count must be a positive integer." }
        val total = root.optInt("total_questions", -1)
        require(total >= 0) { "total_questions must be non-negative." }
        val chapters = root.optJSONArray("chapters") ?: error("The chapters array is missing.")
        require(chapters.length() > 0) { "Add at least one chapter." }
        val ranges = mutableListOf<Triple<Int, Int, Int>>()
        val numbers = mutableSetOf<Int>()
        var expected = 0
        for (i in 0 until chapters.length()) {
            val item = chapters.optJSONObject(i) ?: error("Chapter ${i + 1} must be an object.")
            val number = item.optInt("chapter_number", -1)
            val name = item.optString("chapter_name").trim()
            val start = item.optInt("start_pdf_page", -1)
            val end = item.optInt("end_pdf_page", -1)
            val count = item.optInt("expected_question_count", -1)
            require(number > 0 && numbers.add(number)) { "Chapter numbers must be unique and positive." }
            require(name.isNotEmpty()) { "Chapter $number needs a name." }
            require(start in 1..pageCount && end in start..pageCount) {
                "Chapter $number must have a valid page range between 1 and $pageCount."
            }
            require(count >= 0) { "Chapter $number has an invalid expected question count." }
            ranges += Triple(start, end, number)
            expected += count
        }
        require(numbers.sorted() == (1..numbers.size).toList()) { "Chapter numbers must be sequential from 1." }
        val sorted = ranges.sortedBy { it.first }
        for (i in 1 until sorted.size) {
            require(sorted[i].first > sorted[i - 1].second) { "Chapter page ranges overlap. Please correct the start/end pages." }
        }
        require(expected == total) { "Chapter expected counts add up to $expected, but total_questions is $total." }
        null
    } catch (e: Exception) {
        e.message ?: "Invalid chapter map JSON."
    }
}
''', encoding="utf-8")

text = screen.read_text(encoding="utf-8")

def replace_once(old, new, label):
    global text
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected exactly one anchor, found {count}")
    text = text.replace(old, new, 1)

replace_once(
    "import androidx.compose.foundation.layout.fillMaxWidth\n",
    "import androidx.compose.foundation.layout.fillMaxWidth\nimport androidx.compose.foundation.layout.heightIn\n",
    "heightIn import",
)
replace_once(
    "import androidx.compose.foundation.shape.RoundedCornerShape\n",
    "import androidx.compose.foundation.shape.RoundedCornerShape\nimport androidx.compose.foundation.rememberScrollState\nimport androidx.compose.foundation.verticalScroll\n",
    "scroll imports",
)
replace_once(
    "    var chapterMapError by rememberSaveable { mutableStateOf<String?>(null) }\n",
    "    var chapterMapError by rememberSaveable { mutableStateOf<String?>(null) }\n    var chapterReview by rememberSaveable { mutableStateOf(false) }\n",
    "review state",
)
replace_once(
    "            chapterMapText = \"\"\n            chapterMapError = null\n",
    "            chapterMapText = \"\"\n            chapterMapError = null\n            chapterReview = false\n",
    "reset review state",
)

start = text.index("    pendingPdf?.let { uri ->")
end = text.index("\n}\n\n@Composable\nprivate fun AddRow", start)
new_dialog = r'''    pendingPdf?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingPdf = null },
            title = { Text(if (chapterReview) "Review chapter boundaries" else "Map this book's chapters") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    if (!chapterReview) {
                        Text("Copy the prompt, give it and the complete PDF to your AI, then paste its JSON response below.")
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(CHAPTER_MAP_AI_PROMPT.trim()))
                        }) {
                            Text("Copy ready-made AI prompt")
                        }
                        Text(
                            "The AI identifies chapter names, inclusive PDF page ranges and expected question counts. You will review and correct every boundary before extraction.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = chapterMapText,
                            onValueChange = {
                                chapterMapText = it
                                chapterMapError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 5,
                            maxLines = 10,
                            label = { Text("Paste AI JSON response") },
                            isError = chapterMapError != null,
                        )
                        TextButton(
                            enabled = chapterMapText.isNotBlank(),
                            onClick = {
                                if (ChapterMapValidator.preview(chapterMapText) == null) {
                                    chapterMapError = "I couldn't read the chapter list. Check that the AI returned the complete JSON object."
                                } else {
                                    chapterMapError = null
                                    chapterReview = true
                                }
                            },
                        ) { Text("Preview detected chapters") }
                    } else {
                        ChapterMapPreviewEditor(
                            raw = chapterMapText,
                            onRawChange = {
                                chapterMapText = it
                                chapterMapError = null
                            },
                        )
                        TextButton(onClick = { chapterReview = false; chapterMapError = null }) {
                            Text("Back to JSON")
                        }
                    }
                    if (chapterMapError != null) {
                        Text(
                            chapterMapError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    TextButton(onClick = {
                        pendingPdf = null
                        viewModel.addPdf(uri, null)
                    }) {
                        Text("Skip map — use automatic detection")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = chapterReview && chapterMapText.isNotBlank(),
                    onClick = {
                        val error = ChapterMapValidator.validate(chapterMapText)
                        if (error == null) {
                            pendingPdf = null
                            viewModel.addPdf(uri, chapterMapText.trim())
                        } else {
                            chapterMapError = error
                        }
                    },
                ) { Text("Confirm boundaries and extract") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPdf = null }) { Text("Cancel") }
            },
        )
    }'''
text = text[:start] + new_dialog + text[end:]

anchor = "\n@Composable\nprivate fun AddRow"
editor = r'''

@Composable
private fun ChapterMapPreviewEditor(
    raw: String,
    onRawChange: (String) -> Unit,
) {
    val preview = remember(raw) { ChapterMapValidator.preview(raw) }
    if (preview == null) {
        Text("The chapter map could not be displayed. Go back and check the JSON.", color = MaterialTheme.colorScheme.error)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
    ) {
        Text(preview.bookTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "${preview.chapters.size} chapters · ${preview.pageCount} PDF pages · ${preview.totalQuestions} expected questions",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Check the detected boundaries. Page numbers refer to physical PDF pages, not printed page numbers. You can edit chapter names, start/end pages and expected counts.",
            style = MaterialTheme.typography.bodySmall,
        )
        preview.chapters.forEachIndexed { index, chapter ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.cornerSm),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.md),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text("Chapter ${chapter.number}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = chapter.name,
                        onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "chapter_name", it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Chapter name") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        OutlinedTextField(
                            value = chapter.startPage,
                            onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "start_pdf_page", it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Start PDF page") },
                        )
                        OutlinedTextField(
                            value = chapter.endPage,
                            onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "end_pdf_page", it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("End PDF page") },
                        )
                    }
                    OutlinedTextField(
                        value = chapter.expectedCount,
                        onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "expected_question_count", it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Expected questions") },
                    )
                }
            }
        }
    }
}
'''
if text.count(anchor) != 1:
    raise SystemExit("AddRow insertion anchor mismatch")
text = text.replace(anchor, editor + anchor, 1)
screen.write_text(text, encoding="utf-8")
print("Added editable chapter-boundary preview to the extracted MCQ Books app.")
