package com.mcqbooks.study.ui.library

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
import com.mcqbooks.study.R
import com.mcqbooks.study.data.importer.ImportState
import com.mcqbooks.study.data.repo.LibraryBook
import com.mcqbooks.study.data.repo.SourceKind
import com.mcqbooks.study.engine.EngineState
import com.mcqbooks.study.ui.common.KeepScreenOn
import com.mcqbooks.study.ui.common.PillTone
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.common.StatusPill
import com.mcqbooks.study.ui.common.rememberAnimatedInt
import com.mcqbooks.study.ui.common.rememberTick
import com.mcqbooks.study.ui.theme.Dimens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFacts: () -> Unit,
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
    var sortOrder by rememberSaveable { mutableStateOf("name_asc") }
    var showSortMenu by remember { mutableStateOf(false) }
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
            ExtendedFloatingActionButton(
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
            contentPadding = PaddingValues(start = Dimens.md, end = Dimens.md, top = Dimens.sm, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.md),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = Dimens.sm),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.library_title) + " · " + sortOrder,
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            sortOrder = if (sortOrder == "name_asc") "name_desc"
                                else if (sortOrder == "name_desc") "questions"
                                else if (sortOrder == "questions") "progress_desc"
                                else if (sortOrder == "progress_desc") "progress_asc"
                                else "name_asc"
                        },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.xs), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onOpenFacts) { Text("Facts") }
                        IconButton(onClick = { showQuestionSearch = true }) {
                            Icon(
                                painterResource(R.drawable.ic_ui_search),
                                contentDescription = "Search questions",
                            )
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                painterResource(R.drawable.ic_ui_tune),
                                contentDescription = stringResource(R.string.settings),
                            )
                        }
                    }
                }
            }
            if (engineState !is EngineState.Idle) {
                item(key = "engine-status") {
                    EngineCard(
                        state = engineState,
                        onCancel = viewModel::cancelEngine,
                        onDismiss = viewModel::dismissEngine,
                        onOpenBook = onOpenBook,
                    )
                }
            }
            if (importState != ImportState.Idle) {
                item(key = "import-status") {
                    ImportCard(
                        state = importState,
                        onResume = viewModel::resumeImport,
                        onDismiss = viewModel::dismissImportCard,
                    )
                }
            }
            val list = books
            if (list != null && list.isEmpty()) item(key = "empty") { EmptyLibrary() }
            val sortedBooks=run {
                val source=list.orEmpty()
                when(sortOrder) {
                    "name_desc"->source.sortedByDescending{it.name.lowercase()}
                    "questions"->source.sortedWith(compareByDescending<LibraryBook>{it.total}.thenBy{it.name.lowercase()})
                    "progress_desc"->source.sortedWith(compareByDescending<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    "progress_asc"->source.sortedWith(compareBy<LibraryBook>{if(it.total==0)0.0 else it.seen.toDouble()/it.total}.thenBy{it.name.lowercase()})
                    else->source.sortedBy{it.name.lowercase()}
                }
            }
            items(sortedBooks,key={it.id}) { book ->
                BookCard(book,onClick={onOpenBook(book.id)},onRename={renameBook=book;renameText=book.name;renameError=null})
            }
        }
    }

    renameBook?.let { selected ->
        AlertDialog(onDismissRequest={if(!renameSaving)renameBook=null},title={Text("Rename book")},
            text={Column(verticalArrangement=Arrangement.spacedBy(Dimens.xs)) {
                OutlinedTextField(value=renameText,onValueChange={renameText=it;renameError=null},singleLine=true,modifier=Modifier.fillMaxWidth(),label={Text("Book name")},isError=renameError!=null)
                if(renameError!=null)Text(renameError.orEmpty(),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                Text("Your questions, stars and study progress will be preserved.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }},
            confirmButton={TextButton(enabled=renameText.isNotBlank()&&!renameSaving,onClick={
                renameSaving=true
                scope.launch { val result=viewModel.renameBook(selected.id,renameText);renameSaving=false
                    result.fold({renameBook=null},{renameError=it.message?:"Could not rename this book."})
                }
            }){Text("Save")}},
            dismissButton={TextButton(enabled=!renameSaving,onClick={renameBook=null}){Text("Cancel")}})
    }

    if (addSheet) {
        ModalBottomSheet(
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
                    title = "Import Markdown / extractor output",
                    subtitle = ".md book, ZIP, questions_answers.json, or Anki TXT",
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
        AlertDialog(
            onDismissRequest = { showMdExpectedDialog = false },
            title = { Text("Expected chapter counts") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    Text("Source of truth for this import. Skip if unknown.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = mdChapterCountText, onValueChange = { mdChapterCountText = it.filter { c -> c.isDigit() } }, label = { Text("Chapters") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mdQuestionsPerChapterText, onValueChange = { mdQuestionsPerChapterText = it }, label = { Text("Questions per chapter (comma-separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chapters = mdChapterCountText.toIntOrNull() ?: 0
                    val counts = mdQuestionsPerChapterText.split(",").mapNotNull { it.trim().toIntOrNull() }
                    if (chapters > 0 && counts.size == chapters) {
                        viewModel.saveMdExpectedCounts(chapters, counts)
                        showMdExpectedDialog = false
                        textPackagePicker.launch(arrayOf("application/zip", "application/json", "text/plain", "text/markdown", "application/octet-stream"))
                    }
                }) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMdExpectedDialog = false
                    textPackagePicker.launch(arrayOf("application/zip", "application/json", "text/plain", "text/markdown", "application/octet-stream"))
                }) { Text("Skip") }
            },
        )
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
        AlertDialog(
            onDismissRequest = { pendingPdf = null },
            title = { Text(if (chapterReview) "Review chapter boundaries" else "Map this book's chapters") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                    if (!chapterReview) {
                        Text("Copy the prompt, give it and the complete PDF to your AI, then paste its JSON response below.")
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(CHAPTER_MAP_AI_PROMPT.trim()))
                        }) {
                            Text("Copy ready-made AI prompt")
                        }
                        Text(
                            "The AI identifies chapter names, inclusive PDF page ranges and expected question counts. You will review and correct every boundary before extraction.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = chapterMapText,
                            onValueChange = {
                                chapterMapText = it
                                chapterMapError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 5,
                            maxLines = 10,
                            label = { Text("Paste AI JSON response") },
                            isError = chapterMapError != null,
                        )
                        TextButton(
                            enabled = chapterMapText.isNotBlank(),
                            onClick = {
                                if (ChapterMapValidator.preview(chapterMapText) == null) {
                                    chapterMapError = "I couldn't read the chapter list. Check that the AI returned the complete JSON object."
                                } else {
                                    chapterMapError = null
                                    chapterReview = true
                                }
                            },
                        ) { Text("Preview detected chapters") }
                    } else {
                        ChapterMapPreviewEditor(
                            raw = chapterMapText,
                            onRawChange = {
                                chapterMapText = it
                                chapterMapError = null
                            },
                        )
                        TextButton(onClick = { chapterReview = false; chapterMapError = null }) {
                            Text("Back to JSON")
                        }
                    }
                    if (chapterMapError != null) {
                        Text(
                            chapterMapError.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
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
                    enabled = chapterReview && chapterMapText.isNotBlank(),
                    onClick = {
                        val error = ChapterMapValidator.validate(chapterMapText)
                        if (error == null) {
                            pendingPdf = null
                            viewModel.addPdf(uri, chapterMapText.trim())
                        } else {
                            chapterMapError = error
                        }
                    },
                ) { Text("Confirm boundaries and extract") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPdf = null }) { Text("Cancel") }
            },
        )
    }
}


