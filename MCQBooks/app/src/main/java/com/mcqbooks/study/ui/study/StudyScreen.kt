package com.mcqbooks.study.ui.study

import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.exam.ExamStars
import com.mcqbooks.study.data.importer.libraryDir
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqFilledTonalButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.IconLabel
import androidx.compose.foundation.layout.PaddingValues
import com.mcqbooks.study.data.plan.AnswerResult
import com.mcqbooks.study.data.plan.planKey
import com.mcqbooks.study.data.plan.studyDay
import com.mcqbooks.study.ui.common.BarAction
import com.mcqbooks.study.ui.common.BottomActionBar
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.QuestionEntity
import com.mcqbooks.study.data.settings.QuestionTextSize
import com.mcqbooks.study.ui.common.BackButton
import com.mcqbooks.study.ui.common.KeepScreenOn
import com.mcqbooks.study.ui.book.BookViewModel
import com.mcqbooks.study.ui.book.TextQuestionEditorSheet
import com.mcqbooks.study.data.exam.PERSIAN_LABELS
import com.mcqbooks.study.data.exam.isExamStar
import com.mcqbooks.study.ui.theme.Dimens
import java.io.File
import kotlinx.coroutines.launch

@Composable
fun StudyScreen(
    viewModel: StudyViewModel,
    bookViewModel: BookViewModel,
    bookId: Long,
    sessionKey: String,
    onBack: () -> Unit,
    onOpenSession: (String) -> Unit,
) {
    // A negative book id is the daily plan.
    val isPlan = bookId < 0
    LaunchedEffect(bookId, sessionKey) { if (isPlan) viewModel.openPlan() else viewModel.open(bookId, sessionKey) }
    LaunchedEffect(bookId) { if (!isPlan) bookViewModel.open(bookId) }
    val bookChapters by bookViewModel.chapters.collectAsStateWithLifecycle()
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    val keepOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val hapticsOn by viewModel.haptics.collectAsStateWithLifecycle()
    val questionTextSize by viewModel.questionTextSize.collectAsStateWithLifecycle()
    val autoNext by viewModel.autoNext.collectAsStateWithLifecycle()
    // Question keys when practising the wrong ones again; null in a normal session.
    var practiceKeys by rememberSaveable(bookId, sessionKey) { mutableStateOf<ArrayList<String>?>(null) }
    var practiceRun by rememberSaveable(bookId, sessionKey) { mutableStateOf(0) }
    val thump = rememberThump(hapticsOn)

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingJump by remember { mutableStateOf<String?>(null) }
    val removedText = stringResource(R.string.study_removed)
    val undoText = stringResource(R.string.study_undo)
    val unstarredText = stringResource(R.string.x_unstarred)
    val starredText = stringResource(R.string.x_starred)

    // Lives here, not in the pager, so the Undo bar survives when the last question is removed.

    val onStarToggle: (QuestionEntity) -> Unit = { question ->
        thump()
        val wasStarred = question.starred
        viewModel.toggleStar(question)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = if (wasStarred) unstarredText else starredText,
                actionLabel = undoText,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.toggleStar(question)
            }
        }
    }

    val onRemove: (QuestionEntity) -> Unit = { question ->
        thump()
        viewModel.setRemoved(question, true)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = removedText,
                actionLabel = undoText,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.setRemoved(question, false)
                pendingJump = question.questionId
            }
        }
    }
    val onMessage: (String) -> Unit = { text ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message = text, duration = SnackbarDuration.Short)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val state = loaded?.takeIf { isPlan || it.session == sessionKey }
        if (state != null) {
            if (keepOn) KeepScreenOn()
            val only = practiceKeys?.toHashSet()
            val practised = only?.let { keys -> state.items.filter { planKey(it.bookId, it.questionId) in keys } }
            val shown = if (practised.isNullOrEmpty()) state else state.copy(items = practised, startIndex = 0)
            if (shown.items.isEmpty()) {
                EmptySession(onBack, isPlan)
            } else {
                // A new pager for each session and each practice run.
                key(sessionKey, practiceRun) {
                    StudyPager(
                        viewModel = viewModel,
                        bookViewModel = bookViewModel,
                        bookId = bookId,
                        sessionKey = sessionKey,
                        chapters = bookChapters?.takeIf { isPlan || it.bookId == bookId }?.list.orEmpty(),
                        chaptersBookId = bookChapters?.bookId,
                        state = shown,
                        practice = practiceKeys != null,
                        autoNext = autoNext,
                        onPractise = {
                            practiceKeys = ArrayList(it)
                            practiceRun++
                        },
                        onOpenSession = onOpenSession,
                        onBack = onBack,
                        onRemove = onRemove,
                        onStarToggle = onStarToggle,
                        onMessage = onMessage,
                        pendingJump = pendingJump,
                        questionTextSize = questionTextSize,
                        onJumpHandled = { pendingJump = null },
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 72.dp),
        )
    }
}

