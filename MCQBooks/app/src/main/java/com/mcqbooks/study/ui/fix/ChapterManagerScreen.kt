package com.mcqbooks.study.ui.fix

import com.mcqbooks.study.ui.common.McqFilledTonalButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.text.KeyboardOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mcqbooks.study.R
import com.mcqbooks.study.data.repo.ChapterStatus
import com.mcqbooks.study.data.repo.ChapterSummary
import com.mcqbooks.study.data.repo.QuestionRow
import com.mcqbooks.study.ui.study.BookImage
import com.mcqbooks.study.ui.study.ZoomableColumn
import com.mcqbooks.study.ui.theme.Dimens
import com.mcqbooks.study.ui.theme.status
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ChapterManagerScreen(
    bookId: Long,
    chapter: Int,
    onBack: () -> Unit,
    onOpenPage: (page: Int) -> Unit,
) {
    val vm: ChapterManagerViewModel = viewModel(key = "fix_chapter_${bookId}_$chapter")
    LaunchedEffect(bookId, chapter) { vm.bind(bookId, chapter) }

    val summary by vm.summary.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val bookDir by vm.bookDir.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val widthPx = screenWidthPx()
    val undoLabel = stringResource(R.string.fix_undo)

    var showTotal by remember { mutableStateOf(false) }
    var zoomRow by remember { mutableStateOf<QuestionRow?>(null) }
    var deleteRow by remember { mutableStateOf<QuestionRow?>(null) }
    var removedOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(vm) { vm.errors.collect { snackbar.showSnackbar(it) } }

    val all = rows.orEmpty()
    val active = all.filter { !it.removed }
    val removed = all.filter { it.removed }
    val flaggedCount = active.count { it.flags.isNotEmpty() }
    val noAnswerCount = active.count { it.answerLabel.isNullOrBlank() }
    val shown = when (filter) {
        QuestionFilter.ALL -> active
        QuestionFilter.FLAGGED -> active.filter { it.flags.isNotEmpty() }
        QuestionFilter.NO_ANSWER -> active.filter { it.answerLabel.isNullOrBlank() }
    }
    val firstPage = summary?.firstPage ?: active.firstOrNull { it.page != null }?.page

    val requestRemove: (QuestionRow) -> Unit = { row ->
        vm.remove(row.questionId)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.fix_removed_toast, row.number),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) vm.restore(row.questionId)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            ManagerTopBar(
                title = chapterTitle(chapter),
                onBack = onBack,
                onOpenPages = if (firstPage != null) ({ onOpenPage(firstPage) }) else null,
            )
            CounterHeader(
                summary = summary,
                detectedFallback = active.size,
                onClick = { showTotal = true },
            )
            Spacer(Modifier.height(Dimens.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.md),
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                FixFilterChip(
                    selected = filter == QuestionFilter.ALL,
                    label = stringResource(R.string.fix_filter_all, active.size),
                    onClick = { vm.setFilter(QuestionFilter.ALL) },
                )
                FixFilterChip(
                    selected = filter == QuestionFilter.FLAGGED,
                    label = stringResource(R.string.fix_filter_flagged, flaggedCount),
                    onClick = { vm.setFilter(QuestionFilter.FLAGGED) },
                )
                FixFilterChip(
                    selected = filter == QuestionFilter.NO_ANSWER,
                    label = stringResource(R.string.fix_filter_no_answer, noAnswerCount),
                    onClick = { vm.setFilter(QuestionFilter.NO_ANSWER) },
                )
            }

            if (rows == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = Dimens.md,
                        end = Dimens.md,
                        top = Dimens.md,
                        bottom = Dimens.xl,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Dimens.md),
                ) {
                    if (shown.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = stringResource(
                                    if (active.isEmpty()) R.string.fix_empty_chapter else R.string.fix_empty_filter,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = Dimens.lg, horizontal = Dimens.sm),
                            )
                        }
                    }
                    items(shown, key = { "q_" + it.questionId }) { row ->
                        SwipeToRemove(
                            onRemove = { requestRemove(row) },
                            modifier = Modifier.animateItem(),
                        ) {
                            QuestionCard(
                                row = row,
                                bookDir = bookDir,
                                decodeWidth = widthPx,
                                onZoom = { zoomRow = row },
                                onRemove = { requestRemove(row) },
                                onOpenPage = row.page?.let { page -> { onOpenPage(page) } },
                                onSetAnswer = { label -> vm.setAnswer(row.questionId, label) },
                            )
                        }
                    }
                    if (removed.isNotEmpty()) {
                        item(key = "removed_header") {
                            RemovedHeader(
                                count = removed.size,
                                open = removedOpen,
                                onToggle = { removedOpen = !removedOpen },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        if (removedOpen) {
                            items(removed, key = { "r_" + it.questionId }) { row ->
                                RemovedCard(
                                    row = row,
                                    bookDir = bookDir,
                                    onZoom = { zoomRow = row },
                                    onRestore = { vm.restore(row.questionId) },
                                    onDeleteForever = if (row.manual) ({ deleteRow = row }) else null,
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTotal) {
        TotalDialog(
            current = summary?.actual,
            verified = summary?.forcedVerified == true,
            onSave = { value ->
                vm.setActual(value)
                showTotal = false
            },
            onVerifiedChange = { vm.setVerified(it) },
            onDismiss = { showTotal = false },
        )
    }

    zoomRow?.let { row ->
        ZoomDialog(
            file = resolveFile(bookDir, row.imagePath),
            decodeWidth = min(widthPx * 3, 3000),
            onDismiss = { zoomRow = null },
        )
    }

    deleteRow?.let { row ->
        McqDialog(
            onDismissRequest = { deleteRow = null },
            title = { Text(stringResource(R.string.fix_delete_title)) },
            text = { Text(stringResource(R.string.fix_delete_message)) },
            confirmButton = {
                McqTextButton(onClick = {
                    vm.deleteForever(row.questionId)
                    deleteRow = null
                }) {
                    Text(stringResource(R.string.fix_delete_forever), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                McqTextButton(onClick = { deleteRow = null }) { Text(stringResource(R.string.fix_cancel)) }
            },
        )
    }
}

@Composable
private fun ManagerTopBar(title: String, onBack: () -> Unit, onOpenPages: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.xs, vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FixBackButton(onBack)
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = Dimens.sm),
        )
        if (onOpenPages != null) {
            FixIconButton(R.drawable.ic_fix_page, stringResource(R.string.fix_open_pages), onOpenPages)
        }
    }
}

private class HeaderLook(val container: Color, val content: Color, val icon: Int, val text: String)

@Composable
private fun CounterHeader(
    summary: ChapterSummary?,
    detectedFallback: Int,
    onClick: () -> Unit,
) {
    val detected = summary?.detected ?: detectedFallback
    val actual = summary?.actual
    val status = summary?.status ?: ChapterStatus.NO_TOTAL
    val verified = summary?.forcedVerified == true || status == ChapterStatus.MATCH
    val colors = MaterialTheme.status
    val scheme = MaterialTheme.colorScheme
    val diff = summary?.diff ?: 0

    val look = when {
        verified -> HeaderLook(
            colors.successContainer,
            colors.onSuccessContainer,
            R.drawable.ic_fix_check,
            stringResource(
                if (status == ChapterStatus.MATCH) R.string.fix_status_match else R.string.fix_status_verified,
            ),
        )
        status == ChapterStatus.MISSING -> HeaderLook(
            colors.warningContainer,
            colors.onWarningContainer,
            R.drawable.ic_fix_warning,
            stringResource(R.string.fix_status_missing, abs(diff)),
        )
        status == ChapterStatus.EXTRA -> HeaderLook(
            colors.dangerContainer,
            colors.onDangerContainer,
            R.drawable.ic_fix_error,
            stringResource(R.string.fix_status_extra, abs(diff)),
        )
        else -> HeaderLook(
            scheme.surfaceContainerHigh,
            scheme.onSurface,
            R.drawable.ic_fix_edit,
            stringResource(R.string.fix_status_no_total),
        )
    }

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Dimens.md),
        shape = RoundedCornerShape(Dimens.corner),
        color = look.container,
        contentColor = look.content,
    ) {
        Column(
            modifier = Modifier.padding(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.fix_detected), style = MaterialTheme.typography.labelLarge)
                    AnimatedCount(detected, MaterialTheme.typography.displaySmall)
                }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.fix_in_book), style = MaterialTheme.typography.labelLarge)
                    if (actual != null) {
                        AnimatedCount(actual, MaterialTheme.typography.displaySmall)
                    } else {
                        Text("–", style = MaterialTheme.typography.displaySmall)
                    }
                }
                FixIcon(R.drawable.ic_fix_edit, null, Modifier.size(20.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                FixIcon(look.icon, null, Modifier.size(20.dp))
                Text(look.text, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun FixFilterChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) {
            { FixIcon(R.drawable.ic_fix_check, null, Modifier.size(18.dp)) }
        } else {
            null
        },
    )
}

