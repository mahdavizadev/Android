from pathlib import Path

ROOT = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")

def replace_once(path: Path, old: str, new: str, label: str):
    source = path.read_text(encoding="utf-8")
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{path}: expected exactly one anchor for {label}, found {count}")
    path.write_text(source.replace(old, new, 1), encoding="utf-8")

# A book-wide progress fraction is observed from Room, not from the current
# session list. This means it stays accurate in test mode and after reopening.
p = ROOT / "ui/study/StudyViewModel.kt"
replace_once(
    p,
    '    private val mutableState = MutableStateFlow<StudyState?>(null)\n    val state: StateFlow<StudyState?> = mutableState.asStateFlow()\n',
    '    private val mutableState = MutableStateFlow<StudyState?>(null)\n    val state: StateFlow<StudyState?> = mutableState.asStateFlow()\n    private val mutableBookProgress = MutableStateFlow(0f)\n    val bookProgress: StateFlow<Float> = mutableBookProgress.asStateFlow()\n    private var progressBookId: Long? = null\n',
    "book-wide progress state",
)
replace_once(
    p,
    '        opened = bookId to sessionKey\n        job = viewModelScope.launch {\n',
    '        if (progressBookId != bookId) {\n            mutableBookProgress.value = 0f\n            progressBookId = bookId\n        }\n        opened = bookId to sessionKey\n        job = viewModelScope.launch {\n',
    "reset progress while a different book opens",
)
replace_once(
    p,
    '            database.questionDao().observeForBook(bookId).collect { rows ->\n                val byId = rows.associateBy { it.questionId }\n',
    '            database.questionDao().observeForBook(bookId).collect { rows ->\n                // Room observes every active question in the book, not just this test/session.\n                mutableBookProgress.value = if (rows.isEmpty()) 0f else {\n                    rows.count { it.seen || it.seenCount > 0 }.toFloat() / rows.size.toFloat()\n                }\n                val byId = rows.associateBy { it.questionId }\n',
    "observe book-wide completion",
)

# The study screen keeps the small ring visible in every session/test mode.
p = ROOT / "ui/study/StudyScreen.kt"
replace_once(
    p,
    'import androidx.compose.material3.Button\n',
    'import androidx.compose.material3.Button\nimport androidx.compose.material3.CircularProgressIndicator\n',
    "study ring import",
)
replace_once(
    p,
    '    val tick = rememberTick(hapticsOn)\n    val thump = rememberThump(hapticsOn)\n',
    '    val tick = rememberTick(hapticsOn)\n    val thump = rememberThump(hapticsOn)\n    val bookProgress by viewModel.bookProgress.collectAsStateWithLifecycle()\n',
    "collect book progress in pager",
)
replace_once(
    p,
    '                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {\n                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {\n                        ChromeCircle { BackButton(onBack) }\n                    }\n                }\n',
    '                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {\n                    CircularProgressIndicator(\n                        progress = { bookProgress.coerceIn(0f, 1f) },\n                        modifier = Modifier.size(42.dp),\n                        strokeWidth = 2.dp,\n                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,\n                    )\n                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {\n                        BackButton(onBack)\n                    }\n                }\n',
    "persistent progress ring around study back control",
)

# Also show the same ring on the book's chapter screen.
p = ROOT / "ui/book/ChapterListScreen.kt"
replace_once(
    p,
    'import androidx.compose.material3.Checkbox\n',
    'import androidx.compose.material3.Checkbox\nimport androidx.compose.material3.CircularProgressIndicator\n',
    "book screen ring import",
)
replace_once(
    p,
    '    val questions = data?.questions.orEmpty()\n    val totalFound = chapterList.sumOf { it.detected }\n',
    '    val questions = data?.questions.orEmpty()\n    val bookProgress = if (questions.isEmpty()) 0f else {\n        questions.count { it.seen || it.seenCount > 0 }.toFloat() / questions.size.toFloat()\n    }\n    val totalFound = chapterList.sumOf { it.detected }\n',
    "derive book progress from all active questions",
)
replace_once(
    p,
    '                    } else if (data != null) {\n                        Box {\n',
    '                    } else if (data != null) {\n                        CircularProgressIndicator(\n                            progress = { bookProgress.coerceIn(0f, 1f) },\n                            modifier = Modifier.padding(end = 8.dp).size(28.dp),\n                            strokeWidth = 2.dp,\n                            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,\n                        )\n                        Box {\n',
    "show matching ring on book chapter screen",
)

print("Added persistent book-wide circular progress ring.")