@Composable
private fun ChapterMapPreviewEditor(
    raw: String,
    onRawChange: (String) -> Unit,
) {
    val preview = remember(raw) { ChapterMapValidator.preview(raw) }
    if (preview == null) {
        Text("The chapter map could not be displayed. Go back and check the JSON.", color = MaterialTheme.colorScheme.error)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(Dimens.sm),
    ) {
        Text(preview.bookTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "${preview.chapters.size} chapters · ${preview.pageCount} PDF pages · ${preview.totalQuestions} expected questions",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Check the detected boundaries. Page numbers refer to physical PDF pages, not printed page numbers. You can edit chapter names, start/end pages and expected counts.",
            style = MaterialTheme.typography.bodySmall,
        )
        preview.chapters.forEachIndexed { index, chapter ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(Dimens.cornerSm),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(
                    modifier = Modifier.padding(Dimens.md),
                    verticalArrangement = Arrangement.spacedBy(Dimens.xs),
                ) {
                    Text("Chapter ${chapter.number}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = chapter.name,
                        onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "chapter_name", it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Chapter name") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                        OutlinedTextField(
                            value = chapter.startPage,
                            onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "start_pdf_page", it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("Start PDF page") },
                        )
                        OutlinedTextField(
                            value = chapter.endPage,
                            onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "end_pdf_page", it)) },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            label = { Text("End PDF page") },
                        )
                    }
                    OutlinedTextField(
                        value = chapter.expectedCount,
                        onValueChange = { onRawChange(ChapterMapValidator.updateChapter(raw, index, "expected_question_count", it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Expected questions") },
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
private fun BookCard(book: LibraryBook, onClick: () -> Unit, onRename: () -> Unit) {
    val total = rememberAnimatedInt(book.total)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Dimens.corner))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(Dimens.corner),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = Dimens.md, vertical = Dimens.sm),
            verticalArrangement = Arrangement.spacedBy(Dimens.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = book.name,
                            style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Content),
                            maxLines = 1,
                        )
                        Text(
                            text = "✎",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clickable(onClick = onRename)
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.ui_book_chapters, book.chapters),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        text = total.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.ui_questions_word),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (book.total == 0) {
                Text(
                    text = if (book.style == "text") "No questions are currently available in this text book." else stringResource(R.string.book_empty_hint),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (book.missingAnswers > 0 || book.optionProblems > 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (book.missingAnswers > 0) Text(
                        text = "⚠ ${book.missingAnswers} missing answers",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (book.optionProblems > 0) Text(
                        text = "⚠ ${book.optionProblems} option issues",
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            SoftProgress(if (book.total == 0) 0f else book.seen.toFloat() / book.total)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.book_seen, book.seen, book.total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                StatusPill(
                    text = stringResource(R.string.ui_starred_count, book.starred),
                    icon = R.drawable.ic_ui_star,
                    tone = PillTone.Neutral,
                )
            }
        }
    }
}

@Composable
private fun ImportCard(state: ImportState, onResume: () -> Unit, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(Dimens.corner),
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
                        TextButton(onClick = onResume) { Text(stringResource(R.string.resume)) }
                        TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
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
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.dismiss)) }
                }
            }
        }
    }
}