/** Drag a card sideways far enough to remove it. The trash button does the same. */
@Composable
private fun SwipeToRemove(
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableIntStateOf(1) }
    val progress = min(1f, abs(offset.value) / (width * 0.4f))

    Box(modifier = modifier.onSizeChanged { width = it.width.coerceAtLeast(1) }) {
        Row(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(Dimens.corner))
                .background(MaterialTheme.status.dangerContainer)
                .padding(horizontal = Dimens.lg)
                .alpha(progress),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FixIcon(R.drawable.ic_fix_trash, null, tint = MaterialTheme.status.onDangerContainer)
            FixIcon(R.drawable.ic_fix_trash, null, tint = MaterialTheme.status.onDangerContainer)
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            scope.launch {
                                val current = offset.value
                                if (abs(current) > width * 0.4f) {
                                    val target = if (current > 0f) width * 1.1f else -width * 1.1f
                                    offset.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow))
                                    onRemove()
                                    // If the removal failed the card is still here: bring it back.
                                    delay(800)
                                    offset.snapTo(0f)
                                } else {
                                    offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
                        },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            scope.launch { offset.snapTo(offset.value + amount) }
                        },
                    )
                },
        ) {
            content()
        }
    }
}

@Composable
private fun NumberBadge(number: Int) {
    val description = if (number > 0) stringResource(R.string.fix_number_desc, number) else ""
    Surface(
        modifier = Modifier.semantics { contentDescription = description },
        shape = RoundedCornerShape(Dimens.cornerSm),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (number > 0) {
                AnimatedCount(number, MaterialTheme.typography.headlineSmall)
            } else {
                Text("–", style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}

@Composable
private fun QuestionCard(
    row: QuestionRow,
    bookDir: File?,
    decodeWidth: Int,
    onZoom: () -> Unit,
    onRemove: () -> Unit,
    onOpenPage: (() -> Unit)?,
    onSetAnswer: (String?) -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val answer = row.answerLabel
    val hasAnswer = !answer.isNullOrBlank()
    val letters = fixLetters()
    val colors = MaterialTheme.status
    val scheme = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(Dimens.corner),
        color = scheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NumberBadge(row.number)
                Spacer(Modifier.weight(1f))
                if (onOpenPage != null) {
                    FixIconButton(R.drawable.ic_fix_page, stringResource(R.string.fix_show_page), onOpenPage)
                }
                FixIconButton(R.drawable.ic_fix_trash, stringResource(R.string.fix_remove), onRemove)
            }

            if (row.manual || row.flags.isNotEmpty() || hasAnswer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (row.manual) {
                        InfoChip(
                            text = stringResource(R.string.fix_added_by_you),
                            container = scheme.tertiaryContainer,
                            content = scheme.onTertiaryContainer,
                            icon = R.drawable.ic_fix_add,
                        )
                    }
                    row.flags.forEach { flag ->
                        InfoChip(
                            text = flag,
                            container = colors.warningContainer,
                            content = colors.onWarningContainer,
                            icon = R.drawable.ic_fix_warning,
                        )
                    }
                    if (hasAnswer) {
                        InfoChip(
                            text = stringResource(R.string.fix_answer_chip, answer.orEmpty()),
                            container = scheme.secondaryContainer,
                            content = scheme.onSecondaryContainer,
                            icon = R.drawable.ic_fix_edit,
                            onClick = { editing = !editing },
                        )
                    }
                }
            }

            WhiteImage(
                file = resolveFile(bookDir, row.imagePath),
                decodeWidth = decodeWidth,
                onClick = onZoom,
                description = stringResource(R.string.fix_zoom_desc),
            )

            AnimatedVisibility(visible = !hasAnswer || editing) {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    Text(
                        text = stringResource(if (hasAnswer) R.string.fix_answer_change else R.string.fix_answer_pick),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        letters.forEach { letter ->
                            LetterChip(
                                letter = letter,
                                selected = answer == letter,
                                onClick = {
                                    onSetAnswer(letter)
                                    editing = false
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (hasAnswer) {
                        McqTextButton(onClick = {
                            onSetAnswer(null)
                            editing = false
                        }) {
                            Text(stringResource(R.string.fix_answer_clear))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemovedHeader(count: Int, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val angle by animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "removedChevron",
    )
    Surface(
        onClick = onToggle,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.corner),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .defaultMinSize(minHeight = 56.dp)
                .padding(horizontal = Dimens.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.fix_removed_section, count),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            FixIcon(R.drawable.ic_fix_expand, null, Modifier.rotate(angle))
        }
    }
}

@Composable
private fun RemovedCard(
    row: QuestionRow,
    bookDir: File?,
    onZoom: () -> Unit,
    onRestore: () -> Unit,
    onDeleteForever: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.corner),
        color = scheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(Dimens.md),
            horizontalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            WhiteImage(
                file = resolveFile(bookDir, row.imagePath),
                decodeWidth = 400,
                modifier = Modifier
                    .width(112.dp)
                    .heightIn(max = 112.dp),
                onClick = onZoom,
                description = stringResource(R.string.fix_zoom_desc),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                ) {
                    InfoChip(
                        text = stringResource(R.string.fix_removed_label),
                        container = MaterialTheme.status.dangerContainer,
                        content = MaterialTheme.status.onDangerContainer,
                        icon = R.drawable.ic_fix_trash,
                    )
                    if (row.manual) {
                        InfoChip(
                            text = stringResource(R.string.fix_added_by_you),
                            container = scheme.tertiaryContainer,
                            content = scheme.onTertiaryContainer,
                            icon = R.drawable.ic_fix_add,
                        )
                    }
                }
                McqFilledTonalButton(onClick = onRestore) {
                    FixIcon(R.drawable.ic_fix_undo, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(Dimens.sm))
                    Text(stringResource(R.string.fix_restore))
                }
                if (onDeleteForever != null) {
                    McqTextButton(onClick = onDeleteForever) {
                        Text(stringResource(R.string.fix_delete_forever), color = scheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalDialog(
    current: Int?,
    verified: Boolean,
    onSave: (Int?) -> Unit,
    onVerifiedChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    val parsed = text.toIntOrNull()
    val valid = text.isEmpty() || parsed != null
    McqDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fix_total_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.md)) {
                Text(
                    text = stringResource(R.string.fix_total_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { input -> text = input.filter { it.isDigit() }.take(4) },
                    label = { Text(stringResource(R.string.fix_total_label)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.fix_verified_switch),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = stringResource(R.string.fix_verified_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = verified, onCheckedChange = onVerifiedChange)
                }
            }
        },
        confirmButton = {
            McqTextButton(
                onClick = { onSave(if (text.isEmpty()) null else parsed) },
                enabled = valid,
            ) {
                Text(stringResource(R.string.fix_save))
            }
        },
        dismissButton = {
            McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.fix_cancel)) }
        },
    )
}

/** Full-screen image with pinch and double-tap zoom. */
@Composable
private fun ZoomDialog(file: File?, decodeWidth: Int, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
            Box(Modifier.fillMaxSize()) {
                val scale = remember { mutableFloatStateOf(1f) }
                val vertical = rememberScrollState()
                val horizontal = rememberScrollState()
                ZoomableColumn(
                    scale = scale,
                    vertical = vertical,
                    horizontal = horizontal,
                    modifier = Modifier.background(Color.White),
                ) {
                    BookImage(file = file, decodeWidth = decodeWidth)
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .safeDrawingPadding()
                        .padding(Dimens.sm),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    FixIconButton(R.drawable.ic_fix_close, stringResource(R.string.fix_close), onDismiss)
                }
            }
        }
    }
}
