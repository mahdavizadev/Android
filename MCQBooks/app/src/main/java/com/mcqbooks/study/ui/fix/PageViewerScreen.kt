package com.mcqbooks.study.ui.fix

import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqFilledTonalButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.SoftProgress
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.theme.Dimens
import com.mcqbooks.study.ui.theme.status

private typealias VmUi = PageViewerViewModel.UiState

@Composable
fun PageViewerScreen(
    bookId: Long,
    startPage: Int,
    onBack: () -> Unit,
) {
    val vm: PageViewerViewModel = viewModel(key = "fix_pages_$bookId")
    LaunchedEffect(bookId) { vm.start(bookId, startPage) }

    val ui by vm.ui.collectAsStateWithLifecycle()
    val rows by vm.rows.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var showJump by remember { mutableStateOf(false) }
    LaunchedEffect(vm) { vm.events.collect { snackbar.showSnackbar(it) } }

    BackHandler(enabled = ui.step != PageViewerViewModel.Step.NONE) { vm.stepBack() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.attachPdf(uri)
    }

    val ready = ui.phase == PageViewerViewModel.Phase.READY
    val viewState = remember(ui.page) { PageViewState() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (ready) {
                ViewerBottomBar(
                    ui = ui,
                    onPrev = { vm.goToPage(ui.page - 1) },
                    onNext = { vm.goToPage(ui.page + 1) },
                    onJump = { showJump = true },
                    onCancel = { vm.cancelAdd() },
                    onStepBack = { vm.stepBack() },
                    onNextStep = { vm.nextStep() },
                    onPickLetter = { vm.pickLetter(it) },
                    onRedo = { vm.redo() },
                    onSave = { vm.save() },
                )
            }
        },
        floatingActionButton = {
            if (ready && ui.step == PageViewerViewModel.Step.NONE && ui.bitmap != null) {
                ExtendedFloatingActionButton(
                    onClick = { vm.startAdd() },
                    icon = { FixIcon(R.drawable.ic_fix_add, null) },
                    text = { Text(stringResource(R.string.fix_add_question)) },
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            ViewerTopBar(
                title = if (ready) chapterTitle(ui.chapter) else stringResource(R.string.fix_pages_title),
                onBack = onBack,
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when (ui.phase) {
                    PageViewerViewModel.Phase.LOADING -> CenterBox { CircularProgressIndicator() }
                    PageViewerViewModel.Phase.NOT_FOUND -> CenterBox {
                        Text(
                            text = stringResource(R.string.fix_book_missing),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                    PageViewerViewModel.Phase.NO_SOURCE -> NoSourcePanel(
                        attach = ui.attach,
                        onPick = { picker.launch(arrayOf("application/pdf")) },
                        onDismissError = { vm.dismissAttachError() },
                    )
                    PageViewerViewModel.Phase.READY -> {
                        if (ui.step == PageViewerViewModel.Step.PREVIEW) {
                            PreviewPanel(ui = ui, onPickLetter = { vm.pickLetter(it) })
                        } else {
                            val step = ui.step
                            val editing = step == PageViewerViewModel.Step.QUESTION ||
                                step == PageViewerViewModel.Step.ANSWER
                            PageCanvas(
                                state = viewState,
                                bitmap = ui.bitmap,
                                rows = rows,
                                editBox = when (step) {
                                    PageViewerViewModel.Step.QUESTION -> ui.questionBox
                                    PageViewerViewModel.Step.ANSWER -> ui.answerBox
                                    else -> null
                                },
                                lockedBox = if (step == PageViewerViewModel.Step.ANSWER) ui.questionBox else null,
                                editable = editing && ui.bitmap != null,
                                onEditBox = { vm.setBox(it) },
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (ui.bitmap == null) {
                                CenterBox {
                                    if (ui.pageError) {
                                        Text(
                                            text = stringResource(R.string.fix_render_failed),
                                            color = MaterialTheme.colorScheme.error,
                                            textAlign = TextAlign.Center,
                                        )
                                    } else {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
                                        ) {
                                            CircularProgressIndicator()
                                            Text(
                                                text = stringResource(R.string.fix_page_loading),
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showJump && ready) {
        JumpDialog(
            pageCount = ui.pageCount,
            current = ui.page,
            onGo = { oneBased ->
                vm.goToPage(oneBased - 1)
                showJump = false
            },
            onDismiss = { showJump = false },
        )
    }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.lg),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ViewerTopBar(title: String, onBack: () -> Unit) {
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
    }
}

@Composable
private fun ViewerBottomBar(
    ui: VmUi,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onJump: () -> Unit,
    onCancel: () -> Unit,
    onStepBack: () -> Unit,
    onNextStep: () -> Unit,
    onPickLetter: (String) -> Unit,
    onRedo: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(topStart = Dimens.corner, topEnd = Dimens.corner),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            when (ui.step) {
                PageViewerViewModel.Step.NONE -> {
                    LegendRow()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FixIconButton(
                            R.drawable.ic_fix_prev,
                            stringResource(R.string.fix_page_prev),
                            onPrev,
                            enabled = ui.page > 0,
                        )
                        McqFilledTonalButton(
                            onClick = onJump,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(R.string.fix_page_of, ui.page + 1, ui.pageCount))
                        }
                        FixIconButton(
                            R.drawable.ic_fix_next,
                            stringResource(R.string.fix_page_next),
                            onNext,
                            enabled = ui.page < ui.pageCount - 1,
                        )
                    }
                }
                PageViewerViewModel.Step.QUESTION -> {
                    StepHeader(
                        number = 1,
                        title = stringResource(R.string.fix_step1_title),
                        hint = stringResource(R.string.fix_step1_hint),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        McqTextButton(onClick = onCancel) { Text(stringResource(R.string.fix_cancel)) }
                        Spacer(Modifier.weight(1f))
                        McqButton(
                            onClick = onNextStep,
                            enabled = ui.questionBox?.isUsable() == true,
                        ) {
                            Text(stringResource(R.string.fix_next))
                        }
                    }
                }
                PageViewerViewModel.Step.ANSWER -> {
                    val letters = fixLetters()
                    val hasAnswer = ui.letter != null || ui.answerBox?.isUsable() == true
                    StepHeader(
                        number = 2,
                        title = stringResource(R.string.fix_step2_title),
                        hint = stringResource(R.string.fix_step2_hint),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        letters.forEach { letter ->
                            LetterChip(
                                letter = letter,
                                selected = ui.letter == letter,
                                onClick = { onPickLetter(letter) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        McqTextButton(onClick = onStepBack) { Text(stringResource(R.string.fix_step_back)) }
                        Spacer(Modifier.weight(1f))
                        McqButton(onClick = onNextStep) {
                            Text(stringResource(if (hasAnswer) R.string.fix_next else R.string.fix_skip))
                        }
                    }
                }
                PageViewerViewModel.Step.PREVIEW -> {
                    val preview = ui.preview
                    val canSave = preview?.cut != null && !preview.conflict && !ui.saving
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    ) {
                        McqOutlinedButton(
                            onClick = onRedo,
                            enabled = !ui.saving,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(R.string.fix_redo))
                        }
                        McqButton(
                            onClick = onSave,
                            enabled = canSave,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (ui.saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(stringResource(R.string.fix_save_question))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepHeader(number: Int, title: String, hint: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        Text(
            text = stringResource(R.string.fix_step_of, number),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LegendRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Dimens.md, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegendItem(BoxNormalColor, stringResource(R.string.fix_legend_normal))
        LegendItem(BoxFlaggedColor, stringResource(R.string.fix_legend_flagged))
        LegendItem(BoxRemovedColor, stringResource(R.string.fix_legend_removed))
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier
                .size(14.dp)
                .background(color.copy(alpha = 0.25f), RoundedCornerShape(3.dp))
                .border(2.dp, color, RoundedCornerShape(3.dp)),
        )
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun PreviewPanel(ui: VmUi, onPickLetter: (String) -> Unit) {
    val widthPx = screenWidthPx()
    val letters = fixLetters()
    val scheme = MaterialTheme.colorScheme
    val preview = ui.preview
    val cut = preview?.cut
    val error = preview?.error

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Dimens.md),
        verticalArrangement = Arrangement.spacedBy(Dimens.md),
    ) {
        StepHeader(
            number = 3,
            title = stringResource(R.string.fix_step3_title),
            hint = "",
        )
        when {
            preview == null || preview.loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Dimens.lg),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.md, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.fix_cutting), style = MaterialTheme.typography.bodyLarge)
                }
            }
            error != null -> {
                Text(
                    text = stringResource(R.string.fix_cut_failed, error),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.error,
                )
            }
            cut != null -> {
                WhiteImage(
                    file = resolveFile(ui.bookDir, cut.imagePath),
                    decodeWidth = widthPx,
                )
                val label = ui.letter ?: cut.answerLabel
                Text(
                    text = if (label == null) {
                        stringResource(R.string.fix_preview_no_answer)
                    } else {
                        stringResource(R.string.fix_preview_answer)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    letters.forEach { letter ->
                        LetterChip(
                            letter = letter,
                            selected = label == letter,
                            onClick = { onPickLetter(letter) },
                            modifier = Modifier.weight(1f),
                            enabled = !ui.saving,
                        )
                    }
                }
                if (cut.answerImagePath != null) {
                    WhiteImage(
                        file = resolveFile(ui.bookDir, cut.answerImagePath),
                        decodeWidth = widthPx,
                    )
                }
                if (preview.conflict) {
                    InfoChip(
                        text = stringResource(R.string.fix_conflict),
                        container = MaterialTheme.status.dangerContainer,
                        content = MaterialTheme.status.onDangerContainer,
                        icon = R.drawable.ic_fix_error,
                    )
                }
            }
        }
    }
}

@Composable
private fun NoSourcePanel(
    attach: PageViewerViewModel.Attach,
    onPick: () -> Unit,
    onDismissError: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(Dimens.md),
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(Dimens.corner),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column(
                modifier = Modifier.padding(Dimens.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.md),
            ) {
                FixIcon(
                    R.drawable.ic_fix_page,
                    null,
                    Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.fix_no_source_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.fix_no_source_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                when {
                    attach.requested -> {
                        if (attach.pageCount > 0) {
                            val fraction = attach.page.toFloat() / attach.pageCount.toFloat()
                            SoftProgress(fraction.coerceIn(0f, 1f), Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(R.string.fix_attach_running, attach.page, attach.pageCount),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text(
                                text = stringResource(R.string.fix_attach_starting),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    attach.failure != null -> {
                        Text(
                            text = stringResource(R.string.fix_attach_failed, attach.failure),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        McqTextButton(onClick = onDismissError) { Text(stringResource(R.string.fix_retry)) }
                        McqButton(onClick = onPick) { Text(stringResource(R.string.fix_add_pdf)) }
                    }
                    else -> {
                        McqButton(onClick = onPick) { Text(stringResource(R.string.fix_add_pdf)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun JumpDialog(
    pageCount: Int,
    current: Int,
    onGo: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf((current + 1).toString()) }
    val value = text.toIntOrNull()
    val valid = value != null && value in 1..pageCount
    McqDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.fix_jump_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it.isDigit() }.take(5) },
                label = { Text(stringResource(R.string.fix_jump_label, pageCount)) },
                singleLine = true,
                isError = text.isNotEmpty() && !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            McqTextButton(
                onClick = { if (value != null && valid) onGo(value) },
                enabled = valid,
            ) {
                Text(stringResource(R.string.fix_jump_go))
            }
        },
        dismissButton = {
            McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.fix_cancel)) }
        },
    )
}
