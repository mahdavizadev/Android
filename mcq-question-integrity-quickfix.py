from pathlib import Path
root = Path('MCQBooks/app/src/main/java/com/mcqbooks/study')
def edit(rel, old, new, label):
    p = root / rel
    s = p.read_text(encoding='utf-8')
    n = s.count(old)
    if n == 0 and new in s: return
    if n != 1: raise SystemExit(f'{label}: expected exactly one anchor, found {n}')
    p.write_text(s.replace(old, new, 1), encoding='utf-8')
edit('ui/study/StudyScreen.kt','''import androidx.compose.foundation.background''','''import androidx.compose.foundation.clickable
import androidx.compose.foundation.background''','study clickable import')
edit('ui/AppRoot.kt','''StudyScreen(studyViewModel, bookId = book, sessionKey = session, onBack = leave)''','''StudyScreen(studyViewModel, bookViewModel, bookId = book, sessionKey = session, onBack = leave)''','AppRoot study editor dependency')
edit('ui/study/StudyScreen.kt','''import com.mcqbooks.study.ui.common.KeepScreenOn
import com.mcqbooks.study.ui.theme.Dimens''','''import com.mcqbooks.study.ui.common.KeepScreenOn
import com.mcqbooks.study.ui.book.BookViewModel
import com.mcqbooks.study.ui.book.TextQuestionEditorSheet
import com.mcqbooks.study.ui.theme.Dimens''','study editor imports')
edit('ui/study/StudyScreen.kt','''fun StudyScreen(
    viewModel: StudyViewModel,
    bookId: Long,''','''fun StudyScreen(
    viewModel: StudyViewModel,
    bookViewModel: BookViewModel,
    bookId: Long,''','StudyScreen signature')
edit('ui/study/StudyScreen.kt','''    LaunchedEffect(bookId, sessionKey) { viewModel.open(bookId, sessionKey) }
    val loaded by viewModel.state.collectAsStateWithLifecycle()''','''    LaunchedEffect(bookId, sessionKey) { viewModel.open(bookId, sessionKey) }
    LaunchedEffect(bookId) { bookViewModel.open(bookId) }
    val bookChapters by bookViewModel.chapters.collectAsStateWithLifecycle()
    val loaded by viewModel.state.collectAsStateWithLifecycle()''','StudyScreen book editor data')
edit('ui/study/StudyScreen.kt','''                    viewModel = viewModel,
                    state = state,
                    onBack = onBack,''','''                    viewModel = viewModel,
                    bookViewModel = bookViewModel,
                    bookId = bookId,
                    chapters = bookChapters?.takeIf { it.bookId == bookId }?.list.orEmpty(),
                    state = state,
                    onBack = onBack,''','StudyPager editor dependencies')
edit('ui/study/StudyScreen.kt','''private fun StudyPager(
    viewModel: StudyViewModel,
    state: StudyState,''','''private fun StudyPager(
    viewModel: StudyViewModel,
    bookViewModel: BookViewModel,
    bookId: Long,
    chapters: List<com.mcqbooks.study.data.repo.ChapterSummary>,
    state: StudyState,''','StudyPager signature')
edit('ui/study/StudyScreen.kt','''    var answerDialogOpen by rememberSaveable { mutableStateOf(false) }
    var starAtBottom by rememberSaveable { mutableStateOf(false) }''','''    var answerDialogOpen by rememberSaveable { mutableStateOf(false) }
    var starAtBottom by rememberSaveable { mutableStateOf(false) }
    var integrityEditorQuestionId by rememberSaveable { mutableStateOf<String?>(null) }''','integrity editor state')
edit('ui/study/StudyScreen.kt','''                onZoomed = { zoomed = it },
                onTap = {},
                onOptionSelected = { label, correct ->''','''                onZoomed = { zoomed = it },
                onTap = {},
                onIntegrityFix = { integrityEditorQuestionId = item.questionId },
                onOptionSelected = { label, correct ->''','QuestionPage fix callback')
edit('ui/study/StudyScreen.kt','''        // Top: thin progress line, quiet counter, and the buttons that fade with the chrome.''','''        integrityEditorQuestionId?.let { questionId ->
            if (chapters.isNotEmpty()) {
                TextQuestionEditorSheet(
                    viewModel = bookViewModel,
                    bookId = bookId,
                    chapters = chapters,
                    initialQuestionId = questionId,
                    onDismiss = { integrityEditorQuestionId = null },
                )
            }
        }
        // Top: thin progress line, quiet counter, and the buttons that fade with the chrome.''','mount in-place question editor')
edit('ui/study/StudyScreen.kt','''    onZoomed: (Boolean) -> Unit,
    onTap: () -> Unit,
    onOptionSelected: (String, Boolean) -> Unit,
) {''','''    onZoomed: (Boolean) -> Unit,
    onTap: () -> Unit,
    onIntegrityFix: () -> Unit,
    onOptionSelected: (String, Boolean) -> Unit,
) {''','QuestionPage integrity callback signature')
edit('ui/study/StudyScreen.kt','''                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.sm, vertical = Dimens.xs),
            ) {
                Text(
                    text = listOfNotNull(''','''                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.sm, vertical = Dimens.xs).clickable(onClick = onIntegrityFix),
            ) {
                Text(
                    text = listOfNotNull(''','warning tap action')
edit('ui/book/TextQuestionEditorSheet.kt','''    chapters: List<ChapterSummary>,
    onDismiss: () -> Unit,
) {''','''    chapters: List<ChapterSummary>,
    initialQuestionId: String? = null,
    onDismiss: () -> Unit,
) {''','editor initial qid parameter')
edit('ui/book/TextQuestionEditorSheet.kt','''    suspend fun reload() { rows = viewModel.allTextQuestions(bookId) }
    LaunchedEffect(bookId) { reload() }''','''    suspend fun reload() { rows = viewModel.allTextQuestions(bookId) }
    LaunchedEffect(bookId, initialQuestionId) {
        reload()
        val target = initialQuestionId?.let { id -> rows.firstOrNull { it.questionId == id } }
        if (target != null) {
            selectedChapter = target.chapter
            editing = target
            stem = target.stem
            optionA = target.options.firstOrNull { it.first == "الف" }?.second.orEmpty()
            optionB = target.options.firstOrNull { it.first == "ب" }?.second.orEmpty()
            optionC = target.options.firstOrNull { it.first == "ج" }?.second.orEmpty()
            optionD = target.options.firstOrNull { it.first == "د" }?.second.orEmpty()
            source = target.source
            chapterTitle = target.chapterTitle
            answer = answerChoices.firstOrNull { target.answerLabel?.startsWith(it) == true }
        }
    }''','editor auto-open selected question')
from pathlib import Path as _Path
import re as _re
_number_file = root / 'ui/study/TextQuestionContent.kt'
_number_source = _number_file.read_text(encoding='utf-8')
_number_lines = _number_source.splitlines(keepends=True)
_number_hits = [i for i, line in enumerate(_number_lines) if 'QUESTION' in line and 'value.number' in line]
if len(_number_hits) != 1:
    raise SystemExit(f'question number interpolation: expected one source line, found {len(_number_hits)}')
_i = _number_hits[0]
_number_lines[_i] = _number_lines[_i].replace('\\\\${value.number}', '${value.number}').replace('\\${value.number}', '${value.number}')
_number_file.write_text(''.join(_number_lines), encoding='utf-8')
print('In-study integrity quick-fix editor and question-number display fix applied.')
