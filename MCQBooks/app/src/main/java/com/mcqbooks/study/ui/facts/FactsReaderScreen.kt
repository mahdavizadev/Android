package com.mcqbooks.study.ui.facts

import androidx.compose.runtime.LaunchedEffect
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.IconLabel
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import android.net.Uri
import androidx.lifecycle.viewmodel.compose.viewModel
import android.graphics.BitmapFactory
import java.util.Base64
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.BarAction
import com.mcqbooks.study.ui.common.BottomActionBar
import com.mcqbooks.study.CrashReportStore
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.db.FactStudiedEntity
import com.mcqbooks.study.data.facts.*
import com.mcqbooks.study.engine.DirNames
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect

internal data class ReaderChapter(val number: Int, val title: String, val facts: List<FactEntity>)
internal const val ALL_BOOKS_TABLES = "__all_books_tables__"

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun FactsReaderScreen(onBack: () -> Unit, onRoot: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = context as? Activity
    val repo = remember { (context.applicationContext as McqApp).facts }
    val all by repo.readerFacts.collectAsStateWithLifecycle(initialValue = emptyList())
    val active = remember(all) { all.filterNot { it.deleted }.sortedWith(compareBy<FactEntity>({ it.page }, { it.sortOrder }, { it.id })) }
    val books = remember(active) { active.groupBy { it.book }.keys.sortedWith { a, b -> DirNames.naturalCompare(a, b) } }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("facts_reader", 0) }
    val vm: FactsReaderViewModel = viewModel()
    fun newState() = FactsUiState(vm, repo.hideMode(), prefs.getInt("text_size", 18), parsePageCounts(prefs.getString("book_pages", "").orEmpty()))
    val ui = rememberSaveable(saver = factsUiSaver(::newState)) { newState() }
    var round by ui::round
    var hardMarks by ui::hardMarks
    var chapterDone by ui::chapterDone
    var studiedMarks by ui::studiedMarks
    var jumpToFactId by ui::jumpToFactId
    var book by ui::book
    var chapter by ui::chapter
    var tablesView by ui::tablesView
    var tablesBookChoice by ui::tablesBookChoice
    var selectedTableName by ui::selectedTableName
    var search by ui::search
    var query by ui::query
    var filter by ui::filter
    var deletedView by ui::deletedView
    var pdfTextSize by ui::pdfTextSize
    var printSelection by ui::printSelection
    var joinBooks by ui::joinBooks
    var printCounted by ui::printCounted
    var printSummary by ui::printSummary
    var pdfFacts by ui::pdfFacts
    var importSummary by ui::importSummary
    var keptImportIds by ui::keptImportIds
    var resolvedImportIds by ui::resolvedImportIds
    var searchBook by ui::searchBook
    var searchStars by ui::searchStars
    var markFilter by ui::markFilter
    var returnToSearch by ui::returnToSearch
    var revealId by ui::revealId
    var pageCounts by ui::pageCounts
    var restoreUri by ui::restoreUri
    var message by ui::message
    var showToolbar by ui::showToolbar
    var readerScrollReady by ui::readerScrollReady
    var restoreReaderPosition by ui::restoreReaderPosition
    var readerImages by ui::readerImages
    var noReaderImage by ui::noReaderImage
    var lastView by ui::lastView
    val snackbar = remember { SnackbarHostState() }
    val studiedIds: Set<String> = remember(studiedMarks, round) { studiedMarks.filter { it.roundNumber == round }.mapTo(HashSet()) { it.factId } }
    val earlierIds: Set<String> = remember(studiedMarks, round) { studiedMarks.filter { it.roundNumber < round }.mapTo(HashSet()) { it.factId } }
    val appFont by (context.applicationContext as McqApp).settings.appFont.collectAsStateWithLifecycle()
    val face = remember(appFont) { factsPdfTypeface(context, appFont) }
    SideEffect { ui.pdfFace = face }
    val readerState = rememberLazyListState()
    val searchState = rememberLazyListState()

    LaunchedEffect(active) {
        printCounted = false
        printSummary = FactsFinal70PdfSummary(0, emptyMap(), emptyMap())
        pdfFacts = null
    }

    LaunchedEffect(Unit) {
        round = prefs.getInt("round", FIRST_FACTS_ROUND).coerceIn(FIRST_FACTS_ROUND, LAST_FACTS_ROUND)
        hardMarks = repo.allHardMarks()
        chapterDone = repo.allChapterStates()
        studiedMarks = repo.allStudied()
    }
    LaunchedEffect(readerState, book, chapter, readerScrollReady) {
        if (chapter == -1 || !readerScrollReady) return@LaunchedEffect
        snapshotFlow { readerState.firstVisibleItemIndex to readerState.firstVisibleItemScrollOffset }.collect { (i, off) ->
            prefs.edit().putInt("scroll_index", i).putInt("scroll_offset", off).apply()
        }
    }

    LaunchedEffect(readerState) {
        var previous = readerState.firstVisibleItemIndex to readerState.firstVisibleItemScrollOffset
        snapshotFlow { readerState.firstVisibleItemIndex to readerState.firstVisibleItemScrollOffset }.collect { current ->
            showToolbar = !(current.first > previous.first || (current.first == previous.first && current.second > previous.second))
            previous = current
        }
    }
    DisposableEffect(activity, view, chapter) {
        val controller = activity?.window?.let { WindowInsetsControllerCompat(it, view) }
        if (chapter >= 0) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            runCatching {
                val streams = mutableListOf<java.io.InputStream>()
                try {
                    uris.forEach { u -> streams += context.contentResolver.openInputStream(u) ?: error("Could not read file.") }
                    repo.importStreams(streams)
                } finally {
                    streams.forEach { runCatching { it.close() } }
                }
            }.onSuccess {
                if (it.conflicts.isEmpty()) message = context.getString(R.string.v_imported_new_updated_your_choices, (it.new).toString(), (it.updated).toString())
                else { keptImportIds = emptySet(); resolvedImportIds = emptySet(); importSummary = it }
            }
                .onFailure { message = it.message ?: "Nothing was imported. Check the file and try Import again." }
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { repo.backupTo(it) } ?: error("Could not save backup.")
            }.onSuccess { message = context.getString(R.string.v_backup_saved) }.onFailure { message = it.message ?: "The backup was not saved. Try again and choose another folder." }
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { restoreUri = it }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val json = repo.final70ExportJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.bufferedWriter()?.use { it.write(json) } ?: error("Could not write the export.")
                }
            }.onSuccess { message = context.getString(R.string.v_final_70_json_exported) }.onFailure { message = it.message ?: "The export was not saved. Try again and choose another folder." }
        }
    }
    val pagesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }.orEmpty()
            val counts = parsePageCounts(text)
            if (counts.isEmpty()) message = context.getString(R.string.v_no_book_sizes_found_choose)
            else {
                pageCounts = counts
                prefs.edit().putString("book_pages", text).apply()
                message = context.getString(R.string.v_sizes_saved_for_books, (counts.size).toString())
            }
        }
    }

    val selectedBookFacts = active.filter { it.book == book }
    val chapters = remember(selectedBookFacts) {
        selectedBookFacts.groupBy { it.chapter }.toSortedMap().map { (n, rows) ->
            ReaderChapter(n, rows.firstOrNull { it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty(), rows)
        }
    }
    val currentChapter = chapters.firstOrNull { it.number == chapter }
    val tableSourceFacts = remember(active, tablesBookChoice) {
        active.filter { it.tableName.isNotBlank() && (tablesBookChoice == ALL_BOOKS_TABLES || it.book == tablesBookChoice) }
    }
    val tableNames = remember(tableSourceFacts) { tableSourceFacts.map { it.tableName.trim() }.distinctBy { it.lowercase(java.util.Locale.ROOT) }.sortedBy { it.lowercase(java.util.Locale.ROOT) } }
    val chapterRows = if (chapter == -2 && selectedTableName != null) {
        active.filter { it.tableName.trim().equals(selectedTableName!!.trim(), ignoreCase = true) && (tablesBookChoice == ALL_BOOKS_TABLES || it.book == tablesBookChoice) }
    } else currentChapter?.facts.orEmpty()
    val lines = remember(chapterRows, chapter, tablesBookChoice, selectedTableName) {
        when {
            chapter == -2 && selectedTableName != null && tablesBookChoice == ALL_BOOKS_TABLES -> buildAllBooksTableLines(chapterRows, selectedTableName!!)
            chapter == -2 && selectedTableName != null -> buildWholeBookTableLines(chapterRows, selectedTableName!!)
            else -> buildFactsReaderLines(chapterRows)
        }
    }
    // One number belongs to each standalone fact or table row. All cells in
    // a table row share that number; table headers do not consume a number.
    val factNumbers = remember(lines) {
        buildMap<String, Int> {
            var next = 1
            lines.forEach { line ->
                when {
                    line.fact != null -> put(line.fact.id, next++)
                    line.rowName != null -> {
                        line.table.forEach { put(it.id, next) }
                        next++
                    }
                }
            }
        }
    }
    // Right-to-left is decided once per table, so its header and rows line up.
    val tableRtl = remember(lines) {
        lines.filter { it.tableTitle != null }.associate { title ->
            title.tableKey to title.table.any { containsPersianArabic(it.rowName + it.colName + it.displayText()) }
        }
    }

    // The main reader query intentionally omits image blobs. Fetch only image data
    // belonging to visible fact lines or visible table rows, and cache each lookup.
    LaunchedEffect(book, chapter, lines, readerState, search) {
        if (search) return@LaunchedEffect
        snapshotFlow {
            readerState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet()
        }.collect { visibleKeys ->
            val visibleIds = lines.asSequence()
                .filter { it.key in visibleKeys && it.tableTitle == null }
                .flatMap { line -> (line.fact?.let { listOf(it.id) } ?: line.table.map { it.id }).asSequence() }
                .distinct()
                .toSet()
            readerImages = readerImages.filterKeys { it in visibleIds }
            val missing = visibleIds.filterNot { it in noReaderImage || it in readerImages }
            if (missing.isNotEmpty()) {
                val loaded = withContext(Dispatchers.IO) { repo.readerImages(missing) }
                noReaderImage = noReaderImage + (missing - loaded.keys)
                readerImages = readerImages + loaded
            }
        }
    }

    val marksById = remember(hardMarks) { hardMarks.groupBy { it.factId } }
    val statesByChapter = remember(chapterDone) { chapterDone.groupBy { it.book to it.chapter } }
    val currentHard = remember(active, marksById, statesByChapter, round) {
        active.filter { f -> marksById[f.id]?.let { isFactHardNow(f, it, statesByChapter[f.book to f.chapter].orEmpty(), round) } == true }.mapTo(HashSet()) { it.id }
    }
    val wasHard = remember(active, marksById, statesByChapter, round) {
        active.filter { f -> marksById[f.id]?.let { wasFactHard(f, it, statesByChapter[f.book to f.chapter].orEmpty(), round) } == true }.mapTo(HashSet()) { it.id }
    }
    var withImage by remember { mutableStateOf(emptySet<String>()) }
    val orderKey = remember(active) { screenOrderKey(active) }
    // Screen-order units by book, recomputed only when screen order changes.
    val screenUnitsByBook = remember(orderKey) {
        active.map { it.book }.distinct().associateWith { b -> repo.screenOrderUnits(active, b) }
    }
    val unitOfId = remember(screenUnitsByBook) {
        HashMap<String, Int>().apply {
            screenUnitsByBook.values.forEach { units -> units.forEachIndexed { i, unit -> unit.forEach { put(it, i) } } }
        }
    }
    val focusState = remember(round) { mutableStateOf(prefs.getBoolean("focus_r$round", round >= 3)) }
    var focusChoice by focusState
    // What Focus hides: not counted, does not block ✓, and Continue skips it.
    val hidden: Set<String> = remember(active, screenUnitsByBook, earlierIds, currentHard, focusChoice) {
        if (!focusChoice) emptySet() else hiddenUnitIds(
            screenUnitsByBook.values.flatten(),
            active.filter { isFocusHidden(it, currentHard, earlierIds) }.mapTo(HashSet()) { it.id },
        )
    }
    val openTopicsState = remember(book, chapter, round) { mutableStateOf(emptySet<String>()) }
    var openTopics by openTopicsState
    val focusOn = focusChoice && chapter >= 0
    val kept = remember(lines, focusOn, currentHard, earlierIds) {
        if (focusOn) focusLines(lines, currentHard, earlierIds) else lines
    }
    val keptKeys = remember(kept, lines, revealId) {
        val keys = kept.mapTo(HashSet()) { it.key }
        revealId?.let { id -> lines.filter { it.tableTitle == null && (it.fact?.id == id || it.table.any { c -> c.id == id }) }.forEach { row -> keys.add(row.key); lines.filter { it.tableTitle != null && it.tableKey == row.tableKey }.forEach { keys.add(it.key) } } }
        keys as Set<String>
    }
    val itemKeys = remember(lines, keptKeys, openTopics, focusOn) { readerItemKeys(lines, if (focusOn) keptKeys else null, openTopics) }

    LaunchedEffect(book, chapter, lines.isNotEmpty(), selectedTableName, tablesBookChoice, jumpToFactId, search) {
        if (chapter == -1) lastView = ""
        if (chapter != -1 && !search) {
            readerScrollReady = false
            val viewKey = "$book|$chapter|$selectedTableName|$tablesBookChoice"
            val jumpId = jumpToFactId
            val jumpIndex = if (jumpId != null) {
                itemKeys.indexOfFirst { (_, line) ->
                    line != null && line.tableTitle == null && (line.fact?.id == jumpId || line.table.any { it.id == jumpId })
                }.takeIf { it >= 0 }
            } else null
            if (jumpIndex != null) {
                readerState.scrollToItem(jumpIndex, 0)
                lastView = viewKey
                jumpToFactId = null
            } else if (restoreReaderPosition && itemKeys.isNotEmpty()) {
                val requestedIndex = prefs.getInt("scroll_index", 0)
                val safeIndex = safeReaderStartIndex(requestedIndex, itemKeys.size)
                val offset = if (safeIndex == requestedIndex) prefs.getInt("scroll_offset", 0).coerceAtLeast(0) else 0
                readerState.scrollToItem(safeIndex, offset)
                lastView = viewKey
                restoreReaderPosition = false
            } else if (lastView != viewKey && itemKeys.isNotEmpty()) {
                readerState.scrollToItem(0)
                lastView = viewKey
            }
            if (jumpId != null && itemKeys.isNotEmpty()) jumpToFactId = null
            readerScrollReady = true
        } else {
            readerScrollReady = false
        }
    }

    val atRoot = !search && !deletedView && chapter == -1 && !tablesView
    LaunchedEffect(atRoot) { onRoot(atRoot) }
    val allMarked = remember(marksById) { marksById.mapValues { (_, rows) -> rows.map { it.roundNumber }.sorted() } }
    val byBook = remember(active) { active.groupBy { it.book } }
    LaunchedEffect(orderKey) { withImage = repo.imageIds() }
    val pagesUsed = remember(byBook, withImage) { byBook.mapValues { estimatePages(it.value, withImage) } }
    val shares = remember(byBook, pageCounts) {
        val lastPages = byBook.entries.mapNotNull { (name, rows) -> bookNumber(name)?.let { n -> n to rows.maxOf { it.page } } }.toMap()
        bookShares(pageCounts.ifEmpty { lastPages })
    }
    // Do not build a complete PDF while entering Facts. Large fact collections and
    // embedded images made this eager background calculation an avoidable crash risk.
    // The exact page count is calculated only when the user opens Print / Save PDF.
    val printPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            val sourceFacts = pdfFacts ?: active
            scope.launch(Dispatchers.IO) {
                val result = runCatching {
                    val output = context.contentResolver.openOutputStream(uri) ?: error("Could not create the PDF file.")
                    val counted = ui.printJob.file?.takeIf { it.exists() && it.length() > 0 }
                    output.use { out ->
                        if (counted != null) {
                            counted.inputStream().use { it.copyTo(out) }
                            counted.delete()
                            ui.printSummary
                        } else {
                            // The screen was rebuilt while choosing the file: make the PDF again.
                            FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks, face = ui.pdfFace).write(sourceFacts, currentHard, out)
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    pdfFacts = null
                    result.onSuccess { saved -> message = context.getString(R.string.v_pdf_saved_final_70_pages, (saved.final70Pages).toString(), (saved.tablePages).toString()) }
                    result.onFailure { error -> message = error.message ?: "The PDF was not saved. Free some space and try again." }
                }
            }
        } else {
            pdfFacts = null
        }
    }
    val done = chapterDone.any { it.roundNumber == round && it.book == book && it.chapter == chapter && it.done }

    // Every (book, chapter) pair that still has facts and is not Done for the current round.
    val incompleteForRound = remember(active, chapterDone, round) {
        active
            .map { it.book to it.chapter }
            .distinct()
            .filter { (b, ch) ->
                chapterDone.none { it.roundNumber == round && it.book == b && it.chapter == ch && it.done }
            }
            .sortedWith(compareBy({ it.first.lowercase() }, { it.second }))
    }
    val allChaptersDoneForRound = incompleteForRound.isEmpty() && active.isNotEmpty()
    // Round 2+: only chapters that still have starred facts need to be Done.
    val incompleteStarredForRound = remember(active, chapterDone, round) {
        active
            .map { it.book to it.chapter }
            .distinct()
            .filter { (b, ch) ->
                val hasStars = active.any { it.book == b && it.chapter == ch && it.displayStars() > 0 }
                if (!hasStars) false
                else chapterDone.none { it.roundNumber == round && it.book == b && it.chapter == ch && it.done }
            }
            .sortedWith(compareBy({ it.first.lowercase() }, { it.second }))
    }
    val allStarredChaptersDoneForRound = incompleteStarredForRound.isEmpty() && active.isNotEmpty()
    val canAdvanceRound = if (round <= 1) allChaptersDoneForRound else allStarredChaptersDoneForRound

    val booksDoneCount = remember(active, chapterDone, round) {
        books.count { name ->
            val chs = active.filter { it.book == name }.map { it.chapter }.distinct()
            chs.isNotEmpty() && chs.all { ch ->
                chapterDone.any { it.roundNumber == round && it.book == name && it.chapter == ch && it.done }
            }
        }
    }

    val openUnitByBook = remember(screenUnitsByBook, studiedIds, hidden) { screenUnitsByBook.mapValues { firstOpenUnit(it.value, studiedIds, hidden) } }
    val entries = remember(active) { searchEntries(active) }
    val searchResults = remember(entries, query, filter, searchBook, searchStars, markFilter, currentHard) {
        val criteria = SearchCriteria(searchBook, query, filter, searchStars, markFilter)
        entries.filter { it.matches(criteria, currentHard) }
    }
    LaunchedEffect(search, searchResults, searchState) {
        if (!search) return@LaunchedEffect
        snapshotFlow { searchState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet() }
            .collect { visibleKeys ->
                val ids = searchResults.asSequence().filter { it.key in visibleKeys }.flatMap { it.cells.asSequence() }.map { it.id }.toSet()
                readerImages = readerImages.filterKeys { it in ids }
                val missing = ids.filterNot { it in noReaderImage || it in readerImages }
                if (missing.isNotEmpty()) {
                    val loaded = withContext(Dispatchers.IO) { repo.readerImages(missing.toList()) }
                    noReaderImage = noReaderImage + (missing - loaded.keys)
                    readerImages = readerImages + loaded
                }
            }
    }

    val frame = FactsFrame(
        context = context,
        scope = scope,
        vm = vm,
        repo = repo,
        prefs = prefs,
        snackbar = snackbar,
        readerState = readerState,
        searchState = searchState,
        ui = ui,
        focusState = focusState,
        openTopicsState = openTopicsState,
        importPicker = importPicker,
        backupPicker = backupPicker,
        restorePicker = restorePicker,
        exportPicker = exportPicker,
        pagesPicker = pagesPicker,
        printPicker = printPicker,
        all = all,
        active = active,
        books = books,
        studiedIds = studiedIds,
        earlierIds = earlierIds,
        chapters = chapters,
        currentChapter = currentChapter,
        tableNames = tableNames,
        chapterRows = chapterRows,
        lines = lines,
        factNumbers = factNumbers,
        tableRtl = tableRtl,
        currentHard = currentHard,
        wasHard = wasHard,
        screenUnitsByBook = screenUnitsByBook,
        unitOfId = unitOfId,
        hidden = hidden,
        focusOn = focusOn,
        keptKeys = keptKeys,
        atRoot = atRoot,
        allMarked = allMarked,
        byBook = byBook,
        statesByChapter = statesByChapter,
        pagesUsed = pagesUsed,
        shares = shares,
        done = done,
        incompleteForRound = incompleteForRound,
        incompleteStarredForRound = incompleteStarredForRound,
        canAdvanceRound = canAdvanceRound,
        booksDoneCount = booksDoneCount,
        openUnitByBook = openUnitByBook,
        searchResults = searchResults,
    )
    BackHandler(enabled = search || deletedView || chapter != -1 || book != null || tablesView) {
        when {
            deletedView -> deletedView = false
            search -> { search = false; query = "" }
            returnToSearch && chapter >= 0 -> frame.backToSearch()
            chapter == -2 -> { chapter = -1; selectedTableName = null; tablesView = true }
            chapter >= 0 -> chapter = -1
            tablesView -> { tablesView = false; tablesBookChoice = null; selectedTableName = null }
            book != null -> book = null
        }
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            FactsBottomBar(frame)
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
            FactsTopBar(frame, onBack)
            when {
                deletedView -> FactsDeletedView(frame)
                search -> FactsSearchView(frame)
                tablesView && chapter == -1 -> FactsTablesView(frame)
                chapter == -1 && book == null -> FactsBooksView(frame)
                chapter == -1 && book != null -> FactsChapterList(frame)
                else -> FactsChapterView(frame)
            }
        }
        }
    }

    FactsMenuDialogs(frame)
    FactsPrintOptions(frame)
    FactsEditDialogs(frame)
}
