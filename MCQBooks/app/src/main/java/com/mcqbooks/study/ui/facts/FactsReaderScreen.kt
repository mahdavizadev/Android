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

private data class ReaderChapter(val number: Int, val title: String, val facts: List<FactEntity>)
private const val ALL_BOOKS_TABLES = "__all_books_tables__"

@Composable
private fun ZoomableFactImage(encoded: String, onDismiss: () -> Unit) {
    var scale by remember(encoded) { mutableFloatStateOf(1f) }
    var offsetX by remember(encoded) { mutableFloatStateOf(0f) }
    var offsetY by remember(encoded) { mutableFloatStateOf(0f) }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, encoded) {
        value = withContext(Dispatchers.IO) { runCatching { val bytes = Base64.getMimeDecoder().decode(encoded); BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
    }
    Dialog(onDismissRequest = onDismiss) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black), contentAlignment = Alignment.Center) {
            bitmap?.let { image -> Image(image, "Zoomed fact illustration", Modifier.fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY)
                .pointerInput(encoded) { detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 8f)
                    offsetX = if (scale > 1f) offsetX + pan.x else 0f
                    offsetY = if (scale > 1f) offsetY + pan.y else 0f
                } }, contentScale = ContentScale.Fit) }
            McqTextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd)) { Text("Close", color = androidx.compose.ui.graphics.Color.White) }
        }
    }
}

