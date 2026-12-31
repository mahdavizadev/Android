package com.mcqbooks.study.ui.library

import androidx.compose.runtime.LaunchedEffect
import com.mcqbooks.study.data.session.ResumePoint
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.StepTitle
import com.mcqbooks.study.ui.common.FullScreenForm
import com.mcqbooks.study.ui.common.TabHeader
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqBottomSheet
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.McqIconButton
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.mcqbooks.study.ui.plan.TodayCard
import com.mcqbooks.study.R
import com.mcqbooks.study.data.importer.ImportState
import com.mcqbooks.study.data.repo.LibraryBook
import com.mcqbooks.study.data.repo.SourceKind
import com.mcqbooks.study.engine.EngineState
import com.mcqbooks.study.ui.common.KeepScreenOn
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.common.rememberTick
import com.mcqbooks.study.ui.theme.Dimens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.CircleShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    todayTab: Boolean,
    onOpenBook: (Long) -> Unit,
    onResumeBook: (Long, String) -> Unit,
    onOpenPlan: () -> Unit,
    onOpenPlanSettings: () -> Unit,
    onOpenPlanStats: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    val books by viewModel.libraryBooks.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val haptics by viewModel.haptics.collectAsStateWithLifecycle()
    val questionSearch by viewModel.questionSearch.collectAsStateWithLifecycle()
    val tick = rememberTick(haptics)

    val importing = importState is ImportState.Running
    val cutting = engineState is EngineState.Running
    val busy = importing || cutting
    var addSheet by rememberSaveable { mutableStateOf(false) }
    var showMdExpectedDialog by rememberSaveable { mutableStateOf(false) }
    var mdChapterCountText by rememberSaveable { mutableStateOf("") }
    var mdQuestionsPerChapterText by rememberSaveable { mutableStateOf("") }
    var showQuestionSearch by rememberSaveable { mutableStateOf(false) }
    var renameBook by remember { mutableStateOf<LibraryBook?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var renameError by remember { mutableStateOf<String?>(null) }
    var renameSaving by remember { mutableStateOf(false) }
    var pendingPdf by remember { mutableStateOf<Uri?>(null) }
    var chapterMapText by rememberSaveable { mutableStateOf("") }
    var chapterMapError by rememberSaveable { mutableStateOf<String?>(null) }
    var chapterReview by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            pendingPdf = uri
            chapterMapText = ""
            chapterMapError = null
            chapterReview = false
        }
    }
    val picturesPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.addPictureFolder(uri)
    }
    val pcFolderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.importFolder(uri)
    }
    val textPackagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) viewModel.importTextPackage(uri)
    }

    if (busy) KeepScreenOn()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!todayTab) ExtendedFloatingActionButton(
                onClick = {
                    tick()
                    addSheet = true
                },
                shape = RoundedCornerShape(Dimens.cornerSm),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(painterResource(R.drawable.ic_ui_add), contentDescription = null)
                Spacer(Modifier.width(Dimens.sm))
                Text(stringResource(R.string.ui_library_add), style = MaterialTheme.typography.titleMedium)
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = Dimens.md, end = Dimens.md, top = Dimens.sm, bottom = if (todayTab) Dimens.sm else 112.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            item(key = "header") {
                TabHeader(if (todayTab) "Today" else "Books") {
                    McqIconButton(R.drawable.ic_ui_search, "Search questions") { showQuestionSearch = true }
                }
            }
            if (!todayTab && engineState !is EngineState.Idle) {
                item(key = "engine-status") {
                    EngineCard(
                        state = engineState,
                        onCancel = viewModel::cancelEngine,
                        onDismiss = viewModel::dismissEngine,
                        onOpenBook = onOpenBook,
                    )
                }
            }
            if (!todayTab && importState != ImportState.Idle) {
                item(key = "import-status") {
                    ImportCard(
                        state = importState,
                        onResume = viewModel::resumeImport,
                        onDismiss = viewModel::dismissImportCard,
                    )
                }
            }
            val list = books
            val continueBook = continueBookOf(list.orEmpty(), viewModel.lastBookId)
            if (todayTab && !list.isNullOrEmpty()) {
                item(key = "today_plan") {
                    var resume by remember { mutableStateOf<ResumePoint?>(null) }
                    LaunchedEffect(continueBook) { resume = continueBook?.let { viewModel.resumePoint(it.id) } }
                    TodayCard(bookCount = list.size, onContinue = onOpenPlan, onSettings = onOpenPlanSettings, onStats = onOpenPlanStats, onCalendar = onOpenCalendar) {
                        if (continueBook != null) ContinueStudyingCard(
                            book = continueBook,
                            onContinue = {
                                viewModel.markOpened(continueBook.id)
                                onOpenBook(continueBook.id)
                            },
                            resume = resume,
                            onResume = { point ->
                                viewModel.markOpened(continueBook.id)
                                onResumeBook(continueBook.id, point.key)
                            },
                        )
                    }
                }
            }
            if (!todayTab && !list.isNullOrEmpty()) {
                item(key = "totals") { TotalsLine(list.orEmpty()) }
                item(key = "search") {
                    BookSearchField(viewModel.listState.query) { viewModel.changeList(viewModel.listState.copy(query = it)) }
                }
                item(key = "filter_sort") { FilterSortRow(viewModel.listState, viewModel::changeList) }
            }
            if (list != null && list.isEmpty()) item(key = "empty") { EmptyLibrary() }
            val shown = if (todayTab) emptyList() else visibleBooks(list.orEmpty(), viewModel.listState)
            items(shown, key = { it.id }) { book ->
                BookRow(
                    book = book,
                    onClick = {
                        viewModel.markOpened(book.id)
                        onOpenBook(book.id)
                    },
                    onRename = {
                        renameBook = book
                        renameText = book.name
                        renameError = null
                    },
                )
            }
        }
    }

    renameBook?.let { selected ->
        McqDialog(onDismissRequest={if(!renameSaving)renameBook=null},title={Text(stringResource(R.string.t_rename_book))},
            text={Column(verticalArrangement=Arrangement.spacedBy(Dimens.xs)) {
                OutlinedTextField(value=renameText,onValueChange={renameText=it;renameError=null},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text(stringResource(R.string.t_book_name))},isError=renameError!=null)
                if(renameError!=null)Text(renameError.orEmpty(),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.t_your_questions_stars_and_study),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }},
            confirmButton={McqTextButton(enabled=renameText.isNotBlank()&&!renameSaving,onClick={
                renameSaving=true
                scope.launch { val result=viewModel.renameBook(selected.id,renameText);renameSaving=false
                    result.fold({renameBook=null},{renameError=it.message?:"The book was not renamed. Try a different name."})
                }
            }){Text(stringResource(R.string.t_save))}},
            dismissButton={McqTextButton(enabled=!renameSaving,onClick={renameBook=null}){Text(stringResource(R.string.t_cancel))}})
    }

    if (addSheet) {
        McqBottomSheet(
            onDismissRequest = { addSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.padding(start = Dimens.md, end = Dimens.md, bottom = Dimens.lg),
                verticalArrangement = Arrangement.spacedBy(Dimens.xs),
            ) {
                Text(
                    text = stringResource(R.string.ui_add_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = Dimens.sm, bottom = Dimens.sm),
                )
                AddRow(
                    icon = R.drawable.ic_ui_file,
                    title = stringResource(R.string.ui_add_pdf),
                    subtitle = stringResource(R.string.ui_add_pdf_sub),
                    enabled = !busy,
                    onClick = {
                        addSheet = false
                        pdfPicker.launch(arrayOf("application/pdf"))
                    },
                )
                AddRow(
                    icon = R.drawable.ic_ui_folder,
                    title = stringResource(R.string.ui_add_pictures),
                    subtitle = stringResource(R.string.ui_add_pictures_sub),
                    enabled = !busy,
                    onClick = {
                        addSheet = false
                        picturesPicker.launch(null)
                    },
                )
                AddRow(
                    icon = R.drawable.ic_ui_folder,
                    title = stringResource(R.string.ui_add_pc),
                    subtitle = stringResource(R.string.ui_add_pc_sub),
                    enabled = !busy,
                    onClick = {
                        addSheet = false
                        pcFolderPicker.launch(null)
                    },
                )
                AddRow(
                    icon = R.drawable.ic_ui_file,
                    title = stringResource(R.string.v_import_markdown_extractor_output),
                    subtitle = stringResource(R.string.v_md_book_zip_questions_answers),
                    enabled = !busy,
                    onClick = {
                        addSheet = false
                        showMdExpectedDialog = true
                    },
                )
            }
        }
    }

    if (showMdExpectedDialog) {
        var countsError by remember { mutableStateOf(false) }
        fun pickFile() {
            showMdExpectedDialog = false
            textPackagePicker.launch(arrayOf("application/zip", "application/json", "text/plain", "text/markdown", "application/octet-stream"))
        }
        FullScreenForm(
            title = stringResource(R.string.md_title),
            onClose = { showMdExpectedDialog = false },
            bottom = {
                McqButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    val chapters = mdChapterCountText.toIntOrNull() ?: 0
                    val counts = mdQuestionsPerChapterText.split(",").mapNotNull { it.trim().toIntOrNull() }
                    if (chapters > 0 && counts.size == chapters) {
                        viewModel.saveMdExpectedCounts(chapters, counts)
                        pickFile()
                    } else {
                        countsError = true
                    }
                }) { Text(stringResource(R.string.md_choose)) }
                McqTextButton(onClick = { pickFile() }) { Text(stringResource(R.string.md_skip)) }
            },
        ) {
            Text(stringResource(R.string.md_intro), style = MaterialTheme.typography.bodySmall)
            StepTitle(1, stringResource(R.string.md_step1))
            OutlinedTextField(value = mdChapterCountText, onValueChange = { mdChapterCountText = it.filter { c -> c.isDigit() }; countsError = false }, label = { Text(stringResource(R.string.md_chapters)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            StepTitle(2, stringResource(R.string.md_step2))
            OutlinedTextField(value = mdQuestionsPerChapterText, onValueChange = { mdQuestionsPerChapterText = it; countsError = false }, label = { Text(stringResource(R.string.md_per_chapter)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (countsError) Text(stringResource(R.string.md_error), color = MaterialTheme.colorScheme.error)
            StepTitle(3, stringResource(R.string.md_step3))
        }
    }

    if (showQuestionSearch) {
        QuestionSearchDialog(
            state = questionSearch,
            onQueryChange = viewModel::searchQuestions,
            onResultClick = { result ->
                showQuestionSearch = false
                viewModel.clearQuestionSearch()
                onOpenBook(result.bookId)
            },
            onRecoverClick = viewModel::recoverFromSource,
            onDismiss = {
                showQuestionSearch = false
                viewModel.clearQuestionSearch()
            },
        )
    }

    pendingPdf?.let { uri ->
        val mapReadError = stringResource(R.string.map_read_error)
        FullScreenForm(
            title = if (chapterReview) stringResource(R.string.map_review_title) else stringResource(R.string.map_title),
            onClose = { pendingPdf = null },
            bottom = {
                if (chapterReview) {
                    McqButton(modifier = Modifier.fillMaxWidth(), enabled = chapterMapText.isNotBlank(), onClick = {
                        val error = ChapterMapValidator.validate(chapterMapText)
                        if (error == null) {
                            pendingPdf = null
                            viewModel.addPdf(uri, chapterMapText.trim())
                        } else {
                            chapterMapError = error
                        }
                    }) { Text(stringResource(R.string.map_confirm)) }
                    McqTextButton(onClick = { chapterReview = false; chapterMapError = null }) { Text(stringResource(R.string.map_back)) }
                } else {
                    McqButton(modifier = Modifier.fillMaxWidth(), enabled = chapterMapText.isNotBlank(), onClick = {
                        if (ChapterMapValidator.preview(chapterMapText) == null) {
                            chapterMapError = mapReadError
                        } else {
                            chapterMapError = null
                            chapterReview = true
                        }
                    }) { Text(stringResource(R.string.map_preview)) }
                }
                McqTextButton(onClick = {
                    pendingPdf = null
                    viewModel.addPdf(uri, null)
                }) { Text(stringResource(R.string.map_skip)) }
            },
        ) {
            chapterMapError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (!chapterReview) {
                StepTitle(1, stringResource(R.string.map_step1))
                McqOutlinedButton(onClick = { clipboard.setText(AnnotatedString(CHAPTER_MAP_AI_PROMPT.trim())) }) { Text(stringResource(R.string.map_copy)) }
                StepTitle(2, stringResource(R.string.map_step2))
                Text(stringResource(R.string.map_step2_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                StepTitle(3, stringResource(R.string.map_step3))
                OutlinedTextField(
                    value = chapterMapText,
                    onValueChange = {
                        chapterMapText = it
                        chapterMapError = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 10,
                    label = { Text(stringResource(R.string.map_paste)) },
                    isError = chapterMapError != null,
                )
            } else {
                ChapterMapPreviewEditor(
                    raw = chapterMapText,
                    onRawChange = {
                        chapterMapText = it
                        chapterMapError = null
                    },
                )
            }
        }
    }
}


@Composable
private fun ChapterMapPreviewEditor(
    raw: String,
    onRawChange: (String) -> Unit,
) {
    val preview = remember(raw) { ChapterMapValidator.preview(raw) }
    if (preview == null) {
        Text(stringResource(R.string.map_display_error), color = MaterialTheme.colorScheme.error)
        return
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
    ) {
        Text(preview.bookTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.v_chapters_pdf_pages_expected_questions, (preview.chapters.size).toString(), (preview.pageCount).toString(), (preview.totalQuestions).toString()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.v_check_the_detected_boundaries_page),
            style = MaterialTheme.typography.bodySmall,
        )
        preview.chapters.forEachIndexed { index, chapter ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.md),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text(stringResource(R.string.v_chapter_2, (chapter.number).toString()), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = chapter.name,
                        onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "chapter_name", it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.t_chapter_name)) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        OutlinedTextField(
                            value = chapter.startPage,
                            onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "start_pdf_page", it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.t_start_pdf_page)) },
                        )
                        OutlinedTextField(
                            value = chapter.endPage,
                            onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "end_pdf_page", it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text(stringResource(R.string.t_end_pdf_page)) },
                        )
                    }
                    OutlinedTextField(
                        value = chapter.expectedCount,
                        onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "expected_question_count", it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(stringResource(R.string.t_expected_questions)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddRow(icon: Int, title: String, subtitle: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.cornerSm))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(Dimens.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.md),
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyLibrary() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Dimens.xl, start = Dimens.lg, end = Dimens.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
    ) {
        Text(
            text = stringResource(R.string.ui_empty_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.ui_empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}





@Composable
private fun ContinueStudyingCard(
    book: LibraryBook,
    onContinue: () -> Unit,
    resume: ResumePoint?,
    onResume: (ResumePoint) -> Unit,
) {
    val progress = if (book.total == 0) 0f else book.seen.toFloat() / book.total.toFloat()
    val progressPct = (progress * 100).toInt()
    val remaining = (book.total - book.seen).coerceAtLeast(0)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onContinue),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                Text(
                    text = "Continue studying",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                )
                Text(
                    text = book.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$progressPct% · $remaining left",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
                if (resume != null) {
                    McqOutlinedButton(onClick = { onResume(resume) }) {
                        Text(stringResource(R.string.resume_questions_short, resume.position, resume.size))
                    }
                }
            }
            McqIcon(R.drawable.ic_play_arrow, null, Modifier.size(32.dp), MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** All books in one line: count, never seen, percent and stars. */
@Composable
private fun TotalsLine(books: List<LibraryBook>) {
    val total = books.sumOf { it.total }
    val seen = books.sumOf { it.seen }
    val percent = if (total == 0) 0 else seen * 100 / total
    Text(
        text = "${books.size} books · never seen ${total - seen} of $total · $percent% · ${books.sumOf { it.starred }} starred",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = Dimens.sm),
    )
}

@Composable
private fun BookSearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(stringResource(R.string.t_search_books)) },
        leadingIcon = {
            Icon(painterResource(R.drawable.ic_ui_search), contentDescription = null, modifier = Modifier.size(20.dp))
        },
        trailingIcon = {
            if (query.isNotEmpty()) McqIconButton(R.drawable.ic_close, "Clear search") { onChange("") }
        },
        shape = RoundedCornerShape(Dimens.cornerSm),
    )
}

@Composable
private fun FilterSortRow(state: LibraryListState, onChange: (LibraryListState) -> Unit) {
    var sortMenu by remember { mutableStateOf(false) }
    var deck by remember { mutableStateOf(false) }
    if (deck) StarredDeck { deck = false }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.xs),
    ) {
        LazyRow(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            items(BookFilter.entries.toList()) { filter ->
                FilterChip(
                    selected = state.filter == filter,
                    onClick = { if (filter == BookFilter.STARRED) deck = true else onChange(state.copy(filter = filter)) },
                    label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                )
            }
        }
        Box {
            McqTextButton(onClick = { sortMenu = true }) {
                Text(state.sort.label, style = MaterialTheme.typography.labelMedium)
                McqIcon(R.drawable.ic_arrow_drop_down, null)
            }
            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                BookSort.entries.forEach { sort ->
                    DropdownMenuItem(
                        text = { Text(sort.label) },
                        onClick = {
                            sortMenu = false
                            onChange(state.copy(sort = sort))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BookRow(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val progress = if (book.total == 0) 0f else book.seen.toFloat() / book.total.toFloat()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.cornerSm))
            .clickable(onClick = onClick)
            .padding(start = Dimens.sm, top = Dimens.xs),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.xs)) {
                // Full width, so a Persian title sits on the right.
                Text(
                    text = book.name,
                    style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${stringResource(R.string.ui_book_chapters, book.chapters)} · ${book.total} questions · ${book.total - book.seen} never seen",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box {
                McqIconButton(R.drawable.ic_ui_more, "More for ${book.name}") { menu = true }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.t_rename_book)) },
                        onClick = {
                            menu = false
                            onRename()
                        },
                    )
                }
            }
        }
        if (book.total == 0) {
            Text(
                text = stringResource(R.string.book_empty_hint),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(end = Dimens.sm, bottom = Dimens.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            SoftProgress(progress, Modifier.weight(1f).height(4.dp))
            Text(
                text = if (book.total == 0) "—" else "${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
            )
            if (book.starred > 0) {
                McqIcon(R.drawable.ic_ui_star, "Starred", Modifier.size(16.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                Text(book.starred.toString(), style = MaterialTheme.typography.labelMedium)
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ImportCard(state: ImportState, onResume: () -> Unit, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(Dimens.lg),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            when (state) {
                ImportState.Idle -> Unit

                ImportState.Interrupted -> {
                    Text(stringResource(R.string.import_interrupted))
                    Row {
                        McqTextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
                        McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
                    }
                }

                is ImportState.Running -> {
                    val progress = state.progress
                    if (progress == null) {
                        Text(stringResource(R.string.import_scanning))
                        SoftProgress(0f)
                    } else {
                        Text(
                            stringResource(
                                R.string.import_running,
                                progress.bookIndex,
                                progress.bookCount,
                            ),
                        )
                        Text(
                            text = progress.bookName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDirection = TextDirection.Content,
                            ),
                        )
                        SoftProgress(
                            if (progress.filesTotal == 0) {
                                0f
                            } else {
                                progress.filesDone.toFloat() / progress.filesTotal
                            },
                        )
                        Text(
                            stringResource(
                                R.string.import_files,
                                progress.filesDone,
                                progress.filesTotal,
                            ),
                        )
                    }
                    Text(
                        text = stringResource(R.string.import_keep_open),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                is ImportState.Finished -> {
                    Text(stringResource(R.string.import_done, state.summary.imported))
                    state.summary.messages.forEach { message ->
                        Text(
                            text = message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
                }
            }
        }
    }
}
