from pathlib import Path
import shutil

root = Path("MCQBooks")
java = root / "app/src/main/java/com/mcqbooks/study"
python = root / "app/src/main/python"
tests = root / "python_tests"
library_screen = java / "ui/library/LibraryScreen.kt"
view_model = java / "ui/library/LibraryViewModel.kt"
engine = java / "engine/ExtractionEngine.kt"
engine_state = java / "engine/EngineState.kt"
engine_card = java / "ui/library/EngineCard.kt"
bridge = python / "bridge.py"

def replace_once(path, old, new, label):
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"{label}: expected exactly one anchor, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")

shutil.copy2("mcq-chapter-map.py", python / "chapter_map.py")
shutil.copy2("mcq-chapter-map-tests.py", tests / "test_chapter_map.py")
shutil.copy2("mcq-chapter-map-validator.kt", java / "ui/library/ChapterMapValidator.kt")
shutil.copy2("mcq-chapter-map-prompt.kt", java / "ui/library/ChapterMapPrompt.kt")

replace_once(
    bridge,
    '"""Chaquopy entry points. Kotlin calls these two functions only (see SHARED CONTRACT v1)."""\nimport extract\n',
    '"""Chaquopy entry points. Kotlin calls these functions through the shared contract."""\nimport json\nfrom pathlib import Path\nimport extract\nimport chapter_map\n',
    "bridge imports",
)
replace_once(
    bridge,
    'def run_book(input_path, library_dir, name, provider=None, progress=None, cancel=None):',
    'def run_book(input_path, library_dir, name, provider=None, progress=None, cancel=None, chapter_map_json=None):',
    "bridge signature",
)
replace_once(
    bridge,
    '    return extract.run_book(str(input_path), str(library_dir), str(name),\n                            provider=provider, progress=progress, cancel=cancel)\n',
    '    raw = extract.run_book(str(input_path), str(library_dir), str(name),\n                           provider=provider, progress=progress, cancel=cancel)\n'
    '    if not chapter_map_json:\n'
    '        return raw\n'
    '    result = json.loads(raw)\n'
    '    book_dir = Path(library_dir) / str(name)\n'
    '    report = chapter_map.apply_chapter_map(book_dir, chapter_map_json)\n'
    '    result["chapter_map_report"] = report\n'
    '    result["report"] = (result.get("report", "") + "\\nAI chapter map: "\n'
    '        + str(report["actual_total"]) + " extracted / "\n'
    '        + str(report["expected_total"]) + " expected; "\n'
    '        + str(report["unassigned_questions"]) + " unassigned.")\n'
    '    return json.dumps(result, ensure_ascii=False)\n',
    "bridge extraction call",
)

replace_once(
    bridge,
    '    result["chapter_map_report"] = report\n',
    '    result["chapter_map_report"] = report\n'
    '    mismatches = [str(c["chapter_name"]) + ": " + str(c["actual"]) + "/" + str(c["expected"]) for c in report["chapters"] if c["actual"] != c["expected"]]\n'
    '    if mismatches or report["unassigned_questions"]:\n'
    '        result["chapter_map_warning"] = "Chapter count mismatch (actual/expected): " + "; ".join(mismatches)\n'
    '        if report["unassigned_questions"]:\n'
    '            result["chapter_map_warning"] += "; unassigned questions: " + str(report["unassigned_questions"])\n',
    "chapter count warning result",
)