@Composable
private fun EmptySession(onBack: () -> Unit, isPlan: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(Dimens.lg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (isPlan) stringResource(R.string.v_nothing_to_study_today) else stringResource(R.string.session_empty),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.sm))
        Text(
            text = if (isPlan) stringResource(R.string.v_there_are_no_new_or)
                else stringResource(R.string.v_no_questions_match_this_session),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.md))
        McqFilledTonalButton(onClick = onBack, modifier = Modifier.heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back))
        }
    }
}

@Composable
private fun StudyPager(
    viewModel: StudyViewModel,
    bookViewModel: BookViewModel,
    bookId: Long,
    sessionKey: String,
    chapters: List<com.mcqbooks.study.data.repo.ChapterSummary>,
    chaptersBookId: Long?,
    state: StudyState,
    practice: Boolean,
    autoNext: Boolean,
    onPractise: (List<String>) -> Unit,
    onOpenSession: (String) -> Unit,
    onBack: () -> Unit,
    onRemove: (QuestionEntity) -> Unit,
    onStarToggle: (QuestionEntity) -> Unit,
    onMessage: (String) -> Unit,
    pendingJump: String?,
    questionTextSize: QuestionTextSize,
    onJumpHandled: () -> Unit,
) {
    val items = state.items
    val plan = state.plan
    fun keyOf(q: QuestionEntity) = planKey(q.bookId, q.questionId)
    val pagerState = rememberPagerState(initialPage = state.startIndex.coerceIn(0, items.lastIndex)) { items.size }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val hapticsOn by viewModel.haptics.collectAsStateWithLifecycle()
    val tick = rememberTick(hapticsOn)
    val thump = rememberThump(hapticsOn)
    val bookProgress by viewModel.bookProgress.collectAsStateWithLifecycle()
    val page = pagerState.currentPage.coerceIn(0, items.lastIndex)
    val question = items[page]
    val copiedText = stringResource(R.string.study_copied)

    // Only one answer is open at a time; moving to another question hides it.
    var revealedId by rememberSaveable { mutableStateOf<String?>(null) }
    var zoomed by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var jumpOpen by remember { mutableStateOf(false) }
    var answerDialogOpen by rememberSaveable { mutableStateOf(false) }
    var integrityEditorQuestionId by rememberSaveable { mutableStateOf<String?>(null) }
    val revealed = revealedId == keyOf(question)
    // Whether each composed question has options to tap; unknown while its text loads.
    val tappable = remember { mutableStateMapOf<String, Boolean>() }
    val today by viewModel.today.collectAsStateWithLifecycle()
    // "I guessed" tapped before answering.
    val guessed = remember { mutableStateMapOf<String, Boolean>() }
    // Practice results stay here and never change the saved results.
    val local = remember { mutableStateMapOf<String, AnswerResult>() }
    // Answered during this visit, and answers opened with "Show answer" without choosing.
    val answeredHere = remember { mutableStateMapOf<String, Boolean>() }
    val peeked = remember { mutableStateMapOf<String, Boolean>() }
    var summaryAt by rememberSaveable { mutableStateOf<Int?>(null) }

    fun resultOf(q: QuestionEntity) = if (practice) local[keyOf(q)] else today[keyOf(q)]
    fun mark(q: QuestionEntity, result: AnswerResult, correction: Boolean) {
        answeredHere[keyOf(q)] = true
        if (practice) local[keyOf(q)] = result else viewModel.grade(q, result, correction)
    }
    // The plan and practice mix chapters, so they only end at the end of the list.
    fun endsAt(index: Int) =
        if (plan != null || practice) index >= items.lastIndex else chapterEndsAt(items.map { it.chapter }, index)

    LaunchedEffect(pagerState.settledPage) {
        if (!practice) viewModel.onPage(pagerState.settledPage)
    }
    LaunchedEffect(question.questionId) {
        // Showing or swiping to a question never counts it; only answering does.
        if (revealedId != keyOf(question)) revealedId = null
    }
    // After "Undo": go back to the restored question.
    LaunchedEffect(pendingJump, items) {
        val id = pendingJump ?: return@LaunchedEffect
        val index = items.indexOfFirst { it.questionId == id }
        if (index >= 0) {
            pagerState.animateScrollToPage(index)
            onJumpHandled()
        }
    }

    val summaryIndex = summaryAt?.coerceIn(0, items.lastIndex)
    if (summaryIndex != null) {
        val atEnd = summaryIndex == items.lastIndex
        val chapter = items[summaryIndex].chapter
        val scoped = if (atEnd) items else items.filter { it.chapter == chapter }
        val results = scoped.map { resultOf(it) }
        val wrongKeys = scoped.filter { resultOf(it) == AnswerResult.WRONG }.map { keyOf(it) }
        // After a one-chapter session, the next chapter of the book can be started.
        val oneChapter = atEnd && plan == null && !practice && items.all { it.chapter == chapter }
        var later by remember(summaryIndex) { mutableStateOf<Int?>(null) }
        LaunchedEffect(summaryIndex) {
            later = if (oneChapter) bookViewModel.nextChapterOf(bookId, sessionKey, chapter) else null
        }
        SessionSummary(
            title = when {
                practice -> stringResource(R.string.v_practice_finished)
                plan != null -> stringResource(R.string.v_end_of_today_s_list)
                atEnd && !oneChapter -> stringResource(R.string.v_end_of_session)
                else -> stringResource(R.string.v_end_of_chapter, (chapter).toString())
            },
            right = results.count { it == AnswerResult.RIGHT },
            wrong = wrongKeys.size,
            guessed = results.count { it == AnswerResult.GUESSED },
            notMarked = results.count { it == null },
            onPractise = if (wrongKeys.isEmpty()) null else {
                {
                    // Forget these choices so the same questions can be answered again.
                    summaryAt = null
                    local.clear()
                    onPractise(wrongKeys)
                }
            },
            onNextChapter = when {
                !atEnd -> {
                    {
                        summaryAt = null
                        scope.launch { pagerState.scrollToPage(summaryIndex + 1) }
                        Unit
                    }
                }
                later != null -> {
                    {
                        val next = later
                        if (next != null) scope.launch {
                            val key = bookViewModel.startChapter(bookId, sessionKey, next)
                            if (key != null) onOpenSession(key)
                        }
                        Unit
                    }
                }
                else -> null
            },
            onDone = onBack,
            onReturn = { summaryAt = null },
        )
        return
    }

    val starLabel = stringResource(if (question.starred) R.string.unstar else R.string.star)

    Column(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxWidth().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackButton(onBack)
            Text(
                text = stringResource(R.string.position, page + 1, items.size),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_study_more),
                        contentDescription = stringResource(R.string.study_more),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    val percent = (bookProgress.coerceIn(0f, 1f) * 100).toInt()
                    DropdownMenuItem(
                        text = { Text(if (plan != null) stringResource(R.string.v_today_done, (percent).toString()) else stringResource(R.string.v_book_progress, (percent).toString())) },
                        enabled = false,
                        onClick = {},
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.study_jump)) },
                        onClick = {
                            menuOpen = false
                            jumpOpen = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.t_set_correct_answer)) },
                        onClick = {
                            menuOpen = false
                            answerDialogOpen = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.study_copy_id)) },
                        onClick = {
                            menuOpen = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("question id", question.questionId))
                            onMessage(copiedText)
                        },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.study_remove_question),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onRemove(question)
                        },
                    )
                }
            }
        }
        val starredLeft = items.count { it.starred }
        Text(
            text = when {
                practice -> stringResource(R.string.v_practising_wrong_ones_ch, (question.chapter).toString())
                plan != null -> stringResource(R.string.v_ch_3, (plan.reasons[keyOf(question)].orEmpty()).toString(), (question.chapter).toString())
                else -> stringResource(R.string.v_round_chapter_starred, (state.roundNumber).toString(), (question.chapter).toString(), (starredLeft).toString())
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.md),
        )
        plan?.bookNames?.get(question.bookId)?.let { name ->
            val day = studyDay(System.currentTimeMillis())
            val done = items.count { row -> row.lastSeenAt?.let { studyDay(it) } == day }
            Text(
                text = "$done done · ${items.size - done} left · $name",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.md),
            )
        }
        LinearProgressIndicator(
            progress = { (page + 1f) / items.size },
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.xs).height(3.dp),
        )
    }
    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
        HorizontalPager(
            state = pagerState,
            // Composes the neighbours too, which preloads the next question's image.
            beyondViewportPageCount = 1,
            userScrollEnabled = !zoomed,
            key = { keyOf(items[it]) },
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            val item = items[index]
            QuestionPage(
                question = item,
                bookDir = plan?.bookDirs?.get(item.bookId) ?: state.bookDir,
                isCurrent = index == pagerState.currentPage,
                revealed = revealedId == keyOf(item),
                questionTextSize = questionTextSize,
                topInset = Dimens.xs,
                bottomInset = 12.dp,
                onZoomed = { zoomed = it },
                onTap = {},
                onIntegrityFix = {
                    if (plan != null) bookViewModel.open(item.bookId)
                    integrityEditorQuestionId = item.questionId
                },
                hasOptions = tappable[keyOf(item)],
                onHasOptions = { tappable[keyOf(item)] = it },
                onOptionSelected = { _, correct ->
                    viewModel.markAnswered(item)
                    answeredHere[keyOf(item)] = true
                    // Without an answer key the user says Right or Wrong below.
                    if (!item.answerLabel.isNullOrBlank()) {
                        mark(
                            item,
                            when {
                                !correct -> AnswerResult.WRONG
                                guessed[keyOf(item)] == true -> AnswerResult.GUESSED
                                else -> AnswerResult.RIGHT
                            },
                            correction = false,
                        )
                    }
                    revealedId = keyOf(item)
                    if (correct && autoNext) {
                        scope.launch {
                            kotlinx.coroutines.delay(650)
                            if (pagerState.currentPage == index) {
                                if (endsAt(index)) summaryAt = index
                                else pagerState.animateScrollToPage(index + 1)
                            }
                        }
                    }
                },
            )
        }

        integrityEditorQuestionId?.let { questionId ->
            // In the plan, wait until the chapters of this question's book are loaded.
            if (chapters.isNotEmpty() && (plan == null || chaptersBookId == question.bookId)) {
                TextQuestionEditorSheet(
                    viewModel = bookViewModel,
                    bookId = if (plan != null) question.bookId else bookId,
                    chapters = chapters,
                    initialQuestionId = questionId,
                    onDismiss = { integrityEditorQuestionId = null },
                )
            }
        }
    }

    val keyed = tappable[keyOf(question)] == true && !question.answerLabel.isNullOrBlank()
    val selfGraded = tappable[keyOf(question)] == false || question.answerLabel.isNullOrBlank() || peeked[keyOf(question)] == true
    val result = resultOf(question)
    if (selfGraded && revealed) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.sm, vertical = Dimens.xs),
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            GradeButton("Wrong", result == AnswerResult.WRONG, Modifier.weight(1f), icon = R.drawable.ic_close) {
                tick()
                mark(question, AnswerResult.WRONG, correction = true)
            }
            GradeButton("I guessed", result == AnswerResult.GUESSED, Modifier.weight(1f)) {
                tick()
                mark(question, AnswerResult.GUESSED, correction = true)
            }
            GradeButton("Right", result == AnswerResult.RIGHT, Modifier.weight(1f), icon = R.drawable.ic_check) {
                tick()
                mark(question, AnswerResult.RIGHT, correction = true)
            }
        }
    } else if (keyed) {
        val marked = result == AnswerResult.GUESSED || (result == null && guessed[keyOf(question)] == true)
        Row(Modifier.fillMaxWidth().padding(horizontal = Dimens.sm, vertical = Dimens.xs), horizontalArrangement = Arrangement.Center) {
            GradeButton("I guessed", marked, Modifier.fillMaxWidth(0.5f), enabled = result != AnswerResult.WRONG) {
                tick()
                val on = !marked
                guessed[keyOf(question)] = on
                if (result != null) mark(question, if (on) AnswerResult.GUESSED else AnswerResult.RIGHT, correction = true)
            }
        }
    }

    // One thumb: previous, star, show answer and next. The slots keep their places.
    BottomActionBar {
        BarAction(
            label = stringResource(R.string.previous),
            icon = R.drawable.ic_study_prev,
            enabled = page > 0,
            onClick = {
                tick()
                scope.launch { pagerState.animateScrollToPage(page - 1) }
            },
            modifier = Modifier.weight(1f),
        )
        BarAction(
            label = starLabel,
            icon = if (question.starred) R.drawable.ic_study_star_filled else R.drawable.ic_study_star_outline,
            selected = question.starred,
            onClick = { onStarToggle(question) },
            modifier = Modifier.weight(1f),
        )
        McqButton(
            onClick = {
                tick()
                if (keyed) peeked[keyOf(question)] = true
                viewModel.markAnswered(question)
                answeredHere[keyOf(question)] = true
                revealedId = keyOf(question)
            },
            enabled = !revealed,
            contentPadding = PaddingValues(horizontal = 8.dp),
            modifier = Modifier.weight(1.6f),
        ) { Text(stringResource(R.string.t_show_answer), maxLines = 1) }
        BarAction(
            label = if (page == items.lastIndex) stringResource(R.string.v_finish) else stringResource(R.string.next),
            icon = R.drawable.ic_study_next,
            onClick = {
                tick()
                // At the end of a chapter, show the summary if something was answered in it.
                val answered = items.any { it.chapter == question.chapter && answeredHere[keyOf(it)] == true }
                if (page == items.lastIndex || (endsAt(page) && answered)) summaryAt = page
                else scope.launch { pagerState.animateScrollToPage(page + 1) }
            },
            modifier = Modifier.weight(1f),
        )
    }
    }

    if (jumpOpen) {
        JumpDialog(
            onDismiss = { jumpOpen = false },
            onJump = { number ->
                val sameChapter = items.indexOfFirst { it.chapter == question.chapter && it.number == number }
                val index = if (sameChapter >= 0) sameChapter else items.indexOfFirst { it.number == number }
                if (index >= 0) {
                    tick()
                    scope.launch { pagerState.animateScrollToPage(index) }
                    true
                } else {
                    false
                }
            },
        )
    }
    if (answerDialogOpen) {
        McqDialog(
            onDismissRequest = { answerDialogOpen = false },
            title = { Text(stringResource(R.string.t_choose_the_correct_answer)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    // Exam questions number their options, so the choices are numbers too.
                    (if (isExamStar(question.questionId)) listOf("1", "2", "3", "4") else PERSIAN_LABELS).forEach { label ->
                        McqFilledTonalButton(
                            onClick = {
                                viewModel.setAnswerLabel(question, label)
                                answerDialogOpen = false
                                revealedId = keyOf(question)
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(label, style = MaterialTheme.typography.titleLarge) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                McqTextButton(onClick = { answerDialogOpen = false }) { Text(stringResource(R.string.t_not_now)) }
            },
        )
    }
}

@Composable
private fun GradeButton(label: String, selected: Boolean, modifier: Modifier, enabled: Boolean = true, icon: Int? = null, onClick: () -> Unit) {
    val padding = PaddingValues(horizontal = 4.dp)
    if (selected) {
        McqButton(onClick = onClick, enabled = enabled, contentPadding = padding, modifier = modifier.heightIn(min = 48.dp)) {
            if (icon != null) IconLabel(icon, label) else Text(label, maxLines = 1)
        }
    } else {
        McqFilledTonalButton(onClick = onClick, enabled = enabled, contentPadding = padding, modifier = modifier.heightIn(min = 48.dp)) {
            if (icon != null) IconLabel(icon, label) else Text(label, maxLines = 1)
        }
    }
}

@Composable
private fun JumpDialog(onDismiss: () -> Unit, onJump: (Int) -> Boolean) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    fun confirm() {
        val number = text.toIntOrNull()
        if (number != null && onJump(number)) {
            onDismiss()
        } else {
            error = true
        }
    }
    McqDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.study_jump_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { value ->
                    text = value.filter { it.isDigit() }.take(5)
                    error = false
                },
                singleLine = true,
                isError = error,
                label = { Text(stringResource(R.string.study_jump_label)) },
                supportingText = if (error) {
                    { Text(stringResource(R.string.study_jump_error)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = {
            McqTextButton(onClick = { confirm() }, enabled = text.isNotEmpty()) {
                Text(stringResource(R.string.study_go))
            }
        },
        dismissButton = {
            McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun QuestionPage(
    question: QuestionEntity,
    bookDir: File,
    isCurrent: Boolean,
    revealed: Boolean,
    questionTextSize: QuestionTextSize,
    topInset: Dp,
    bottomInset: Dp,
    onZoomed: (Boolean) -> Unit,
    onTap: () -> Unit,
    onIntegrityFix: () -> Unit,
    onOptionSelected: (String, Boolean) -> Unit,
    hasOptions: Boolean?,
    onHasOptions: (Boolean) -> Unit,
) {
    val scale = remember { mutableFloatStateOf(1f) }
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    // Twice the screen width keeps text sharp when zoomed without loading huge bitmaps.
    val decodeWidth = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1) * 2
    val isZoomed = scale.floatValue > 1f
    val hasMissingAnswer = question.answerLabel.isNullOrBlank() && question.answerImagePath == null
    val hasOptionProblem = com.mcqbooks.study.data.repo.reviewFlags(question.flagsJson)
        .any { it == "options<4" || it == "option_problem" }
    var integrityTonePlayed by rememberSaveable(question.bookId) { mutableStateOf(false) }

    LaunchedEffect(isCurrent, hasMissingAnswer, hasOptionProblem) {
        if (isCurrent && (hasMissingAnswer || hasOptionProblem) && !integrityTonePlayed) {
            integrityTonePlayed = true
            runCatching {
                val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 35)
                tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 110)
                kotlinx.coroutines.delay(150)
                tone.release()
            }
        }
    }

    LaunchedEffect(isCurrent, isZoomed) {
        if (isCurrent) onZoomed(isZoomed) else scale.floatValue = 1f
    }
    ZoomableColumn(
        scale = scale,
        vertical = vertical,
        horizontal = horizontal,
        onTap = onTap,
    ) {
        Spacer(Modifier.height(topInset))
        if (com.mcqbooks.study.data.repo.reviewFlags(question.flagsJson).isNotEmpty() && com.mcqbooks.study.data.importer.shouldShowCropWarning(question.imagePath)) {
            Surface(
                color = MaterialTheme.colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(Dimens.cornerSm),
                modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.sm),
            ) {
                Text(
                    text = stringResource(R.string.check_crop),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                )
            }
        }
        if (hasMissingAnswer || hasOptionProblem) {
            Surface(
                color = if (hasMissingAnswer) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = if (hasMissingAnswer) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                shape = RoundedCornerShape(Dimens.cornerSm),
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.sm, vertical = Dimens.xs).clickable(onClick = onIntegrityFix),
            ) {
                Text(
                    text = listOfNotNull(
                        if (hasMissingAnswer) stringResource(R.string.v_missing_answer) else null,
                        if (hasOptionProblem) stringResource(R.string.v_check_options) else null,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                )
            }
        }
        // Book images are never tinted or inverted: they always sit on white.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White),
        ) {
            val examQuestion = question.imagePath?.startsWith("exam_stars/") == true
            val textQuestion = question.imagePath
                ?.takeIf { (it.startsWith("images/text_") || examQuestion) && it.endsWith(".png") }
                ?.let { File(bookDir, it.removeSuffix(".png") + ".json") }
            val app = LocalContext.current.applicationContext as McqApp
            if (textQuestion != null && (examQuestion || textQuestion.isFile || File(bookDir, "questions_answers.json").isFile)) {
                TextQuestionContent(
                    sidecar = textQuestion,
                    questionId = question.questionId,
                    bookDir = bookDir,
                    textSize = questionTextSize,
                    number = question.number,
                    correctAnswerLabel = question.answerLabel,
                    answerRevealed = revealed,
                    onOptionSelected = onOptionSelected,
                    onHasOptions = onHasOptions,
                    // Exam questions starred by older versions have no text file, or one without options.
                    prepare = {
                        if (examQuestion) runCatching {
                            app.exams.question(question.questionId.removePrefix("exam_"))?.let { q ->
                                ExamStars(app.database, libraryDir(app), app.exams::image).repair(question, bookDir, q)
                            }
                        }
                    },
                    fallback = {
                        BookImage(
                            file = question.imagePath?.let { File(bookDir, it) },
                            decodeWidth = decodeWidth,
                            modifier = Modifier.heightIn(min = 120.dp),
                        )
                    },
                )
            } else {
                LaunchedEffect(question.questionId) { onHasOptions(false) }
                BookImage(
                    file = question.imagePath?.let { File(bookDir, it) },
                    decodeWidth = decodeWidth,
                    modifier = Modifier.heightIn(min = 120.dp),
                )
            }
        }
        val structuredTextQuestion = question.imagePath?.let { it.startsWith("images/text_") || it.startsWith("exam_stars/") } == true
        AnimatedVisibility(
            visible = revealed && !(structuredTextQuestion && hasOptions == true && !question.answerLabel.isNullOrBlank() && question.answerImagePath == null),
            enter = slideInVertically(spring<IntOffset>(stiffness = Spring.StiffnessMediumLow)) { it / 3 } +
                expandVertically(spring<IntSize>(stiffness = Spring.StiffnessMediumLow)) +
                fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            AnswerBlock(
                question = question,
                bookDir = bookDir,
                decodeWidth = decodeWidth,
                textSize = questionTextSize,
            )
        }
        Spacer(Modifier.height(bottomInset))
    }
}

@Composable
private fun AnswerBlock(
    question: QuestionEntity,
    bookDir: File,
    decodeWidth: Int,
    textSize: QuestionTextSize,
) {
    val answerImage = question.answerImagePath?.let { File(bookDir, it) }
    if (answerImage != null && answerImage.isFile) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Dimens.sm)
                .background(Color.White),
        ) {
            BookImage(file = answerImage, decodeWidth = decodeWidth)
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Dimens.md),
        ) {
            // The bar is listed but its file is gone: say so and fall back to the text.
            if (answerImage != null) BookImage(file = null, decodeWidth = decodeWidth)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(Dimens.corner),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = question.answerLabel ?: stringResource(R.string.v_no_answer_set),
                    style = (
                        if (question.answerLabel != null) {
                            MaterialTheme.typography.displayMedium
                        } else {
                            MaterialTheme.typography.titleMedium
                        }
                        ).copy(
                            textDirection = TextDirection.Content,
                            fontSize = textSize.answerSp().sp,
                            lineHeight = (textSize.answerSp() * 1.25f).sp,
                        ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Dimens.lg),
                )
            }
        }
    }
}
