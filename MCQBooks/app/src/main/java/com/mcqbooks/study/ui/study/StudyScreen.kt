package com.mcqbooks.study.ui.study

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.ui.text.font.FontFamily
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
) {
    LaunchedEffect(bookId, sessionKey) { viewModel.open(bookId, sessionKey) }
    LaunchedEffect(bookId) { bookViewModel.open(bookId) }
    val bookChapters by bookViewModel.chapters.collectAsStateWithLifecycle()
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    val keepOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    val hapticsOn by viewModel.haptics.collectAsStateWithLifecycle()
    val questionTextSize by viewModel.questionTextSize.collectAsStateWithLifecycle()
    val thump = rememberThump(hapticsOn)

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pendingJump by remember { mutableStateOf<String?>(null) }
    val removedText = stringResource(R.string.study_removed)
    val undoText = stringResource(R.string.study_undo)

    // Lives here, not in the pager, so the Undo bar survives when the last question is removed.

    val onStarToggle: (QuestionEntity) -> Unit = { question ->
        thump()
        val wasStarred = question.starred
        viewModel.toggleStar(question)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = if (wasStarred) "Unstarred" else "Starred",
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
        val state = loaded
        if (state != null) {
            if (keepOn) KeepScreenOn()
            if (state.items.isEmpty()) {
                EmptySession(onBack)
            } else {
                StudyPager(
                    viewModel = viewModel,
                    bookViewModel = bookViewModel,
                    bookId = bookId,
                    chapters = bookChapters?.takeIf { it.bookId == bookId }?.list.orEmpty(),
                    state = state,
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
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 96.dp),
        )
    }
}

@Composable
private fun EmptySession(onBack: () -> Unit) {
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
            text = stringResource(R.string.session_empty),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.sm))
        Text(
            text = "No questions match this session. Try another round, clear filters, or pick different chapters.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Dimens.md))
        FilledTonalButton(onClick = onBack, modifier = Modifier.heightIn(min = 52.dp)) {
            Text(stringResource(R.string.back))
        }
    }
}