private fun readerAnnotatedFactText(raw: String, hide: Boolean): AnnotatedString {
    val rtl = containsPersianArabic(raw)
    if (hide) return AnnotatedString(readerFactText(raw, true))
    return buildAnnotatedString {
        var from = 0
        while (from < raw.length) {
            val start = raw.indexOf("{{", from)
            if (start < 0) {
                append(readerBidiText(raw.substring(from), rtl))
                break
            }
            append(readerBidiText(raw.substring(from, start), rtl))
            val close = raw.indexOf("}}", start + 2)
            if (close < 0) {
                append(readerBidiText(raw.substring(start + 2), rtl))
                break
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(readerBidiText(raw.substring(start + 2, close), rtl))
            }
            from = close + 2
        }
    }
}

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
    var round by remember { mutableIntStateOf(2) }
    var hardMarks by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactHardEntity>()) }
    var chapterDone by remember { mutableStateOf(emptyList<com.mcqbooks.study.data.db.FactsChapterStateEntity>()) }
    var studiedMarks by remember { mutableStateOf(emptyList<FactStudiedEntity>()) }
    // ✓ belongs to a round: everything below counts the current round only.
    val studiedIds: Set<String> = remember(studiedMarks, round) { studiedMarks.filter { it.roundNumber == round }.mapTo(HashSet()) { it.factId } }
    val earlierIds: Set<String> = remember(studiedMarks, round) { studiedMarks.filter { it.roundNumber < round }.mapTo(HashSet()) { it.factId } }
    val snackbar = remember { SnackbarHostState() }
    var showSizes by remember { mutableStateOf(false) }
    var includeRows by rememberSaveable { mutableStateOf(false) }
    var removeRequest by remember { mutableStateOf<List<SearchEntry>?>(null) }
    var jumpToFactId by remember { mutableStateOf<String?>(null) }
    var chapterBatchTarget by remember { mutableStateOf<ReaderChapter?>(null) } // CHAPTER_BATCH_STUDIED
    var book by rememberSaveable { mutableStateOf<String?>(null) }
    var chapter by rememberSaveable { mutableIntStateOf(-1) }
    var tablesView by rememberSaveable { mutableStateOf(false) }
    var tablesBookChoice by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedTableName by rememberSaveable { mutableStateOf<String?>(null) }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("All") }
    var menu by remember { mutableStateOf(false) }
    var deletedView by rememberSaveable { mutableStateOf(false) }
    var hide by remember { mutableStateOf(repo.hideMode()) }
    var textSize by remember { mutableIntStateOf(prefs.getInt("text_size", 18)) }
    var pdfTextSize by rememberSaveable { mutableIntStateOf(10) }
    var printSelection by rememberSaveable { mutableStateOf(FactsPrintSelection.BOTH) }
    var joinBooks by rememberSaveable { mutableStateOf(false) }
    var printCounted by rememberSaveable { mutableStateOf(false) }
    var printOptions by remember { mutableStateOf(false) }
    var printSummary by remember { mutableStateOf(FactsFinal70PdfSummary(0, emptyMap(), emptyMap())) }
    var pdfFacts by remember { mutableStateOf<List<FactEntity>?>(null) }
    var editing by remember { mutableStateOf<FactEntity?>(null) }
    var deleting by remember { mutableStateOf<FactEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var addingTableRow by remember { mutableStateOf(false) }
    var importSummary by remember { mutableStateOf<FactsImportSummary?>(null) }
    var keptImportIds by remember { mutableStateOf(setOf<String>()) }
    var resolvedImportIds by remember { mutableStateOf(setOf<String>()) }
    var unmarkIds by remember { mutableStateOf<List<String>?>(null) }
    var searchBook by rememberSaveable { mutableStateOf<String?>(null) }
    var searchStars by rememberSaveable { mutableIntStateOf(0) }
    var markFilter by rememberSaveable { mutableStateOf(MarkFilter.ANY) }
    var bookMenu by remember { mutableStateOf(false) }
    var returnToSearch by rememberSaveable { mutableStateOf(false) }
    // Where Search was opened from, so Back after a search jump returns there.
    var fromBook by rememberSaveable { mutableStateOf<String?>(null) }
    var fromChapter by rememberSaveable { mutableIntStateOf(-1) }
    var fromTable by rememberSaveable { mutableStateOf<String?>(null) }
    var fromTablesBook by rememberSaveable { mutableStateOf<String?>(null) }
    var fromTablesView by rememberSaveable { mutableStateOf(false) }
    fun backToSearch() {
        returnToSearch = false
        book = fromBook
        chapter = fromChapter
        selectedTableName = fromTable
        tablesBookChoice = fromTablesBook
        tablesView = fromTablesView
        search = true
    }
    var revealId by rememberSaveable { mutableStateOf<String?>(null) }
    var pageCounts by remember { mutableStateOf(parsePageCounts(prefs.getString("book_pages", "").orEmpty())) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var showToolbar by remember { mutableStateOf(true) }
    var readerScrollReady by remember { mutableStateOf(false) }
    var restoreReaderPosition by remember { mutableStateOf(false) }
    var readerImages by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var noReaderImage by remember { mutableStateOf<Set<String>>(emptySet()) }
    var zoomedImage by remember { mutableStateOf<String?>(null) }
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
                if (it.conflicts.isEmpty()) message = "Imported: ${it.new} new, ${it.updated} updated; your choices were preserved."
                else { keptImportIds = emptySet(); resolvedImportIds = emptySet(); importSummary = it }
            }
                .onFailure { message = it.message ?: "Import failed." }
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                context.contentResolver.openOutputStream(uri, "wt")?.use { repo.backupTo(it) } ?: error("Could not save backup.")
            }.onSuccess { message = "Backup saved." }.onFailure { message = it.message ?: "Backup failed." }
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
            }.onSuccess { message = "Final 70 JSON exported." }.onFailure { message = it.message ?: "Export failed." }
        }
    }
    val pagesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.getOrNull()
            }.orEmpty()
            val counts = parsePageCounts(text)
            if (counts.isEmpty()) message = "No book sizes found. Choose PAGES.txt from your UPLOAD folder."
            else {
                pageCounts = counts
                prefs.edit().putString("book_pages", text).apply()
                message = "Sizes saved for ${counts.size} books."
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
    var focusChoice by remember(round) { mutableStateOf(prefs.getBoolean("focus_r$round", round >= 3)) }
    // What Focus hides: not counted, does not block ✓, and Continue skips it.
    val hidden: Set<String> = remember(active, screenUnitsByBook, earlierIds, currentHard, focusChoice) {
        if (!focusChoice) emptySet() else hiddenUnitIds(
            screenUnitsByBook.values.flatten(),
            active.filter { isFocusHidden(it, currentHard, earlierIds) }.mapTo(HashSet()) { it.id },
        )
    }
    var openTopics by remember(book, chapter, round) { mutableStateOf(emptySet<String>()) }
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

    var lastView by rememberSaveable { mutableStateOf("") }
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
    BackHandler(enabled = search || deletedView || chapter != -1 || book != null || tablesView) {
        when {
            deletedView -> deletedView = false
            search -> { search = false; query = "" }
            returnToSearch && chapter >= 0 -> backToSearch()
            chapter == -2 -> { chapter = -1; selectedTableName = null; tablesView = true }
            chapter >= 0 -> chapter = -1
            tablesView -> { tablesView = false; tablesBookChoice = null; selectedTableName = null }
            book != null -> book = null
        }
    }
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
                    output.use { FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks).write(sourceFacts, currentHard, it) }
                }
                withContext(Dispatchers.Main) {
                    pdfFacts = null
                    result.onSuccess { saved -> message = "PDF saved. Final 70: ${saved.final70Pages} pages; tables: ${saved.tablePages} pages." }
                    result.onFailure { error -> message = error.message ?: "PDF creation failed." }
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

    fun refreshMarks() { scope.launch { hardMarks = repo.allHardMarks(); chapterDone = repo.allChapterStates(); studiedMarks = repo.allStudied() } }
    val openUnitByBook = remember(screenUnitsByBook, studiedIds, hidden) { screenUnitsByBook.mapValues { firstOpenUnit(it.value, studiedIds, hidden) } }
    /** Only the first unit that is not fully studied can be marked. */
    fun canMarkFactStudied(f: FactEntity): Boolean {
        if (f.deleted) return false
        val unit = unitOfId[f.id] ?: return false
        val open = openUnitByBook[f.book] ?: -1
        val ids = screenUnitsByBook[f.book]?.getOrNull(unit) ?: return false
        return ids.any { it !in studiedIds } && (open < 0 || unit <= open)
    }
    fun isRowStudied(cells: List<FactEntity>): Boolean =
        cells.isNotEmpty() && cells.all { it.id in studiedIds }
    fun isRowPartiallyOrFullyStudied(cells: List<FactEntity>): Boolean =
        cells.any { it.id in studiedIds }
    fun canMarkRowStudied(cells: List<FactEntity>): Boolean = cells.any { it.id !in studiedIds && canMarkFactStudied(it) }
    fun addStudied(ids: List<String>) {
        val atRound = round
        studiedMarks = studiedMarks + ids.filterNot { it in studiedIds }.map { FactStudiedEntity(it, 0L, atRound) }
        scope.launch { repo.addStudied(ids, atRound) }
    }
    fun markStudied(f: FactEntity) {
        val units = screenUnitsByBook[f.book] ?: return
        unitOfId[f.id]?.let { addStudied(units[it]) }
    }
    fun studiedUpTo(f: FactEntity) { addStudied(idsThrough(screenUnitsByBook[f.book].orEmpty(), f.id, hidden)) }
    fun askUnmark(f: FactEntity) { unmarkIds = idsFrom(screenUnitsByBook[f.book].orEmpty(), f.id).filter { it in studiedIds } }
    fun hint(text: String) { android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_SHORT).show() }
    /** A tap only ever adds a mark. */
    fun tapStudied(f: FactEntity) {
        when {
            canMarkFactStudied(f) -> markStudied(f)
            f.id in studiedIds -> hint("Already ✓. Long press to change.")
            else -> hint("Mark earlier items first, or long press: Studied up to here.")
        }
    }
    fun markRowStudied(cells: List<FactEntity>) { cells.firstOrNull { it.id !in studiedIds && canMarkFactStudied(it) }?.let { markStudied(it) } }
    fun isFactSequentiallyRead(f: FactEntity): Boolean = f.id in studiedIds
    fun nextUnread(name: String): FactEntity? {
        val units = screenUnitsByBook[name] ?: return null
        val index = openUnitByBook[name] ?: -1
        if (index < 0) return null
        val id = units[index].firstOrNull() ?: return null
        return byBook[name]?.firstOrNull { it.id == id }
    }
    fun markChapterStudied(ch: ReaderChapter) {
        val name = ch.facts.firstOrNull()?.book ?: return
        val units = screenUnitsByBook[name].orEmpty()
        val ids = ch.facts.mapTo(HashSet()) { it.id }
        val first = units.indexOfFirst { unit -> unit.any { it in ids } }
        if (first < 0) return
        if (units.take(first).any { unit -> unit.any { it !in studiedIds } && unit.any { it !in hidden } }) {
            message = "Mark earlier chapters first, or long press a line: Studied up to here. Nothing was changed."
            return
        }
        addStudied(units.drop(first).takeWhile { unit -> unit.any { it in ids } }.flatten())
    }
    fun unmarkChapterStudied(ch: ReaderChapter) {
        val name = ch.facts.firstOrNull()?.book ?: return
        val ids = ch.facts.mapTo(HashSet()) { it.id }
        val first = screenUnitsByBook[name].orEmpty().firstOrNull { unit -> unit.any { it in ids } }?.firstOrNull() ?: return
        unmarkIds = idsFrom(screenUnitsByBook[name].orEmpty(), first).filter { it in studiedIds }
    }
    fun trySetRound(target: Int) {
        val next = target.coerceIn(FIRST_FACTS_ROUND, LAST_FACTS_ROUND)
        if (next == round) {
            message = "Already on round $round."
            return
        }
        if (next < round) {
            // Going backward is always allowed (review an earlier round).
            round = next
            prefs.edit().putInt("round", round).apply()
            scope.launch { repo.ensureRound(round); refreshMarks() }
            message = "Back to round $round (review)."
            return
        }
        // Only one step forward at a time, and only when every chapter of every book is Done.
        if (next > round + 1) {
            message = "Move one round at a time. Finish round $round, then go to ${round + 1}."
            return
        }
        if (!canAdvanceRound) {
            if (round <= 1) {
                val sample = incompleteForRound.take(5).joinToString("; ") { (b, ch) ->
                    if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
                }
                val more = if (incompleteForRound.size > 5) " (+${incompleteForRound.size - 5} more)" else ""
                message = "Round 1 needs every chapter Done before round 2 ($booksDoneCount/${books.size} books). Still open: $sample$more"
            } else {
                val sample = incompleteStarredForRound.take(5).joinToString("; ") { (b, ch) ->
                    if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
                }
                val more = if (incompleteStarredForRound.size > 5) " (+${incompleteStarredForRound.size - 5} more)" else ""
                message = "Round $round → next: finish chapters that still have stars ($sample$more). Non-starred chapters are optional."
            }
            return
        }
        round = next
        prefs.edit().putInt("round", round).apply()
        scope.launch { repo.ensureRound(round); refreshMarks() }
        message = "Now on round $round. All books move together."
    }
    fun openChapter(name: String, n: Int, restorePosition: Boolean = false) {
        readerScrollReady = false
        revealId = null
        returnToSearch = false
        restoreReaderPosition = restorePosition
        book = name
        chapter = n
        if (!restorePosition) prefs.edit().putString("last_book", name).putInt("last_chapter", n).putInt("scroll_index", 0).putInt("scroll_offset", 0).apply()
    }

    val entries = remember(active) { searchEntries(active) }
    val searchResults = remember(entries, query, filter, searchBook, searchStars, markFilter, currentHard) {
        val criteria = SearchCriteria(searchBook, query, filter, searchStars, markFilter)
        entries.filter { it.matches(criteria, currentHard) }
    }
    /** The one wording for a book's Final 70 size, used by Search and Book sizes. A share needs PAGES.txt. */
    fun sizeText(name: String): String {
        val share = if (pageCounts.isEmpty()) null else bookNumber(name)?.let { shares[it] }
        return "≈ %.1f pages".format(pagesUsed[name] ?: 0.0) + if (share == null) "" else " · share %.1f".format(share)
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

    /** A table row without sideways scrolling: name and value side by side, or "column: value" lines under the name. */
    @Composable
    fun TableRow(number: String, name: String, columns: List<String>, cells: List<FactEntity>, rtl: Boolean, onCellTap: (FactEntity) -> Unit) {
        val rowStudied = isRowStudied(cells)
        val action = studiedRowButtonAction(canMarkRowStudied(cells), isRowPartiallyOrFullyStudied(cells))
        val all70 = cells.all { it.displayFinal70() }
        val names = columns.distinctBy { it.trim().lowercase(java.util.Locale.ROOT) }
        val byColumn = cells.groupBy { it.colName.trim().lowercase(java.util.Locale.ROOT) }
        val cellView: @Composable (FactEntity, String?, Modifier) -> Unit = { cell, label, modifier ->
            ReaderTableCell(
                cell, hide, textSize, cell.id in currentHard, cell.id in wasHard, allMarked[cell.id].orEmpty(),
                modifier, label = label, rowRtl = rtl,
                onTap = { onCellTap(cell) }, onImageClick = { zoomedImage = it },
                on70 = { yes -> scope.launch { repo.setFinal70(cell.id, yes) } },
                onEdit = { editing = cell }, onDelete = { deleting = cell }, image = readerImages[cell.id],
                rowStudied = cell.id in studiedIds,
                canMarkRow = canMarkRowStudied(cells),
                onMarkRowStudied = { markRowStudied(cells) },
                onUnmarkRowStudied = { askUnmark(cell) },
                onStudiedUpTo = { studiedUpTo(cell) },
                onToggleHard = { scope.launch { repo.toggleHard(cell.id, round); refreshMarks() } },
            )
        }
        val rowName: @Composable (Modifier) -> Unit = { modifier ->
            val nameRtl = containsPersianArabic(name)
            Text(readerBidiText(name, nameRtl), modifier.padding(horizontal = 6.dp, vertical = 6.dp), fontSize = (textSize - 1).sp,
                fontWeight = FontWeight.SemiBold,
                style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (nameRtl) TextDirection.Rtl else TextDirection.Ltr),
                color = if (rowStudied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    SeventyButton(number, selected = all70, partial = cells.any { it.displayFinal70() },
                        onClick = { scope.launch { repo.setFinal70(cells.map { it.id }, !all70) } })
                    if (names.size <= 1) {
                        rowName(Modifier.weight(0.4f))
                        Column(Modifier.weight(0.6f)) { cells.forEach { cellView(it, null, Modifier.fillMaxWidth()) } }
                    } else rowName(Modifier.weight(1f))
                    StudiedButton(rowStudied, enabled = action != StudiedRowButtonAction.NONE) {
                        when (action) {
                            StudiedRowButtonAction.MARK -> markRowStudied(cells)
                            StudiedRowButtonAction.UNMARK -> hint("Already ✓. Long press a cell to change.")
                            StudiedRowButtonAction.NONE -> Unit
                        }
                    }
                }
                if (names.size > 1) names.forEach { column ->
                    byColumn[column.trim().lowercase(java.util.Locale.ROOT)].orEmpty().forEach { cell ->
                        cellView(cell, column, Modifier.fillMaxWidth().padding(start = 40.dp, end = 4.dp))
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            val name = book
            if (!search && !deletedView && !tablesView && chapter >= 0 && name != null) {
                val index = chapters.indexOfFirst { it.number == chapter }
                BottomActionBar {
                    BarAction(label = "Previous", icon = R.drawable.ic_study_prev, enabled = index > 0,
                        onClick = { if (index > 0) openChapter(name, chapters[index - 1].number) }, modifier = Modifier.weight(1f))
                    McqButton(onClick = {
                        val number = chapter
                        val atRound = round
                        val wasDone = done
                        val chapterIds = currentChapter?.facts.orEmpty().map { it.id }
                        scope.launch {
                            repo.setChapterDone(atRound, name, number, !wasDone)
                            // Done also ticks the whole chapter for this round. Turning Done off keeps the ✓.
                            val added = if (wasDone) emptyList() else repo.addStudied(chapterIds, atRound)
                            refreshMarks()
                            if (wasDone) return@launch
                            if (index < chapters.lastIndex) openChapter(name, chapters[index + 1].number)
                            else {
                                chapter = -1
                                val open = chapters.any { ch -> ch.number != number && chapterDone.none { it.roundNumber == atRound && it.book == name && it.chapter == ch.number && it.done } }
                                if (!open && byBook[name].orEmpty().any { it.tableName.isNotBlank() }) {
                                    tablesBookChoice = name
                                    tablesView = true
                                    message = "All chapters done. Now review the tables."
                                } else message = "Chapter marked Done for round $atRound."
                            }
                            snackbar.currentSnackbarData?.dismiss()
                            val result = snackbar.showSnackbar("Done · ${added.size} ticked", actionLabel = "Undo", duration = SnackbarDuration.Long)
                            if (result == SnackbarResult.ActionPerformed) {
                                repo.removeStudied(added, atRound)
                                repo.setChapterDone(atRound, name, number, false)
                                refreshMarks()
                            }
                        }
                    }, modifier = Modifier.weight(1.6f).heightIn(min = 48.dp)) { if (done) IconLabel(R.drawable.ic_check, "Done (undo)") else Text("Done", maxLines = 1) }
                    BarAction(label = "Next", icon = R.drawable.ic_study_next, enabled = index < chapters.lastIndex,
                        onClick = { if (index < chapters.lastIndex) openChapter(name, chapters[index + 1].number) }, modifier = Modifier.weight(1f))
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (chapter < 0 || showToolbar || search || deletedView || tablesView) Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val inner = search || deletedView || chapter != -1 || book != null || tablesView
                BarAction(label = if (inner) "Back" else "Close", icon = R.drawable.ic_back, onClick = {
                    if (deletedView) deletedView = false
                    else if (search) { search = false; query = "" }
                    else if (returnToSearch && chapter >= 0) backToSearch()
                    else if (chapter == -2) { chapter = -1; selectedTableName = null; tablesView = true }
                    else if (chapter >= 0) chapter = -1
                    else if (tablesView) { tablesView = false; tablesBookChoice = null }
                    else if (book != null) book = null
                    else onBack()
                })
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        when { deletedView -> "Deleted"; search -> "Search"; tablesView && tablesBookChoice == null -> "Tables · Choose book"; tablesView -> if (tablesBookChoice == ALL_BOOKS_TABLES) "Tables · All books" else "Tables · ${tablesBookChoice}"; chapter == -2 -> "Table: ${selectedTableName.orEmpty()}"; chapter >= 0 -> "Ch $chapter: ${embeddedBidiText(currentChapter?.title.orEmpty())}"; book != null -> book!!; else -> "Facts" },
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    val count = if (chapter >= 0 && book != null) {
                        val bookFacts = byBook[book].orEmpty().filterNot { it.id in hidden }
                        " · ${bookFacts.count { it.id in studiedIds }}/${bookFacts.size}"
                    } else ""
                    Text("R$round$count", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
                if (atRoot) com.mcqbooks.study.ui.common.SettingsGear()
                if (chapter != -1 && !search) BarAction(
                    label = if (hide) "Show" else "Hide",
                    icon = if (hide) R.drawable.ic_facts_show else R.drawable.ic_facts_hide,
                    selected = hide,
                    onClick = { hide = !hide; repo.setHideMode(hide) },
                )
                if (!search) BarAction(label = "Search", icon = R.drawable.ic_facts_search, onClick = { deletedView = false; search = true })
                if (chapter == -1 && !tablesView && !search) BarAction(label = "Tables", icon = R.drawable.ic_facts_tables, onClick = { tablesBookChoice = book; tablesView = true })
                if (chapter >= 0) BarAction(
                    label = "≈${kotlin.math.ceil(pagesUsed.values.sum()).toInt()}/70", glyph = "70",
                    description = "Book sizes", onClick = { showSizes = true },
                )
                if (chapter >= 0) BarAction(
                    label = "Focus", icon = R.drawable.ic_facts_focus, selected = focusChoice,
                    onClick = { focusChoice = !focusChoice; prefs.edit().putBoolean("focus_r$round", focusChoice).apply() },
                )
                BarAction(label = "Menu", icon = R.drawable.ic_study_more, onClick = { menu = true })
            }
            when {
                deletedView -> {
                    val removed = all.filter { it.deleted }.sortedWith(compareBy<FactEntity>({ it.book.lowercase() }, { it.page }, { it.sortOrder }))
                    if (removed.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { Text("Nothing is deleted.") }
                    else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                        items(removed, key = { "deleted-${it.id}" }) { f ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("${f.book} · p.${f.page}", style = MaterialTheme.typography.labelSmall)
                                    Text(f.displayText())
                                }
                                McqTextButton(onClick = { scope.launch { repo.restore(f.id) } }) { Text("Restore") }
                            }
                            HorizontalDivider()
                        }
                    }
                }
                search -> {
                    ReaderField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), label = "Search facts", singleLine = true)
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box {
                            FilterChip(selected = searchBook != null, onClick = { bookMenu = true }, label = { Text(searchBook ?: "All books") })
                            DropdownMenu(bookMenu, { bookMenu = false }) {
                                DropdownMenuItem(text = { Text("All books") }, onClick = { searchBook = null; bookMenu = false })
                                books.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { searchBook = name; bookMenu = false }) }
                            }
                        }
                        listOf("All", "In 70", "Not in 70", "Hard", "Hard but not in 70").forEach { value ->
                            FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(value) })
                        }
                        (1..3).forEach { n ->
                            FilterChip(selected = searchStars == n, onClick = { searchStars = if (searchStars == n) 0 else n }, label = { Text("★".repeat(n)) })
                        }
                        listOf(MarkFilter.NONE to "No # mark", MarkFilter.ONE to "#1", MarkFilter.TWO_PLUS to "#2+").forEach { (value, label) ->
                            FilterChip(selected = markFilter == value, onClick = { markFilter = if (markFilter == value) MarkFilter.ANY else value }, label = { Text(label) })
                        }
                    }
                    searchBook?.let { name ->
                        Text("Final 70: ${sizeText(name)}", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
                    }
                    if (filter == "In 70") {
                        val removable = removableFrom70(searchResults, includeRows)
                        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
                            McqTextButton(onClick = { removeRequest = removable }, enabled = removable.isNotEmpty()) { Text("Remove all shown from 70") }
                            Row(Modifier.heightIn(min = 40.dp).clickable(role = Role.Checkbox) { includeRows = !includeRows }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = includeRows, onCheckedChange = null)
                                Text("Include table rows", Modifier.padding(start = 6.dp, end = 6.dp), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("${searchResults.size} found · tap to open in its chapter", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 14.dp))
                    LazyColumn(Modifier.weight(1f), state = searchState, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        itemsIndexed(searchResults, key = { _, entry -> entry.key }) { index, entry ->
                            val f = entry.first
                            val open = {
                                fromBook = book
                                fromChapter = chapter
                                fromTable = selectedTableName
                                fromTablesBook = tablesBookChoice
                                fromTablesView = tablesView
                                tablesView = false
                                jumpToFactId = f.id
                                openChapter(f.book, f.chapter)
                                revealId = f.id
                                returnToSearch = true
                                search = false
                            }
                            Column {
                                Text(
                                    "${f.book} · p.${f.page}" + (if (f.chapter > 0) " · ch.${f.chapter}" else "") +
                                        (if (entry.isRow) "\n${f.tableName}" else "\n${f.topic}"),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.fillMaxWidth().clickable(onClick = open).padding(top = 6.dp),
                                )
                                if (entry.isRow) {
                                    TableRow(
                                        (index + 1).toString(), f.rowName, entry.cells.map { it.colName.trim() }, entry.cells,
                                        rtl = entry.cells.any { containsPersianArabic(it.rowName + it.colName + it.displayText()) },
                                        onCellTap = { open() },
                                    )
                                } else ReaderFactLine(f, (index + 1).toString(), hide, textSize, f.id in currentHard, f.id in wasHard, allMarked[f.id].orEmpty(), image = readerImages[f.id], onImageClick = { zoomedImage = it }, onTap = open, on70 = { yes -> scope.launch { repo.setFinal70(f.id, yes) } }, onEdit = { editing = f }, onDelete = { deleting = f }, studied = isFactSequentiallyRead(f), canMarkStudied = canMarkFactStudied(f), onMarkStudied = { markStudied(f) }, onUnmarkStudied = { askUnmark(f) }, onToggleHard = { scope.launch { repo.toggleHard(f.id, round); refreshMarks() } }, onStudiedUpTo = { studiedUpTo(f) })
                            }
                        }
                    }
                }
                tablesView && chapter == -1 -> {
                    when {
                        tablesBookChoice == null -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                            item { McqTextButton(onClick = { tablesBookChoice = ALL_BOOKS_TABLES }) { Text("All books") } }
                            items(books, key = { "table-book-$it" }) { name -> McqTextButton(onClick = { tablesBookChoice = name }) { Text(name) } }
                        }
                        else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                            items(tableNames, key = { "table-name-$it" }) { name ->
                                McqTextButton(onClick = { selectedTableName = name; chapter = -2; readerScrollReady = false; tablesView = false }) {
                                    Text(name, fontWeight = FontWeight.SemiBold)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                }
                chapter == -1 && book == null -> {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("Round $round", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            (FIRST_FACTS_ROUND..LAST_FACTS_ROUND).forEach { n ->
                                FilterChip(
                                    selected = round == n,
                                    onClick = { trySetRound(n) },
                                    enabled = n <= round || (n == round + 1 && canAdvanceRound),
                                    label = { Text("$n") },
                                )
                            }
                            Spacer(Modifier.weight(1f))
                            McqTextButton(onClick = {
                                val last = prefs.getString("last_book", null)
                                val order = if (last != null && last in books) listOf(last) + (books - last) else books
                                val next = order.firstNotNullOfOrNull { nextUnread(it) }
                                if (next != null) {
                                    openChapter(next.book, next.chapter, restorePosition = false)
                                    jumpToFactId = next.id
                                } else {
                                    val c = prefs.getInt("last_chapter", -1)
                                    if (last != null && c >= 0 && active.any { it.book == last && it.chapter == c }) openChapter(last, c, restorePosition = true)
                                    else message = "All facts are marked studied."
                                }
                            }) { Text("Continue") }
                        }
                        Text(
                            when {
                                canAdvanceRound && round < LAST_FACTS_ROUND -> "Round $round ready — you can move to the next round."
                                round <= 1 -> "Round 1: mark every chapter Done (see all facts). Progress: $booksDoneCount/${books.size} books."
                                else -> "Round $round: mark Done on chapters that still have stars (${incompleteStarredForRound.size} left)."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        item("total") {
                            Column(Modifier.padding(bottom = 6.dp)) {
                                Text("Final 70 so far: ≈ %.1f pages (suggested 70)".format(pagesUsed.values.sum()), style = MaterialTheme.typography.titleSmall)
                                if (pageCounts.isEmpty()) Text("Suggested pages per book are rough. Menu › Book sizes to add PAGES.txt.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        items(books, key = { it }) { name ->
                            val rows = byBook[name].orEmpty()
                            val hard = rows.count { it.id in currentHard }
                            val bookChapters = rows.map { it.chapter }.distinct()
                            val completed = bookChapters.count { ch -> statesByChapter[name to ch].orEmpty().any { it.roundNumber == round && it.done } }
                            val counted = rows.filterNot { it.id in hidden }
                            val studied = counted.count { isFactSequentiallyRead(it) }
                            val used = pagesUsed[name] ?: 0.0
                            val share = bookNumber(name)?.let { shares[it] }
                            Card(onClick = { book = name }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        Text(if (completed == bookChapters.size) "Round $round ✓" else "$completed/${bookChapters.size} chapters", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                                    }
                                    SoftProgress(if (counted.isEmpty()) 0f else studied.toFloat() / counted.size, Modifier.fillMaxWidth())
                                    Text("$studied/${counted.size} studied  ·  $hard Hard", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        if (share == null) "≈ %.1f pages".format(used)
                                        else "≈ %.1f of %.1f suggested pages  ·  %.1f %s".format(used, share, kotlin.math.abs(used - share), if (used > share) "over" else "to spare"),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (share != null && used > share) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                chapter == -1 && book != null -> {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                        McqTextButton(onClick = { book = null }) { Text("All books") }
                        Text(
                            "Round $round · ${chapters.count { ch -> chapterDone.any { it.roundNumber == round && it.book == book && it.chapter == ch.number && it.done } }}/${chapters.size} chapters done",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                        items(chapters, key = { it.number }) { ch ->
                            val hard = ch.facts.count { it.id in currentHard }
                            val in70 = ch.facts.count { it.displayFinal70() }
                            val isDone = chapterDone.any { it.roundNumber == round && it.book == book && it.chapter == ch.number && it.done }
                            val chCounted = ch.facts.filterNot { it.id in hidden }
                            val chStudied = chCounted.count { isFactSequentiallyRead(it) }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            val next = nextUnread(book!!)
                                            openChapter(book!!, ch.number)
                                            if (next != null && next.chapter == ch.number) jumpToFactId = next.id
                                        },
                                        onLongClick = { chapterBatchTarget = ch },
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 4.dp)) {
                                    Text(if (ch.number == 0) "Unchaptered" else "Chapter ${ch.number}: ${embeddedBidiText(ch.title)}", fontWeight = FontWeight.SemiBold)
                                    Text("$chStudied/${chCounted.size} studied  ·  $hard Hard  ·  $in70 in 70", style = MaterialTheme.typography.bodySmall)
                                }
                                Text(
                                    if (isDone) "Done ✓" else "Open",
                                    color = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                            HorizontalDivider()
                        }
                        val tableCount = byBook[book].orEmpty().filter { it.tableName.isNotBlank() }.distinctBy { it.tableName.trim().lowercase() }.size
                        if (tableCount > 0) item("review-tables") {
                            McqButton(onClick = { tablesBookChoice = book; tablesView = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                                Text("Review tables ($tableCount) · after the last chapter")
                            }
                        }
                    }
                }
                else -> {
                    if (chapterRows.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(if (chapter == -2) "No rows in this table." else "No facts in this chapter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else LazyColumn(state = readerState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                        var lastTopic = ""
                        lines.forEach { line ->
                            val visible = !focusOn || line.key in keptKeys || line.topic in openTopics
                            if (line.topic != lastTopic) {
                                item("topic-${line.key}") {
                                    val headingRtl = containsPersianArabic(line.topic)
                                    Text("${readerBidiText(line.topic, headingRtl)}   ${isolateLtr("p.${line.page}")}",
                                        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 3.dp),
                                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                                        textAlign = if (headingRtl) TextAlign.Right else TextAlign.Left,
                                        style = LocalTextStyle.current.copy(textDirection = if (headingRtl) TextDirection.Rtl else TextDirection.Ltr))
                                }
                                val hiddenHere = if (focusOn) lines.count { it.topic == line.topic && it.tableTitle == null && it.key !in keptKeys } else 0
                                if (hiddenHere > 0) item("hidden-${line.key}") {
                                    McqTextButton(onClick = { openTopics = if (line.topic in openTopics) openTopics - line.topic else openTopics + line.topic }) {
                                        Text(if (line.topic in openTopics) "Hide $hiddenHere again" else "+$hiddenHere hidden · tap to show", style = com.mcqbooks.study.ui.theme.McqType.small)
                                    }
                                }
                                lastTopic = line.topic
                            }
                            if (visible) when {
                                line.fact != null -> item(line.key) {
                                    val f = line.fact
                                    ReaderFactLine(f, factNumbers[f.id]?.toString() ?: "•", hide, textSize, f.id in currentHard, f.id in wasHard, allMarked[f.id].orEmpty(), image = readerImages[f.id], onImageClick = { zoomedImage = it }, onTap = { tapStudied(f) }, on70 = { yes -> scope.launch { repo.setFinal70(f.id, yes) } }, onEdit = { editing = f }, onDelete = { deleting = f }, studied = isFactSequentiallyRead(f), canMarkStudied = canMarkFactStudied(f), onMarkStudied = { markStudied(f) }, onUnmarkStudied = { askUnmark(f) }, onToggleHard = { scope.launch { repo.toggleHard(f.id, round); refreshMarks() } }, onStudiedUpTo = { studiedUpTo(f) })
                                }
                                line.tableTitle != null -> item(line.key) {
                                    val rtl = tableRtl[line.tableKey] == true
                                    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                            val titleRtl = containsPersianArabic(line.tableTitle)
                                            Text(readerBidiText(line.tableTitle, titleRtl), Modifier.weight(1f),
                                                fontWeight = FontWeight.Bold, fontSize = textSize.sp,
                                                textAlign = if (titleRtl) TextAlign.Right else TextAlign.Left,
                                                style = LocalTextStyle.current.copy(textDirection = if (titleRtl) TextDirection.Rtl else TextDirection.Ltr))
                                            val all70 = line.table.all { it.displayFinal70() }
                                            McqTextButton(onClick = { scope.launch { repo.setFinal70(line.table.map { it.id }, !all70) } }) { Text(if (all70) "All in 70 ✓" else "Add all to 70") }
                                        }
                                        if (line.tableColumns.size == 1) CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                                            Row(Modifier.fillMaxWidth()) {
                                                Spacer(Modifier.width(40.dp))
                                                TableColumnName(
                                                    if (line.tableTitle.contains("mechanism", true) || line.tableTitle.contains("hypoxemia", true)) "Mechanism" else "Item",
                                                    Modifier.weight(0.4f), textSize, rtl,
                                                )
                                                TableColumnName(line.tableColumns.first(), Modifier.weight(0.6f), textSize, rtl)
                                                Spacer(Modifier.width(40.dp))
                                            }
                                        }
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                                else -> item(line.key) {
                                    TableRow(
                                        line.table.firstOrNull()?.let { factNumbers[it.id] }?.toString() ?: "•",
                                        line.rowName.orEmpty(), line.tableColumns, line.table,
                                        rtl = tableRtl[line.tableKey] == true, onCellTap = { tapStudied(it) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    zoomedImage?.let { encoded -> ZoomableFactImage(encoded, onDismiss = { zoomedImage = null }) }

    fun menuAction(action: String) {
        menu = false
        when (action) {
            "Import" -> importPicker.launch(arrayOf("application/json", "text/*"))
            "Backup all" -> backupPicker.launch("MCQ-Books-Facts-backup.json")
            "Restore" -> restorePicker.launch(arrayOf("application/json", "text/*"))
            "Copy report" -> {
                val report = CrashReportStore.read(context)
                if (report.isNullOrBlank()) message = "No crash report is saved."
                else {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("MCQ Books crash report", report))
                    CrashReportStore.clear(context)
                    message = "Crash report copied. Paste it into this chat."
                }
            }
            "Print / Save PDF" -> {
                printOptions = true
                scope.launch {
                    val result = runCatching {
                        val fullFacts = withContext(Dispatchers.IO) {
                            repo.allFactsForPdf().filterNot { it.deleted }
                        }
                        pdfFacts = fullFacts
                        withContext(Dispatchers.IO) {
                            FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks).measure(fullFacts, currentHard)
                        }
                    }
                    result.onSuccess { printSummary = it; printCounted = true }
                        .onFailure { pdfFacts = null; message = it.message ?: "Could not calculate the PDF page count." }
                }
            }
            "Round" -> {
                // Advance one step when allowed; otherwise explain what is left.
                trySetRound(if (round >= LAST_FACTS_ROUND) FIRST_FACTS_ROUND else round + 1)
            }
            "Deleted" -> { search = false; deletedView = true }
            "Export Final 70 (JSON)" -> exportPicker.launch("MCQ-Books-Final-70.json")
            "Book sizes (PAGES.txt)" -> pagesPicker.launch(arrayOf("text/*"))
            "Add fact" -> adding = true
            "Add table row" -> addingTableRow = true
        }
    }

    if (menu) McqDialog(onDismissRequest = { menu = false }, title = { Text("Facts menu") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            listOf(
                "Study" to listOf("Round"),
                "Files" to listOf("Import", "Backup all", "Restore", "Export Final 70 (JSON)", "Book sizes (PAGES.txt)", "Copy report"),
                "Print" to listOf("Print / Save PDF"),
                "Edit" to listOf("Add fact", "Add table row", "Deleted"),
            ).forEach { (group, actions) ->
                Text(group, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                actions.forEach { action -> McqTextButton(onClick = { menuAction(action) }) { Text(action) } }
                if (group == "Study") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Text size $textSize", Modifier.padding(start = 12.dp))
                    fun resize(by: Int) { textSize = (textSize + by).coerceIn(14, 24); prefs.edit().putInt("text_size", textSize).apply() }
                    McqOutlinedButton(onClick = { resize(-2) }, enabled = textSize > 14) { Text("A−") }
                    McqOutlinedButton(onClick = { resize(2) }, enabled = textSize < 24) { Text("A+") }
                }
                HorizontalDivider()
            }
        }
    }, confirmButton = { McqTextButton(onClick = { menu = false }) { Text("Close") } })

    if (showSizes) McqDialog(
        onDismissRequest = { showSizes = false },
        title = { Text("Book sizes") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Final 70 so far: ≈ %.1f pages (suggested 70)".format(pagesUsed.values.sum()), style = MaterialTheme.typography.titleSmall)
                if (pageCounts.isEmpty()) Text("Load PAGES.txt to see each book's share.", style = MaterialTheme.typography.bodySmall)
                books.forEach { name -> Text("$name: ${sizeText(name)}", style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = { McqTextButton(onClick = { showSizes = false }) { Text("Close") } },
        dismissButton = { McqTextButton(onClick = { pagesPicker.launch(arrayOf("text/*")) }) { Text("Load PAGES.txt") } },
    )

    removeRequest?.let { chosen ->
        val rows = chosen.count { it.isRow }
        McqDialog(
            onDismissRequest = { removeRequest = null },
            title = { Text("Remove from Final 70?") },
            text = { Text("${chosen.size} shown items leave the Final 70 (${chosen.size - rows} lines, $rows table rows). The facts stay.") },
            confirmButton = { McqTextButton(onClick = {
                val ids = idsIn70(chosen)
                removeRequest = null
                scope.launch {
                    repo.setFinal70(ids, false)
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar("Removed ${chosen.size} from 70", actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Indefinite)
                    if (result == SnackbarResult.ActionPerformed) repo.setFinal70(ids, true)
                }
            }) { Text("Remove ${chosen.size}") } },
            dismissButton = { McqTextButton(onClick = { removeRequest = null }) { Text("Cancel") } },
        )
    }

    if (printOptions) McqDialog(
        onDismissRequest = { printOptions = false; pdfFacts = null },
        title = { Text("Print / Save PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Choose what to print. Tables count inside the about 70 pages (a suggestion, not a limit).")
                Text("PDF text size")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(9, 10, 11).forEach { size ->
                        FilterChip(selected = pdfTextSize == size, onClick = {
                            pdfTextSize = size
                            printCounted = false
                            scope.launch {
                                val source = pdfFacts ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
                                pdfFacts = source
                                val result = runCatching { withContext(Dispatchers.IO) { FactsPrintPdfRenderer(size, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks).measure(source, currentHard) } }
                                result.onSuccess { printSummary = it; printCounted = true }
                                    .onFailure { message = it.message ?: "Could not count pages." }
                            }
                        }, label = { Text("$size pt") })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = joinBooks, onCheckedChange = { checked ->
                        joinBooks = checked
                        printCounted = false
                        scope.launch {
                            val source = pdfFacts ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
                            pdfFacts = source
                            val result = runCatching { withContext(Dispatchers.IO) { FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks).measure(source, currentHard) } }
                            result.onSuccess { printSummary = it; printCounted = true }
                                .onFailure { message = it.message ?: "Could not count pages." }
                        }
                    })
                    Text("Join books (Tables)")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(FactsPrintSelection.FINAL_70 to "Final 70", FactsPrintSelection.TABLES to "Tables", FactsPrintSelection.BOTH to "Both").forEach { (value, label) ->
                        FilterChip(selected = printSelection == value, onClick = {
                            printSelection = value
                            printCounted = false
                            scope.launch {
                                val source = pdfFacts ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
                                pdfFacts = source
                                val result = runCatching { withContext(Dispatchers.IO) { FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks).measure(source, currentHard) } }
                                result.onSuccess { printSummary = it; printCounted = true }
                                    .onFailure { message = it.message ?: "Could not count pages." }
                            }
                        }, label = { Text(label) })
                    }
                }
                Text("Final 70: ${printSummary.final70Pages} pages")
                Text("Tables: ${printSummary.tablePages} pages")
                Text("Total PDF: ${printSummary.totalPages} pages (suggested about 70)")
                printSummary.pagesByBook.toSortedMap().forEach { (name, pages) ->
                    Text("$name: $pages pages", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            McqTextButton(onClick = {
                printOptions = false
                if (printSummary.totalPages == 0) {
                    pdfFacts = null
                    message = "There are no selected items to print in this choice."
                } else printPicker.launch(when (printSelection) { FactsPrintSelection.FINAL_70 -> "MCQ-Books-Final-70.pdf"; FactsPrintSelection.TABLES -> "MCQ-Books-Tables.pdf"; FactsPrintSelection.BOTH -> "MCQ-Books-Final-70-and-Tables.pdf" })
            }) { Text("Save PDF") }
        },
        dismissButton = { McqTextButton(onClick = { printOptions = false; pdfFacts = null }) { Text("Cancel") } },
    )

    if (adding) {
        var text by remember { mutableStateOf("") }
        var topic by remember { mutableStateOf("") }
        McqDialog(onDismissRequest = { adding = false }, title = { Text("Add fact") }, text = {
            Column { ReaderField(topic, { topic = it }, label = "Topic", singleLine = true); ReaderField(text, { text = it }, label = "Fact", minLines = 3) }
        }, confirmButton = { McqTextButton(onClick = { scope.launch { runCatching { repo.addMine(book ?: "Personal", topic.ifBlank { chapterRows.firstOrNull()?.topic ?: "General" }, chapterRows.minOfOrNull { it.page } ?: 0, text, 1, "other", "", "", "", "", chapter.coerceAtLeast(0), currentChapter?.title.orEmpty()) }.onSuccess { adding = false }.onFailure { message = it.message } } }) { Text("Save") } }, dismissButton = { McqTextButton(onClick = { adding = false }) { Text("Cancel") } })
    }

    if (addingTableRow) {
        var topic by remember { mutableStateOf("") }
        var table by remember { mutableStateOf("") }
        var row by remember { mutableStateOf("") }
        var cells by remember { mutableStateOf("") }
        McqDialog(onDismissRequest = { addingTableRow = false }, title = { Text("Add table row") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ReaderField(topic, { topic = it }, label = "Topic", singleLine = true)
                ReaderField(table, { table = it }, label = "Table name", singleLine = true)
                ReaderField(row, { row = it }, label = "Row name", singleLine = true)
                ReaderField(cells, { cells = it }, label = "Column = value; Column = value", minLines = 2)
            }
        }, confirmButton = { McqTextButton(onClick = {
            val parsed = cells.split(";").mapNotNull { part -> part.split("=", limit = 2).takeIf { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() }?.let { it[0].trim() to it[1].trim() } }
            scope.launch {
                runCatching {
                    require(book != null && table.isNotBlank() && row.isNotBlank() && parsed.isNotEmpty()) { "Choose a book and enter table, row and column values." }
                    parsed.forEach { (col, value) -> repo.addMine(book!!, topic.ifBlank { chapterRows.firstOrNull()?.topic ?: "General" }, chapterRows.minOfOrNull { it.page } ?: 0, value, 1, "other", "", table, row, col, chapter.coerceAtLeast(0), currentChapter?.title.orEmpty()) }
                }.onSuccess { addingTableRow = false }.onFailure { message = it.message ?: "Could not add table row." }
            }
        }) { Text("Save row") } }, dismissButton = { McqTextButton(onClick = { addingTableRow = false }) { Text("Cancel") } })
    }
    editing?.let { f ->
        var text by remember(f.id) { mutableStateOf(f.displayText()) }
        McqDialog(onDismissRequest = { editing = null }, title = { Text("Edit fact") }, text = { ReaderField(text, { text = it }, minLines = 3) },
            confirmButton = { McqTextButton(onClick = { scope.launch { repo.edit(f.id, text, f.displayStars(), f.displayType(), f.displayDrugs()); editing = null } }) { Text("Save") } },
            dismissButton = { McqTextButton(onClick = { editing = null }) { Text("Cancel") } })
    }
    deleting?.let { f -> McqDialog(onDismissRequest = { deleting = null }, title = { Text("Delete fact?") }, text = { Text(f.displayText()) },
        confirmButton = { McqTextButton(onClick = { scope.launch { repo.delete(f.id); deleting = null } }) { Text("Delete") } }, dismissButton = { McqTextButton(onClick = { deleting = null }) { Text("Cancel") } }) }
    restoreUri?.let { uri -> McqDialog(onDismissRequest = { restoreUri = null }, title = { Text("Restore Facts backup?") }, text = { Text("This replaces Facts data only. MCQ books and question progress are not affected.") },
        confirmButton = { McqTextButton(onClick = { restoreUri = null; scope.launch { runCatching { context.contentResolver.openInputStream(uri)?.use { repo.restoreBackup(it) } ?: error("Could not read backup.") }.onSuccess { refreshMarks(); message = "Restored $it Facts." }.onFailure { message = it.message } } }) { Text("Restore") } },
        dismissButton = { McqTextButton(onClick = { restoreUri = null }) { Text("Cancel") } }) }

    chapterBatchTarget?.let { ch ->
        McqDialog(
            onDismissRequest = { chapterBatchTarget = null },
            title = { Text(if (ch.number == 0) "Unchaptered" else "Chapter ${ch.number}") },
            text = { Text("Mark every fact in this chapter as studied, or remove ✓ from this chapter and all later ones (you will be asked first).") },
            confirmButton = {
                McqTextButton(onClick = {
                    markChapterStudied(ch)
                    chapterBatchTarget = null
                }) { Text("Mark all studied") }
            },
            dismissButton = {
                Row {
                    McqTextButton(onClick = {
                        unmarkChapterStudied(ch)
                        chapterBatchTarget = null
                    }) { Text("Mark all unread") }
                    McqTextButton(onClick = { chapterBatchTarget = null }) { Text("Cancel") }
                }
            },
        )
    }

    unmarkIds?.let { ids ->
        McqDialog(
            onDismissRequest = { unmarkIds = null },
            title = { Text("Remove ✓ marks?") },
            text = { Text("This removes this round's ✓ from ${ids.size} items: this one and every later one in this book.") },
            confirmButton = { McqTextButton(onClick = {
                val atRound = round
                val gone = ids.toSet()
                studiedMarks = studiedMarks.filterNot { it.roundNumber == atRound && it.factId in gone }
                scope.launch { repo.removeStudied(ids, atRound) }
                unmarkIds = null
            }) { Text("Remove") } },
            dismissButton = { McqTextButton(onClick = { unmarkIds = null }) { Text("Cancel") } },
        )
    }

    importSummary?.let { summary ->
        McqDialog(
            onDismissRequest = { importSummary = null },
            title = { Text("Import complete") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("New: ${summary.new}, updated: ${summary.updated}. These differ from your edits; yours are kept unless you choose the file's.")
                    summary.conflicts.forEach { conflict ->
                        val resolved = conflict.id in resolvedImportIds
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Yours (70: ${if (conflict.mineFinal70) "yes" else "no"}): ${conflict.mineText}", style = MaterialTheme.typography.bodySmall)
                                Text(if (conflict.fileRemoved) "File: remove" else "File (70: ${if (conflict.fileFinal70) "yes" else "no"}): ${conflict.fileText}", style = MaterialTheme.typography.bodySmall)
                                Text(when { resolved -> "File version applied"; conflict.id in keptImportIds -> "Keeping mine"; else -> "Default: keep mine" }, color = MaterialTheme.colorScheme.primary)
                                Row {
                                    McqTextButton(enabled = !resolved, onClick = { keptImportIds = keptImportIds + conflict.id }) { Text("Keep mine") }
                                    McqTextButton(enabled = !resolved, onClick = {
                                        scope.launch {
                                            runCatching { repo.useImportedConflict(conflict) }
                                                .onSuccess { resolvedImportIds = resolvedImportIds + conflict.id }
                                                .onFailure { message = it.message ?: "Could not apply the file's version." }
                                        }
                                    }) { Text("Use the file's") }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { McqTextButton(onClick = { importSummary = null }) { Text("Done") } },
        )
    }

    message?.let { McqDialog(onDismissRequest = { message = null }, text = { Text(it) }, confirmButton = { McqTextButton(onClick = { message = null }) { Text("OK") } }) }
}

@Composable
private fun TableColumnName(label: String, modifier: Modifier, textSize: Int, rtl: Boolean) {
    val labelRtl = containsPersianArabic(label)
    Text(readerBidiText(label, labelRtl), modifier.padding(horizontal = 6.dp, vertical = 4.dp), fontSize = (textSize - 4).coerceAtLeast(11).sp,
        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (labelRtl) TextDirection.Rtl else TextDirection.Ltr))
}

/** The number and "70" together are one 40dp tap target; filled when the item is in the Final 70. */
@Composable
private fun SeventyButton(
    number: String, selected: Boolean, partial: Boolean, onClick: () -> Unit,
    numberColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        Modifier.widthIn(min = 40.dp).heightIn(min = 40.dp)
            .clickable(role = Role.Button, onClickLabel = if (selected) "Remove from Final 70" else "Add to Final 70", onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(number, style = com.mcqbooks.study.ui.theme.McqType.small, color = numberColor, fontWeight = FontWeight.SemiBold)
        Text(
            "70", style = com.mcqbooks.study.ui.theme.McqType.small, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = when {
                selected -> MaterialTheme.colorScheme.onPrimary
                partial -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier
                .background(if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(6.dp))
                .border(1.dp, if (selected || partial) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp),
        )
    }
}

/** The ✓ of a table row, with a 40dp tap target. */
@Composable
private fun StudiedButton(studied: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clickable(enabled = enabled, role = Role.Button, onClickLabel = "Mark studied", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        McqIcon(if (studied) R.drawable.ic_check else R.drawable.ic_radio_button_unchecked, if (studied) "Studied" else "Not studied", Modifier.size(24.dp), if (studied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderFactLine(
    fact: FactEntity, marker: String, hide: Boolean, textSize: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>,
    onTap: () -> Unit, on70: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    image: String? = null, onImageClick: (String) -> Unit = {},
    studied: Boolean = false, canMarkStudied: Boolean = false, onMarkStudied: () -> Unit = {}, onUnmarkStudied: () -> Unit = {},
    onToggleHard: () -> Unit = {},
    onStudiedUpTo: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var revealed by remember(fact.id) { mutableStateOf(false) }
    val raw = fact.displayText()
    val shown = readerAnnotatedFactText(raw, hide && !revealed)
    // Detect direction from the original text so hiding it does not move the number to the left.
    val rtl = containsPersianArabic(raw)
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().combinedClickable(onClick = { if (hide && !revealed) revealed = true else onTap() }, onLongClick = { menu = true }).padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
            SeventyButton(
                if (studied) "✓$marker" else marker, selected = fact.displayFinal70(), partial = false,
                onClick = { on70(!fact.displayFinal70()) },
                numberColor = if (studied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(5.dp))
            if (hard || wasHard) Text("│", color = if (hard) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 5.dp))
            Text("★".repeat(fact.displayStars().coerceIn(1, 3)), color = MaterialTheme.colorScheme.onSurfaceVariant, style = com.mcqbooks.study.ui.theme.McqType.mark, modifier = Modifier.padding(end = 5.dp, top = 4.dp))
            Column(Modifier.weight(1f)) {
                Text(shown, fontSize = textSize.sp, lineHeight = (textSize + 5).sp,
                    style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr))
                image?.let { ReaderFactImage(it, null) { onImageClick(it) } }
                if (rounds.isNotEmpty()) Text(rounds.joinToString(","), style = com.mcqbooks.study.ui.theme.McqType.mark, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    DropdownMenu(menu, { menu = false }) {
        DropdownMenuItem(text = { Text(if (hard) "Clear Hard" else "Mark Hard") }, onClick = { menu = false; onToggleHard() })
        if (canMarkStudied) DropdownMenuItem(text = { Text("Mark studied") }, onClick = { menu = false; onMarkStudied() })
        if (!studied) DropdownMenuItem(text = { Text("Studied up to here") }, onClick = { menu = false; onStudiedUpTo() })
        if (studied) DropdownMenuItem(text = { Text("Unmark from here…") }, onClick = { menu = false; onUnmarkStudied() })
        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
        DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderTableCell(
    fact: FactEntity, hide: Boolean, textSize: Int, hard: Boolean, wasHard: Boolean, rounds: List<Int>,
    modifier: Modifier = Modifier, label: String? = null, rowRtl: Boolean = false,
    onTap: () -> Unit, on70: (Boolean) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit,
    image: String? = null, onImageClick: (String) -> Unit = {},
    rowStudied: Boolean = false, canMarkRow: Boolean = false,
    onMarkRowStudied: () -> Unit = {}, onUnmarkRowStudied: () -> Unit = {},
    onStudiedUpTo: () -> Unit = {}, onToggleHard: () -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var revealed by remember(fact.id) { mutableStateOf(false) }
    val rawCellText = fact.displayText()
    val cellText = readerAnnotatedFactText(rawCellText, hide && !revealed)
    // A "column: value" line follows its row's direction; a lone value follows its own text.
    val rtl = if (label.isNullOrBlank()) containsPersianArabic(rawCellText) else rowRtl
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val shown = if (label.isNullOrBlank()) cellText else buildAnnotatedString {
        withStyle(SpanStyle(color = labelColor, fontWeight = FontWeight.SemiBold)) { append(readerBidiText(label, rtl) + ": ") }
        append(cellText)
    }
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            modifier.combinedClickable(onClick = { if (hide && !revealed) revealed = true else onTap() }, onLongClick = { menu = true })
                .padding(horizontal = 6.dp, vertical = if (label == null) 6.dp else 3.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(shown, modifier = Modifier.fillMaxWidth(), fontSize = (textSize - 1).sp,
                style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
                    textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr))
            image?.let { ReaderFactImage(it, 96.dp) { onImageClick(it) } }
            if (hard || wasHard) Text("│", color = if (hard) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant, style = com.mcqbooks.study.ui.theme.McqType.mark)
            if (rounds.isNotEmpty()) Text(rounds.joinToString(","), style = com.mcqbooks.study.ui.theme.McqType.mark, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    DropdownMenu(menu, { menu = false }) {
        if (canMarkRow) DropdownMenuItem(text = { Text("Mark studied") }, onClick = { menu = false; onMarkRowStudied() })
        DropdownMenuItem(text = { Text("Studied up to here") }, onClick = { menu = false; onStudiedUpTo() })
        if (rowStudied) DropdownMenuItem(text = { Text("Unmark from here…") }, onClick = { menu = false; onUnmarkRowStudied() })
        DropdownMenuItem(text = { Text(if (hard) "Clear Hard" else "Mark Hard") }, onClick = { menu = false; onToggleHard() })
        DropdownMenuItem(text = { Text(if (fact.displayFinal70()) "Remove this cell from 70" else "Add this cell to 70") }, onClick = { menu = false; on70(!fact.displayFinal70()) })
        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; onEdit() })
        DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
    }
}

@Composable
private fun ReaderFactImage(encoded: String, maxHeight: androidx.compose.ui.unit.Dp?, onClick: () -> Unit) {
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, encoded) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = Base64.getMimeDecoder().decode(encoded)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) sample *= 2
                val options = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }.getOrNull()
        }
    }
    bitmap?.let {
        Image(it, "Fact illustration", Modifier.fillMaxWidth().then(if (maxHeight == null) Modifier else Modifier.heightIn(max = maxHeight)).clickable(onClick = onClick), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun ReaderField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    label: String? = null, singleLine: Boolean = false, minLines: Int = 1,
) {
    val rtl = containsPersianArabic(value)
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        OutlinedTextField(
            value, onValueChange, modifier = modifier, singleLine = singleLine, minLines = minLines,
            label = label?.let { { Text(it) } },
            textStyle = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr),
        )
    }
}
