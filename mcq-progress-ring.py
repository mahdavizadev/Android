from pathlib import Path

ROOT = Path("MCQBooks/app/src/main/java/com/mcqbooks/study")

def replace_once(path: Path, old: str, new: str, label: str):
    source = path.read_text(encoding="utf-8")
    count = source.count(old)
    if count != 1:
        raise SystemExit(f"{path}: expected exactly one anchor for {label}, found {count}")
    path.write_text(source.replace(old, new, 1), encoding="utf-8")

p = ROOT / "ui/study/StudyViewModel.kt"
replace_once(p, '    private val mutableState = MutableStateFlow<StudyState?>(null)\n    val state: StateFlow<StudyState?> = mutableState.asStateFlow()\n', '    private val mutableState = MutableStateFlow<StudyState?>(null)\n    val state: StateFlow<StudyState?> = mutableState.asStateFlow()\n    private val mutableBookProgress = MutableStateFlow(0f)\n    val bookProgress: StateFlow<Float> = mutableBookProgress.asStateFlow()\n    private var progressBookId: Long? = null\n', "book-wide progress state")
replace_once(p, '        opened = bookId to sessionKey\n        job = viewModelScope.launch {\n', '        if (progressBookId != bookId) {\n            mutableBookProgress.value = 0f\n            progressBookId = bookId\n        }\n        opened = bookId to sessionKey\n        job = viewModelScope.launch {\n', "reset progress while a different book opens")
replace_once(p, '            database.questionDao().observeForBook(bookId).collect { rows ->\n                val byId = rows.associateBy { it.questionId }\n', '            database.questionDao().observeForBook(bookId).collect { rows ->\n                mutableBookProgress.value = if (rows.isEmpty()) 0f else rows.count { it.seen || it.seenCount > 0 }.toFloat() / rows.size.toFloat()\n                val byId = rows.associateBy { it.questionId }\n', "observe book-wide completion")
p = ROOT / "ui/study/StudyScreen.kt"
replace_once(p, 'import androidx.compose.material3.Button\n', 'import androidx.compose.material3.Button\nimport androidx.compose.material3.CircularProgressIndicator\n', "study ring import")
replace_once(p, '    val tick = rememberTick(hapticsOn)\n    val thump = rememberThump(hapticsOn)\n', '    val tick = rememberTick(hapticsOn)\n    val thump = rememberThump(hapticsOn)\n    val bookProgress by viewModel.bookProgress.collectAsStateWithLifecycle()\n', "collect book progress")
replace_once(p, '                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {\n                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {\n                        ChromeCircle { BackButton(onBack) }\n                    }\n                }\n', '                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {\n                    CircularProgressIndicator(progress = { bookProgress.coerceIn(0f, 1f) }, modifier = Modifier.size(42.dp), strokeWidth = 2.dp, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)\n                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) { BackButton(onBack) }\n                }\n', "persistent study progress ring")
p = ROOT / "ui/book/ChapterListScreen.kt"
replace_once(p, 'import androidx.compose.material3.Checkbox\n', 'import androidx.compose.material3.Checkbox\nimport androidx.compose.material3.CircularProgressIndicator\n', "book screen ring import")
replace_once(p, '    val questions = data?.questions.orEmpty()\n    val totalFound = chapterList.sumOf { it.detected }\n', '    val questions = data?.questions.orEmpty()\n    val bookProgress = if (questions.isEmpty()) 0f else questions.count { it.seen || it.seenCount > 0 }.toFloat() / questions.size.toFloat()\n    val totalFound = chapterList.sumOf { it.detected }\n', "derive book progress")
replace_once(p, '                    } else if (data != null) {\n                        Box {\n', '                    } else if (data != null) {\n                        CircularProgressIndicator(progress = { bookProgress.coerceIn(0f, 1f) }, modifier = Modifier.padding(end = 8.dp).size(28.dp), strokeWidth = 2.dp, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)\n                        Box {\n', "show chapter screen ring")
# Apply library rename and sorting after the progress-ring edits.
exec(compile(Path("mcq-library-management.py").read_text(encoding="utf-8"), "mcq-library-management.py", "exec"))
print("Added book-wide progress ring, safe book rename, and library sorting; CI retry after moving sort calculation out of Compose remember scope.")