@Composable
private fun StudyPager(
    viewModel: StudyViewModel,
    bookViewModel: BookViewModel,
    bookId: Long,
    chapters: List<com.mcqbooks.study.data.repo.ChapterSummary>,
    state: StudyState,
    onBack: () -> Unit,
    onRemove: (QuestionEntity) -> Unit,
    onStarToggle: (QuestionEntity) -> Unit,
    onMessage: (String) -> Unit,
    pendingJump: String?,
    questionTextSize: QuestionTextSize,
    onJumpHandled: () -> Unit,
) {
    val items = state.items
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
    var starAtBottom by rememberSaveable { mutableStateOf(false) }
    var integrityEditorQuestionId by rememberSaveable { mutableStateOf<String?>(null) }
    // Study controls are persistent: never auto-hide them after inactivity or a tap.
    val showChrome = true
    val revealed = revealedId == question.questionId
    // Whether each composed question has options to tap; unknown while its text loads.
    val tappable = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(pagerState.settledPage) {
        viewModel.onPage(pagerState.settledPage)
    }
    LaunchedEffect(question.questionId) {
        // Showing or swiping to a question never counts it; only answering does.
        if (revealedId != question.questionId) revealedId = null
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

    val progress by animateFloatAsState(
        targetValue = (page + 1f) / items.size,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "progress",
    )
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 68.dp
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp
    val starLabel = stringResource(if (question.starred) R.string.unstar else R.string.star)

    Box(Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            // Composes the neighbours too, which preloads the next question's image.
            beyondViewportPageCount = 1,
            userScrollEnabled = !zoomed,
            key = { items[it].questionId },
            modifier = Modifier.fillMaxSize(),
        ) { index ->
            val item = items[index]
            QuestionPage(
                question = item,
                bookDir = state.bookDir,
                isCurrent = index == pagerState.currentPage,
                revealed = revealedId == item.questionId,
                questionTextSize = questionTextSize,
                topInset = topInset,
                bottomInset = bottomInset,
                onZoomed = { zoomed = it },
                onTap = {},
                onIntegrityFix = { integrityEditorQuestionId = item.questionId },
                hasOptions = tappable[item.questionId],
                onHasOptions = { tappable[item.questionId] = it },
                onShowAnswer = {
                    viewModel.markAnswered(item)
                    revealedId = item.questionId
                },
                onOptionSelected = { label, correct ->
                    viewModel.markAnswered(item)
                    revealedId = item.questionId
                    if (correct) {
                        scope.launch {
                            kotlinx.coroutines.delay(650)
                            if (pagerState.currentPage == index) {
                                val chapterFinished = index == items.lastIndex || items[index + 1].chapter != item.chapter
                                if (chapterFinished) {
                                    onBack()
                                } else {
                                    pagerState.animateScrollToPage(index + 1)
                                }
                            }
                        }
                    }
                },
            )
        }

        integrityEditorQuestionId?.let { questionId ->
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
        // Top: thin progress line, quiet counter, and the buttons that fade with the chrome.
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { bookProgress.coerceIn(0f, 1f) }, modifier = Modifier.size(42.dp), strokeWidth = 2.dp, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) { BackButton(onBack) }
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = Dimens.md - 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnimatedContent(
                                targetState = page + 1,
                                transitionSpec = { fadeIn(spring()) togetherWith fadeOut(spring()) },
                                label = "counter",
                            ) { number ->
                                Text(
                                    text = stringResource(R.string.position, number, items.size),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            AnimatedVisibility(visible = showChrome) {
                                val starredLeft = items.count { it.starred }
                                Text(
                                    text = "  ·  R${state.roundNumber}  ·  Ch ${question.chapter}  ·  ★$starredLeft",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                if (!starAtBottom) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    this@Row.AnimatedVisibility(visible = showChrome, enter = fadeIn(), exit = fadeOut()) {
                        ChromeCircle {
                            IconButton(
                                onClick = { onStarToggle(question) },
                                modifier = Modifier.size(52.dp),
                            ) {
                                AnimatedContent(
                                    targetState = question.starred,
                                    transitionSpec = {
                                        (scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith
                                            (scaleOut() + fadeOut())
                                    },
                                    label = "star",
                                ) { starred ->
                                    Icon(
                                        painter = painterResource(
                                            if (starred) R.drawable.ic_study_star_filled else R.drawable.ic_study_star_outline,
                                        ),
                                        contentDescription = starLabel,
                                        tint = if (starred) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    this@Row.AnimatedVisibility(visible = showChrome || menuOpen, enter = fadeIn(), exit = fadeOut()) {
                        ChromeCircle {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_study_more),
                                    contentDescription = stringResource(R.string.study_more),
                                )
                            }
                        }
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(if (starAtBottom) "Move star button to top" else "Move star button to bottom") },
                            onClick = { starAtBottom = !starAtBottom; menuOpen = false },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.study_jump)) },
                            onClick = {
                                menuOpen = false
                                jumpOpen = true
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Set / correct answer") },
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
        }

        if (starAtBottom) {
            Box(
                modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = Dimens.md, bottom = Dimens.lg),
            ) {
                ChromeCircle {
                    IconButton(onClick = { thump(); viewModel.toggleStar(question) }) {
                        Icon(
                            painter = painterResource(if (question.starred) R.drawable.ic_study_star_filled else R.drawable.ic_study_star_outline),
                            contentDescription = starLabel,
                            tint = if (question.starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Fixed upper-right navigation controls.
        AnimatedVisibility(
            visible = showChrome,
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 52.dp, end = Dimens.sm),
            enter = slideInVertically(spring(stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            Surface(
                shape = RoundedCornerShape(Dimens.corner),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .padding(horizontal = Dimens.xs, vertical = Dimens.xs),
            ) {
                Row(
                    modifier = Modifier.padding(Dimens.sm),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            tick()
                            scope.launch { pagerState.animateScrollToPage(page - 1) }
                        },
                        enabled = page > 0,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_study_prev),
                            contentDescription = stringResource(R.string.previous),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            tick()
                            scope.launch { pagerState.animateScrollToPage(page + 1) }
                        },
                        enabled = page < items.lastIndex,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_study_next),
                            contentDescription = stringResource(R.string.next),
                        )
                    }
                }
            }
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
        AlertDialog(
            onDismissRequest = { answerDialogOpen = false },
            shape = RoundedCornerShape(Dimens.corner),
            title = { Text("Choose the correct answer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    listOf("الف", "ب", "ج", "د").forEach { label ->
                        FilledTonalButton(
                            onClick = {
                                viewModel.setAnswerLabel(question, label)
                                answerDialogOpen = false
                                revealedId = question.questionId
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text(label, style = MaterialTheme.typography.titleLarge) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { answerDialogOpen = false }) { Text("Not now") }
            },
        )
    }
}

/** A round tonal backing so a button stays readable over a white page image. */
@Composable
private fun ChromeCircle(content: @Composable () -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        content = content,
    )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Dimens.corner),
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
            TextButton(onClick = { confirm() }, enabled = text.isNotEmpty()) {
                Text(stringResource(R.string.study_go))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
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
    onShowAnswer: () -> Unit,
) {
    val scale = remember { mutableFloatStateOf(1f) }
    val vertical = rememberScrollState()
    val horizontal = rememberScrollState()
    // Twice the screen width keeps text sharp when zoomed without loading huge bitmaps.
    val decodeWidth = LocalWindowInfo.current.containerSize.width.coerceAtLeast(1) * 2
    val isZoomed = scale.floatValue > 1f
    val hasMissingAnswer = question.answerLabel.isNullOrBlank() && question.answerImagePath == null
    val hasOptionProblem = question.flagsJson.contains("options<4") || question.flagsJson.contains("option_problem")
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
        if (question.flagsJson != "[]" && com.mcqbooks.study.data.importer.shouldShowCropWarning(question.imagePath)) {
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
                        if (hasMissingAnswer) "Missing answer" else null,
                        if (hasOptionProblem) "Check options" else null,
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
            val textQuestion = question.imagePath?.takeIf { it.startsWith("images/text_") && it.endsWith(".png") }
                ?.let { File(bookDir, it.removeSuffix(".png") + ".json") }
            if (textQuestion != null && (textQuestion.isFile || File(bookDir, "questions_answers.json").isFile)) {
                TextQuestionContent(
                    sidecar = textQuestion,
                    questionId = question.questionId,
                    bookDir = bookDir,
                    textSize = questionTextSize,
                    correctAnswerLabel = question.answerLabel,
                    answerRevealed = revealed,
                    onOptionSelected = onOptionSelected,
                    onHasOptions = onHasOptions,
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
        if (hasOptions == false && !revealed) {
            Button(
                onClick = onShowAnswer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.md, vertical = Dimens.sm).heightIn(min = 52.dp),
            ) { Text("Show answer") }
        }
        val structuredTextQuestion = question.imagePath?.startsWith("images/text_") == true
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
                    text = question.answerLabel ?: "No answer set",
                    style = (
                        if (question.answerLabel != null) {
                            MaterialTheme.typography.displayMedium
                        } else {
                            MaterialTheme.typography.titleMedium
                        }
                        ).copy(
                            textDirection = TextDirection.Content,
                            fontFamily = FontFamily.SansSerif,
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
