package com.mcqbooks.study.ui.book

import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqTopBar
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.R
import com.mcqbooks.study.data.repo.ChapterStatus
import com.mcqbooks.study.data.repo.ChapterSummary
import com.mcqbooks.study.data.repo.SourceKind
import com.mcqbooks.study.data.session.chaptersFromText
import com.mcqbooks.study.data.session.chaptersToText
import com.mcqbooks.study.data.session.Coverage
import com.mcqbooks.study.data.session.coverageOf
import com.mcqbooks.study.data.session.ResumePoint
import androidx.compose.ui.text.style.TextAlign
import com.mcqbooks.study.engine.EngineState
import com.mcqbooks.study.ui.common.BackButton
import com.mcqbooks.study.ui.common.PillTone
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.common.StatusPill
import com.mcqbooks.study.ui.common.rememberAnimatedInt
import com.mcqbooks.study.ui.common.rememberTick
import com.mcqbooks.study.ui.library.EngineCard
import com.mcqbooks.study.ui.theme.Dimens
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChapterListScreen(
    viewModel: BookViewModel,
    bookId: Long,
    onStudy: (String) -> Unit,
    onBrowse: (Int) -> Unit,
    onBack: () -> Unit,
    onManage: (Int) -> Unit = {},
) {
    LaunchedEffect(bookId) { viewModel.open(bookId) }
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    // Ignore the previous book's data while the new one loads.
    val data = loaded?.takeIf { it.bookId == bookId }
    val chaptersLoaded by viewModel.chapters.collectAsStateWithLifecycle()
    val chapterList = chaptersLoaded?.takeIf { it.bookId == bookId }?.list.orEmpty()
    val bookRow by viewModel.book.collectAsStateWithLifecycle()
    val sourceKind = bookRow?.takeIf { it.id == bookId }?.sourceKind ?: SourceKind.NONE
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()
    val tick = rememberTick(haptics)

    // Chapter sets are kept as text so they survive rotation.
    var selectedText by rememberSaveable { mutableStateOf("") }
    var sheetText by rememberSaveable { mutableStateOf<String?>(null) }
    var clearText by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteAsk by rememberSaveable { mutableStateOf(false) }
    var recutAsk by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var auditOpen by rememberSaveable { mutableStateOf(false) }
    var textEditorOpen by rememberSaveable { mutableStateOf(false) }
    var belowExpectedOpen by rememberSaveable { mutableStateOf(false) }
    var expectedEditChapter by rememberSaveable { mutableStateOf<Int?>(null) }
    var expectedEditText by rememberSaveable { mutableStateOf("") }
    val selected = chaptersFromText(selectedText)
    val selecting = selected.isNotEmpty()

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.attachPdf(bookId, uri)
    }

    fun toggle(chapter: Int) {
        tick()
        selectedText = chaptersToText(if (chapter in selected) selected - chapter else selected + chapter)
    }

    if (selecting) BackHandler { selectedText = "" }

    val questions = data?.questions.orEmpty()
    val roundNumber = data?.roundNumber ?: 1
    val doneIds = data?.doneIds.orEmpty()
    val coverage = remember(questions, doneIds) { coverageOf(questions, emptySet(), doneIds) }
    val chapterCoverage = remember(questions, doneIds) {
        questions.groupBy { it.chapter }.mapValues { (chapter, rows) -> coverageOf(rows, setOf(chapter), doneIds) }
    }
    // Read again whenever the screen is shown or an answer changes.
    var resume by remember(bookId) { mutableStateOf<ResumePoint?>(null) }
    LaunchedEffect(bookId, questions, roundNumber) { resume = viewModel.resumePoint(bookId) }
    var newRoundAsk by rememberSaveable { mutableStateOf<Int?>(null) }
    val bookProgress = if (coverage.total == 0) 0f else 1f - coverage.neverSeen.toFloat() / coverage.total
    val totalFound = chapterList.sumOf { it.detected }
    val totalSeen = chapterList.sumOf { it.seen }
    val totalStarred = chapterList.sumOf { it.starred }
    val numbered = chapterList.filter { it.chapter > 0 }
    val verified = numbered.count { it.status == ChapterStatus.MATCH || it.forcedVerified }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            McqTopBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { BackButton(onBack) },
                title = {
                    Text(
                        text = if (selecting) {
                            stringResource(R.string.chapters_selected, selected.size)
                        } else {
                            data?.name.orEmpty()
                        },
                        style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Content),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (selecting) {
                        McqTextButton(onClick = { selectedText = "" }) { Text(stringResource(R.string.cancel)) }
                    } else if (data != null) {
                        CircularProgressIndicator(progress = { bookProgress.coerceIn(0f, 1f) }, modifier = Modifier.padding(end = 8.dp).size(28.dp), strokeWidth = 2.dp, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
                        Box {
                            IconButton(onClick = { menuOpen = true }) {
                                Icon(
                                    painterResource(R.drawable.ic_ui_more),
                                    contentDescription = stringResource(R.string.ui_more),
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                if (data.style == "text") {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.t_edit_questions)) },
                                        onClick = { menuOpen = false; textEditorOpen = true },
                                    )
                                } else if (sourceKind == SourceKind.NONE) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.ui_add_pdf_pages)) },
                                        onClick = {
                                            menuOpen = false
                                            pdfPicker.launch(arrayOf("application/pdf"))
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.ui_recut)) },
                                        onClick = {
                                            menuOpen = false
                                            recutAsk = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.ui_clear_all_stars)) },
                                    enabled = totalStarred > 0,
                                    onClick = {
                                        menuOpen = false
                                        clearText = ""
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.t_verify_extracted_questions)) },
                                    onClick = { menuOpen = false; auditOpen = true },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.delete_book),
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        menuOpen = false
                                        deleteAsk = true
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (selecting) {
                McqButton(
                    onClick = { sheetText = selectedText },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(Dimens.md)
                        .heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.study_selected)) }
            } else if (data != null) {
                resume?.let { point ->
                    McqButton(
                        onClick = { tick(); onStudy(point.key) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(Dimens.md)
                            .heightIn(min = 56.dp),
                    ) {
                        Text(
                            stringResource(R.string.resume_questions, point.chapter, point.position, point.size),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        if (data == null) return@Scaffold
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            if (engineState !is EngineState.Idle) {
                item(key = "engine-status") {
                    EngineCard(
                        state = engineState,
                        onCancel = viewModel::cancelEngine,
                        onDismiss = viewModel::dismissEngine,
                        onOpenBook = null,
                    )
                }
            }
            if (chapterList.isEmpty() && questions.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.empty_book),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(Dimens.md),
                    )
                }
                return@LazyColumn
            }
            item(key = "whole") {
                BookSummaryHeader(
                    found = totalFound,
                    seen = totalSeen,
                    starred = totalStarred,
                    verified = verified,
                    chapterCount = numbered.size,
                    coverage = coverage,
                    roundNumber = roundNumber,
                    onStudy = {
                        tick()
                        sheetText = ""
                    },
                    onStartRound = { newRoundAsk = roundNumber + 1 },
                )
            }
            val belowExpected = chapterList.filter { it.actual != null && it.detected < it.actual }
            if (data.style == "text" && belowExpected.isNotEmpty()) {
                item(key = "below-expected") {
                    Text(
                        text = "${belowExpected.size} chapters below the expected count",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.fillMaxWidth().clickable { belowExpectedOpen = true }.padding(horizontal = Dimens.sm, vertical = Dimens.xs),
                    )
                }
            }
            if (chapterList.size > 1) {
                item(key = "hint") {
                    Text(
                        text = stringResource(R.string.long_press_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = Dimens.sm),
                    )
                }
            }
            items(chapterList, key = { it.chapter }) { summary ->
                ChapterRow(
                    summary = summary,
                    checked = if (selecting) summary.chapter in selected else null,
                    onClick = {
                        if (selecting) toggle(summary.chapter) else sheetText = summary.chapter.toString()
                    },
                    onLongClick = { toggle(summary.chapter) },
                    onStudy = { sheetText = summary.chapter.toString() },
                    onBrowse = { onBrowse(summary.chapter) },
                    onManage = {
                        if (data.style == "text") {
                            expectedEditChapter = summary.chapter
                            expectedEditText = summary.actual?.toString().orEmpty()
                        } else onManage(summary.chapter)
                    },
                    onClearStars = { clearText = summary.chapter.toString() },
                    textOnly = data.style == "text",
                    coverage = chapterCoverage[summary.chapter],
                )
            }
        }
    }

    newRoundAsk?.let { next ->
        McqDialog(
            onDismissRequest = { newRoundAsk = null },
            title = { Text(stringResource(R.string.v_start_round_2, (next).toString())) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                    Text(stringResource(R.string.v_never_answered_of, (coverage.neverSeen).toString(), (coverage.total).toString()))
                    Text(stringResource(R.string.v_starred_not_done_in_round, (next - 1).toString(), (coverage.starred - coverage.starredDone).toString(), (coverage.starred).toString()))
                    Text(
                        stringResource(R.string.v_stars_star_history_and_answered),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                McqTextButton(onClick = { viewModel.startNextRound(bookId, next); newRoundAsk = null }) { Text(stringResource(R.string.v_start_round, (next).toString())) }
            },
            dismissButton = { McqTextButton(onClick = { newRoundAsk = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    if (auditOpen) {
        BookAuditSheet(viewModel = viewModel, bookId = bookId, onDismiss = { auditOpen = false })
    }
    if (textEditorOpen) {
        TextQuestionEditorSheet(viewModel = viewModel, bookId = bookId, chapters = chapterList, onDismiss = { textEditorOpen = false })
    }
    if (belowExpectedOpen) {
        val below = chapterList.filter { it.actual != null && it.detected < it.actual }
        McqDialog(
            onDismissRequest = { belowExpectedOpen = false },
            title = { Text(stringResource(R.string.t_chapters_below_the_expected_count)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                below.forEach { chapter -> Text(stringResource(R.string.v_chapter, (chapter.chapter).toString(), (chapter.detected).toString(), (chapter.actual).toString())) }
            } },
            confirmButton = { McqTextButton(onClick = { belowExpectedOpen = false }) { Text(stringResource(R.string.t_close)) } },
        )
    }
    expectedEditChapter?.let { chapter ->
        McqDialog(
            onDismissRequest = { expectedEditChapter = null },
            title = { Text(stringResource(R.string.v_expected_count_chapter, (chapter).toString())) },
            text = {
                OutlinedTextField(
                    value = expectedEditText,
                    onValueChange = { expectedEditText = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.t_expected_questions)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                McqTextButton(onClick = {
                    val count = expectedEditText.toIntOrNull()
                    if (count != null) viewModel.setExpectedCount(bookId, chapter, count)
                    expectedEditChapter = null
                }, enabled = expectedEditText.toIntOrNull() != null) { Text(stringResource(R.string.t_save)) }
            },
            dismissButton = {
                Row {
                    McqTextButton(onClick = { viewModel.setExpectedCount(bookId, chapter, null); expectedEditChapter = null }) { Text(stringResource(R.string.t_clear)) }
                    McqTextButton(onClick = { expectedEditChapter = null }) { Text(stringResource(R.string.t_cancel)) }
                }
            },
        )
    }

    sheetText?.let { text ->
        SessionSheet(
            viewModel = viewModel,
            bookId = bookId,
            questions = questions,
            chapters = chaptersFromText(text),
            onDismiss = { sheetText = null },
            onStudy = { key ->
                sheetText = null
                selectedText = ""
                onStudy(key)
            },
        )
    }

    clearText?.let { text ->
        val target = chaptersFromText(text)
        val name = if (target.isEmpty()) {
            stringResource(R.string.whole_book)
        } else {
            chapterTitle(target.first())
        }
        McqDialog(
            onDismissRequest = { clearText = null },
            title = { Text(stringResource(R.string.clear_stars_title)) },
            text = { Text(stringResource(R.string.clear_stars_message, name)) },
            confirmButton = {
                McqTextButton(
                    onClick = {
                        viewModel.clearStars(bookId, target)
                        clearText = null
                    },
                ) { Text(stringResource(R.string.clear_stars)) }
            },
            dismissButton = {
                McqTextButton(onClick = { clearText = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (recutAsk) {
        McqDialog(
            onDismissRequest = { recutAsk = false },
            title = { Text(stringResource(R.string.ui_recut_title)) },
            text = { Text(stringResource(R.string.ui_recut_message, data?.name.orEmpty())) },
            confirmButton = {
                McqTextButton(
                    onClick = {
                        recutAsk = false
                        viewModel.recut(bookId)
                    },
                ) { Text(stringResource(R.string.ui_recut_action)) }
            },
            dismissButton = {
                McqTextButton(onClick = { recutAsk = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (deleteAsk) {
        McqDialog(
            onDismissRequest = { deleteAsk = false },
            title = { Text(stringResource(R.string.delete_book_title)) },
            text = { Text(stringResource(R.string.delete_book_message, data?.name.orEmpty())) },
            confirmButton = {
                McqTextButton(
                    onClick = {
                        deleteAsk = false
                        viewModel.deleteBook(bookId)
                        onBack()
                    },
                ) {
                    Text(stringResource(R.string.delete_book), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                McqTextButton(onClick = { deleteAsk = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun chapterTitle(chapter: Int): String =
    if (chapter == com.mcqbooks.study.data.exam.EXAM_CHAPTER) "From exams" else if (chapter == 0) stringResource(R.string.ui_chapter_zero) else stringResource(R.string.chapter, chapter)

/** The whole book at a glance, with the one main action. */
@Composable
private fun BookSummaryHeader(
    found: Int,
    seen: Int,
    starred: Int,
    verified: Int,
    chapterCount: Int,
    coverage: Coverage,
    roundNumber: Int,
    onStudy: () -> Unit,
    onStartRound: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.sm),
        verticalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        Text(
            text = "$found ${stringResource(R.string.ui_questions_word)} · ${stringResource(R.string.ui_starred_count, starred)}",
            style = MaterialTheme.typography.titleMedium,
        )
        SoftProgress(if (found == 0) 0f else seen.toFloat() / found, Modifier.height(4.dp))
        Text(
            text = "Never seen: ${coverage.neverSeen} of ${coverage.total}\nRound $roundNumber · starred done ${coverage.starredDone}/${coverage.starred}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (chapterCount > 0) {
            if (verified >= chapterCount) {
                StatusPill(
                    text = stringResource(R.string.ui_all_verified),
                    icon = R.drawable.ic_ui_check,
                    tone = PillTone.Success,
                )
            } else {
                StatusPill(
                    text = stringResource(R.string.ui_chapters_verified, verified, chapterCount),
                    icon = R.drawable.ic_ui_info,
                    tone = PillTone.Neutral,
                )
            }
        }
        McqButton(
            onClick = onStudy,
            modifier = Modifier.fillMaxWidth().padding(top = Dimens.xs),
        ) { Text(stringResource(R.string.ui_study_whole), style = MaterialTheme.typography.titleMedium) }
        McqTextButton(
            onClick = onStartRound,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) { Text(stringResource(R.string.v_start_round, (roundNumber + 1).toString())) }
    }
}

/** One chapter. [checked] is null outside selection mode. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ChapterRow(
    summary: ChapterSummary,
    checked: Boolean?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onStudy: () -> Unit,
    onBrowse: () -> Unit,
    onManage: () -> Unit,
    onClearStars: () -> Unit,
    textOnly: Boolean,
    coverage: Coverage?,
) {
    var menu by remember { mutableStateOf(false) }
    val found = rememberAnimatedInt(summary.detected)
    val selectedColor = if (checked == true) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.cornerSm))
            .background(selectedColor)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = Dimens.sm, top = Dimens.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            Text(
                text = summary.chapter.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(min = 32.dp).padding(top = Dimens.xs),
            )
            Column(Modifier.weight(1f).padding(top = Dimens.xs), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                Text(chapterTitle(summary.chapter), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (summary.actual != null) {
                        stringResource(R.string.ui_counter_of, found, summary.actual)
                    } else {
                        stringResource(R.string.book_questions, found)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SoftProgress(
                    if (summary.detected == 0) 0f else summary.seen.toFloat() / summary.detected,
                    Modifier.height(4.dp),
                )
                if (coverage != null) {
                    Text(
                        text = "${coverage.neverSeen} never seen · starred done ${coverage.starredDone}/${coverage.starred}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    ChapterStatusPill(summary, textOnly)
                    if (summary.flagged > 0) {
                        StatusPill(stringResource(R.string.ui_flagged, summary.flagged), R.drawable.ic_ui_warning, PillTone.Warning)
                    }
                    if (!textOnly && summary.noAnswer > 0) {
                        StatusPill(stringResource(R.string.ui_no_answer_count, summary.noAnswer), R.drawable.ic_ui_info, PillTone.Neutral)
                    }
                }
            }
                if (checked != null) {
                    Checkbox(checked = checked, onCheckedChange = { onClick() })
                } else {
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(
                                painterResource(R.drawable.ic_ui_more),
                                contentDescription = stringResource(R.string.ui_more),
                            )
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.ui_study)) },
                                onClick = {
                                    menu = false
                                    onStudy()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.browse)) },
                                onClick = {
                                    menu = false
                                    onBrowse()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (textOnly) stringResource(R.string.v_expected_count) else stringResource(R.string.ui_manage)) },
                                onClick = {
                                    menu = false
                                    onManage()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.clear_stars)) },
                                enabled = summary.starred > 0,
                                onClick = {
                                    menu = false
                                    onClearStars()
                                },
                            )
                        }
                    }
                }
            }
        HorizontalDivider(Modifier.padding(top = Dimens.sm), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Counter status: always an icon plus text, green only when found equals the book total or verified. */
@Composable
private fun ChapterStatusPill(summary: ChapterSummary, textOnly: Boolean) {
    if (textOnly && summary.actual != null) {
        StatusPill(
            text = "${summary.detected} / ${summary.actual}",
            icon = if (summary.detected == summary.actual) R.drawable.ic_ui_check else R.drawable.ic_ui_warning,
            tone = if (summary.detected == summary.actual) PillTone.Success else PillTone.Danger,
        )
        return
    }
    when {
        summary.forcedVerified -> StatusPill(
            stringResource(R.string.ui_status_verified),
            R.drawable.ic_ui_check,
            PillTone.Success,
        )

        summary.status == ChapterStatus.MATCH -> StatusPill(
            stringResource(R.string.ui_status_match),
            R.drawable.ic_ui_check,
            PillTone.Success,
        )

        summary.status == ChapterStatus.MISSING -> StatusPill(
            stringResource(R.string.ui_status_missing, abs(summary.diff)),
            R.drawable.ic_ui_warning,
            PillTone.Warning,
        )

        summary.status == ChapterStatus.EXTRA -> StatusPill(
            stringResource(R.string.ui_status_extra, abs(summary.diff)),
            R.drawable.ic_ui_warning,
            PillTone.Danger,
        )

        else -> StatusPill(
            stringResource(R.string.ui_status_no_total),
            R.drawable.ic_ui_info,
            PillTone.Neutral,
        )
    }
}