replace_once(
    view_model,
    '    fun addPdf(uri: Uri) = app.engine.addPdf(uri)',
    '    fun addPdf(uri: Uri, chapterMapJson: String? = null) = app.engine.addPdf(uri, chapterMapJson)',
    "view model addPdf",
)
replace_once(
    engine_state,
    '    data class Finished(val bookName: String, val bookId: Long, val questions: Int) : EngineState',
    '    data class Finished(val bookName: String, val bookId: Long, val questions: Int, val chapterMapWarning: String? = null) : EngineState',
    "finished state chapter warning",
)
replace_once(
    engine_state,
    '    fun finish(current: EngineState, bookId: Long, questions: Int): EngineState =\n        if (current is EngineState.Running) EngineState.Finished(current.bookName, bookId, questions) else current',
    '    fun finish(current: EngineState, bookId: Long, questions: Int, chapterMapWarning: String? = null): EngineState =\n        if (current is EngineState.Running) EngineState.Finished(current.bookName, bookId, questions, chapterMapWarning) else current',
    "finish transition chapter warning",
)
replace_once(
    engine,
    'private data class JobResult(val bookId: Long, val questions: Int, val emptyReport: String? = null)',
    'private data class JobResult(val bookId: Long, val questions: Int, val emptyReport: String? = null, val chapterMapWarning: String? = null)',
    "job result chapter warning",
)
replace_once(
    engine,
    'private data class ExtractOutcome(val questions: Int, val report: String)',
    'private data class ExtractOutcome(val questions: Int, val report: String, val chapterMapWarning: String? = null)',
    "extract outcome chapter warning",
)
replace_once(
    engine,
    '            val id = install(job, staged, dirName, SourceKind.PDF, pdf.path, replace = false)\n            JobResult(id, outcome.questions, outcome.report.takeIf { outcome.questions == 0 })',
    '            val id = install(job, staged, dirName, SourceKind.PDF, pdf.path, replace = false)\n            JobResult(id, outcome.questions, outcome.report.takeIf { outcome.questions == 0 }, outcome.chapterMapWarning)',
    "new PDF job chapter warning",
)
replace_once(
    engine,
    '                            EngineTransitions.finish(it, result.bookId, result.questions)',
    '                            EngineTransitions.finish(it, result.bookId, result.questions, result.chapterMapWarning)',
    "finish transition chapter warning call",
)
replace_once(
    engine,
    '        val questions = result.optInt("questions", 0)\n        if (questions <= 0) keepDiagnostics(stagedRoot, dirName, report)\n        return ExtractOutcome(questions, report.ifBlank { "No questions were detected." })',
    '        val questions = result.optInt("questions", 0)\n        if (questions <= 0) keepDiagnostics(stagedRoot, dirName, report)\n        val mapWarning = result.optString("chapter_map_warning", "").takeIf { it.isNotBlank() }\n        return ExtractOutcome(questions, report.ifBlank { "No questions were detected." }, mapWarning)',
    "extract outcome chapter warning parse",
)
replace_once(
    engine_card,
    '                    StatusPill(\n                        text = stringResource(R.string.ui_engine_done_pill),\n                        icon = R.drawable.ic_ui_check,\n                        tone = PillTone.Success,\n                    )',
    '                    StatusPill(\n                        text = if (state.chapterMapWarning == null) stringResource(R.string.ui_engine_done_pill) else "Chapter count check",\n                        icon = if (state.chapterMapWarning == null) R.drawable.ic_ui_check else R.drawable.ic_ui_warning,\n                        tone = if (state.chapterMapWarning == null) PillTone.Success else PillTone.Warning,\n                    )',
    "finished chapter warning pill",
)
replace_once(
    engine_card,
    '                    Text(\n                        text = stringResource(R.string.ui_engine_done, state.bookName, state.questions),\n                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),\n                    )',
    '                    Text(\n                        text = stringResource(R.string.ui_engine_done, state.bookName, state.questions),\n                        style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),\n                    )\n                    state.chapterMapWarning?.let { warning ->\n                        Text(warning, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)\n                    }',
    "finished chapter warning text",
)

