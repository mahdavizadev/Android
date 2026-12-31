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

import androidx.compose.runtime.saveable.listSaver

/** Everything the Facts reader can change while it is open. */
internal class FactsUiState(private val vm: FactsReaderViewModel, initialHide: Boolean, initialTextSize: Int, initialPages: Map<Int, Int>) {
    var round by vm::round
    var hardMarks by vm::hardMarks
    var chapterDone by vm::chapterDone
    var studiedMarks by vm::studiedMarks
    var showSizes by mutableStateOf(false)
    var includeRows by mutableStateOf(false)
    var removeRequest by mutableStateOf<List<SearchEntry>?>(null)
    var jumpToFactId by mutableStateOf<String?>(null)
    var chapterBatchTarget by mutableStateOf<ReaderChapter?>(null)
    var book by mutableStateOf<String?>(null)
    var chapter by mutableIntStateOf(-1)
    var tablesView by mutableStateOf(false)
    var tablesBookChoice by mutableStateOf<String?>(null)
    var selectedTableName by mutableStateOf<String?>(null)
    var search by mutableStateOf(false)
    var query by mutableStateOf("")
    var filter by mutableStateOf("All")
    var menu by mutableStateOf(false)
    var deletedView by mutableStateOf(false)
    var hide by mutableStateOf(initialHide)
    var textSize by mutableIntStateOf(initialTextSize)
    var pdfTextSize by mutableIntStateOf(8)
    var printSelection by mutableStateOf(FactsPrintSelection.BOTH)
    var joinBooks by mutableStateOf(false)
    var algorithmsAtEnd by mutableStateOf(false)
    var printCounted by mutableStateOf(false)
    var printOptions by mutableStateOf(false)
    var printSummary by mutableStateOf(FactsFinal70PdfSummary(0, emptyMap(), emptyMap()))
    var pdfFacts by mutableStateOf<List<FactEntity>?>(null)
    var editing by mutableStateOf<FactEntity?>(null)
    var deleting by mutableStateOf<FactEntity?>(null)
    var adding by mutableStateOf(false)
    var addingTableRow by mutableStateOf(false)
    var importSummary by mutableStateOf<FactsImportSummary?>(null)
    var keptImportIds by mutableStateOf(setOf<String>())
    var resolvedImportIds by mutableStateOf(setOf<String>())
    var unmarkIds by mutableStateOf<List<String>?>(null)
    var searchBook by mutableStateOf<String?>(null)
    var searchStars by mutableIntStateOf(0)
    var markFilter by mutableStateOf(MarkFilter.ANY)
    var bookMenu by mutableStateOf(false)
    var returnToSearch by mutableStateOf(false)
    var fromBook by mutableStateOf<String?>(null)
    var fromChapter by mutableIntStateOf(-1)
    var fromTable by mutableStateOf<String?>(null)
    var fromTablesBook by mutableStateOf<String?>(null)
    var fromTablesView by mutableStateOf(false)
    var revealId by mutableStateOf<String?>(null)
    var pageCounts by mutableStateOf(initialPages)
    var restoreUri by mutableStateOf<Uri?>(null)
    var message by mutableStateOf<String?>(null)
    var showToolbar by mutableStateOf(true)
    var readerScrollReady by mutableStateOf(false)
    var restoreReaderPosition by mutableStateOf(false)
    var readerImages by mutableStateOf<Map<String, String>>(emptyMap())
    var noReaderImage by mutableStateOf<Set<String>>(emptySet())
    var zoomedImage by mutableStateOf<String?>(null)
    var lastView by mutableStateOf("")
    /** Set from Settings; only read when a PDF is made. */
    var pdfFace: android.graphics.Typeface? = null
    val printJob = FactsPrintJob()
}

/** Keeps the same values across a screen rebuild as before. */
internal fun factsUiSaver(create: () -> FactsUiState) = listSaver<FactsUiState, Any?>(
    save = { listOf(
        it.includeRows,
        it.book,
        it.chapter,
        it.tablesView,
        it.tablesBookChoice,
        it.selectedTableName,
        it.search,
        it.query,
        it.filter,
        it.deletedView,
        it.pdfTextSize,
        it.printSelection.name,
        it.joinBooks,
        it.printCounted,
        it.searchBook,
        it.searchStars,
        it.markFilter.name,
        it.returnToSearch,
        it.fromBook,
        it.fromChapter,
        it.fromTable,
        it.fromTablesBook,
        it.fromTablesView,
        it.revealId,
        it.lastView,
        it.algorithmsAtEnd,
    ) },
    restore = { v -> create().also {
        it.includeRows = v[0] as Boolean
        it.book = v[1] as String?
        it.chapter = v[2] as Int
        it.tablesView = v[3] as Boolean
        it.tablesBookChoice = v[4] as String?
        it.selectedTableName = v[5] as String?
        it.search = v[6] as Boolean
        it.query = v[7] as String
        it.filter = v[8] as String
        it.deletedView = v[9] as Boolean
        it.pdfTextSize = v[10] as Int
        it.printSelection = FactsPrintSelection.valueOf(v[11] as String)
        it.joinBooks = v[12] as Boolean
        it.printCounted = v[13] as Boolean
        it.searchBook = v[14] as String?
        it.searchStars = v[15] as Int
        it.markFilter = MarkFilter.valueOf(v[16] as String)
        it.returnToSearch = v[17] as Boolean
        it.fromBook = v[18] as String?
        it.fromChapter = v[19] as Int
        it.fromTable = v[20] as String?
        it.fromTablesBook = v[21] as String?
        it.fromTablesView = v[22] as Boolean
        it.revealId = v[23] as String?
        it.lastView = v[24] as String
        it.algorithmsAtEnd = v[25] as Boolean
    } },
)