replace_once(
    engine,
    '    fun addPdf(uri: Uri) {',
    '    fun addPdf(uri: Uri, chapterMapJson: String? = null) {',
    "engine addPdf signature",
)
replace_once(
    engine,
    '            val outcome = openProvider(pdf).use { provider ->\n                runPython(job, pdf.path, staged, dirName, provider)\n            }\n            // Even with zero questions the book is installed: the source and the page list must stay',
    '            val outcome = openProvider(pdf).use { provider ->\n                runPython(job, pdf.path, staged, dirName, provider, chapterMapJson)\n            }\n            // Even with zero questions the book is installed: the source and the page list must stay',
    "engine addPdf python call",
)
replace_once(
    engine,
    '            copyUri(uri, pdf, job)\n\n            val staged = job.newStagingRoot()',
    '            copyUri(uri, pdf, job)\n            if (!chapterMapJson.isNullOrBlank()) {\n                File(sourceDir, "chapter-map.json").writeText(chapterMapJson, Charsets.UTF_8)\n            }\n\n            val staged = job.newStagingRoot()',
    "persist chapter map on import",
)
replace_once(
    engine,
    '            val pagesDir = File(sourceDir, "pages")\n            val staged = job.newStagingRoot()\n\n            if (pdf.isFile) {\n                val outcome = openProvider(pdf).use { provider ->\n                    runPython(job, pdf.path, staged, dirName, provider)\n                }',
    '            val pagesDir = File(sourceDir, "pages")\n            val chapterMapFile = File(sourceDir, "chapter-map.json")\n            val chapterMapJson = chapterMapFile.takeIf { it.isFile }?.readText(Charsets.UTF_8)\n            val staged = job.newStagingRoot()\n\n            if (pdf.isFile) {\n                val outcome = openProvider(pdf).use { provider ->\n                    runPython(job, pdf.path, staged, dirName, provider, chapterMapJson)\n                }',
    "reuse chapter map on recut",
)
replace_once(
    engine,
    '        provider: PageProvider?,\n    ): ExtractOutcome {',
    '        provider: PageProvider?,\n        chapterMapJson: String? = null,\n    ): ExtractOutcome {',
    "engine runPython signature",
)
replace_once(
    engine,
    '        val raw = bridge.callAttr("run_book", input, stagedRoot.path, dirName, provider, progress, job.cancelFlag)\n',
    '        val raw = bridge.callAttr("run_book", input, stagedRoot.path, dirName, provider, progress, job.cancelFlag, chapterMapJson)\n',
    "engine bridge call",
)

text = library_screen.read_text(encoding="utf-8")
imports = [
    ("import androidx.compose.material3.AlertDialog\n", "import androidx.compose.material3.Card\n"),
    ("import androidx.compose.material3.OutlinedTextField\n", "import androidx.compose.material3.ModalBottomSheet\n"),
    ("import androidx.compose.runtime.remember\n", "import androidx.compose.runtime.mutableStateOf\n"),
    ("import androidx.compose.ui.platform.LocalClipboardManager\n", "import androidx.compose.ui.res.painterResource\n"),
    ("import androidx.compose.ui.text.AnnotatedString\n", "import androidx.compose.ui.text.font.FontWeight\n"),
]
for addition, anchor in imports:
    if anchor not in text:
        raise SystemExit("LibraryScreen import anchor missing: " + anchor)
    text = text.replace(anchor, addition + anchor, 1)

replace = '''    var addSheet by rememberSaveable { mutableStateOf(false) }
    var pendingPdf by remember { mutableStateOf<Uri?>(null) }
    var chapterMapText by rememberSaveable { mutableStateOf("") }
    var chapterMapError by rememberSaveable { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingPdf = uri
            chapterMapText = ""
            chapterMapError = null
        }
    }
'''
old = '''    var addSheet by rememberSaveable { mutableStateOf(false) }

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.addPdf(uri)
    }
'''
if text.count(old) != 1:
    raise SystemExit("LibraryScreen PDF picker anchor mismatch")
text = text.replace(old, replace, 1)
end_anchor = '''    }
}

@Composable
private fun AddRow'''
dialog = '''    }

    pendingPdf?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingPdf = null },
            title = { Text("Map this book's chapters") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    Text("For the most accurate extraction, give an AI the complete PDF and the prompt below. Paste its JSON response here.")
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(CHAPTER_MAP_AI_PROMPT.trim()))
                    }) {
                        Text("Copy ready-made AI prompt")
                    }
                    Text(
                        "The AI should return chapter names, inclusive PDF page ranges, and expected question counts. The app checks the map against the actual PDF before extraction.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = chapterMapText,
                        onValueChange = { chapterMapText = it; chapterMapError = null },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 5,
                        maxLines = 10,
                        label = { Text("Paste AI JSON response") },
                        isError = chapterMapError != null,
                    )
                    if (chapterMapError != null) {
                        Text(chapterMapError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
                    enabled = chapterMapText.isNotBlank(),
                    onClick = {
                        val error = ChapterMapValidator.validate(chapterMapText)
                        if (error == null) {
                            pendingPdf = null
                            viewModel.addPdf(uri, chapterMapText.trim())
                        } else {
                            chapterMapError = error
                        }
                    },
                ) { Text("Validate and extract") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPdf = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun AddRow'''
if text.count(end_anchor) != 1:
    raise SystemExit("LibraryScreen dialog insertion anchor mismatch")
text = text.replace(end_anchor, dialog, 1)
library_screen.write_text(text, encoding="utf-8")
print("Applied AI chapter-map integration to the freshly extracted Android source.")
