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

import com.mcqbooks.study.data.facts.FactsRepository

/** The values of one drawing of the reader, and what can be done with them. A new one is made every time. */
internal class FactsFrame(
    val context: android.content.Context,
    val scope: kotlinx.coroutines.CoroutineScope,
    val vm: FactsReaderViewModel,
    val repo: FactsRepository,
    val prefs: android.content.SharedPreferences,
    val snackbar: SnackbarHostState,
    val readerState: androidx.compose.foundation.lazy.LazyListState,
    val searchState: androidx.compose.foundation.lazy.LazyListState,
    val ui: FactsUiState,
    val focusState: MutableState<Boolean>,
    val openTopicsState: MutableState<Set<String>>,
    val importPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    val backupPicker: androidx.activity.result.ActivityResultLauncher<String>,
    val restorePicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    val exportPicker: androidx.activity.result.ActivityResultLauncher<String>,
    val pagesPicker: androidx.activity.result.ActivityResultLauncher<Array<String>>,
    val printPicker: androidx.activity.result.ActivityResultLauncher<String>,
    val all: List<FactEntity>,
    val active: List<FactEntity>,
    val books: List<String>,
    val studiedIds: Set<String>,
    val earlierIds: Set<String>,
    val chapters: List<ReaderChapter>,
    val currentChapter: ReaderChapter?,
    val tableNames: List<String>,
    val chapterRows: List<FactEntity>,
    val lines: List<ReaderLine>,
    val factNumbers: Map<String, Int>,
    val tableRtl: Map<String, Boolean>,
    val currentHard: Set<String>,
    val wasHard: Set<String>,
    val screenUnitsByBook: Map<String, List<List<String>>>,
    val unitOfId: Map<String, Int>,
    val hidden: Set<String>,
    val focusOn: Boolean,
    val keptKeys: Set<String>,
    val atRoot: Boolean,
    val allMarked: Map<String, List<Int>>,
    val byBook: Map<String, List<FactEntity>>,
    val statesByChapter: Map<Pair<String, Int>, List<com.mcqbooks.study.data.db.FactsChapterStateEntity>>,
    val pagesUsed: Map<String, Double>,
    val shares: Map<Int, Double>,
    val done: Boolean,
    val incompleteForRound: List<Pair<String, Int>>,
    val incompleteStarredForRound: List<Pair<String, Int>>,
    val canAdvanceRound: Boolean,
    val booksDoneCount: Int,
    val openUnitByBook: Map<String, Int>,
    val searchResults: List<SearchEntry>,
) {
    var round by ui::round
    var studiedMarks by ui::studiedMarks
    var book by ui::book
    var chapter by ui::chapter
    var tablesView by ui::tablesView
    var tablesBookChoice by ui::tablesBookChoice
    var selectedTableName by ui::selectedTableName
    var search by ui::search
    var unmarkIds by ui::unmarkIds
    var returnToSearch by ui::returnToSearch
    var fromBook by ui::fromBook
    var fromChapter by ui::fromChapter
    var fromTable by ui::fromTable
    var fromTablesBook by ui::fromTablesBook
    var fromTablesView by ui::fromTablesView
    var revealId by ui::revealId
    var pageCounts by ui::pageCounts
    var message by ui::message
    var readerScrollReady by ui::readerScrollReady
    var restoreReaderPosition by ui::restoreReaderPosition
    var focusChoice by focusState
    var openTopics by openTopicsState

    fun backToSearch() {
        returnToSearch = false
        book = fromBook
        chapter = fromChapter
        selectedTableName = fromTable
        tablesBookChoice = fromTablesBook
        tablesView = fromTablesView
        search = true
    }
    fun refreshMarks() = vm.refreshMarks()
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
    /** The first unread fact: in [only], or else in the book read last and then the others. */
    fun continueFact(only: String? = null): FactEntity? {
        if (only != null) return nextUnread(only)
        val last = prefs.getString("last_book", null)
        val order = if (last != null && last in books) listOf(last) + (books - last) else books
        return order.firstNotNullOfOrNull { nextUnread(it) }
    }
    fun continueAt(fact: FactEntity) {
        openChapter(fact.book, fact.chapter)
        ui.jumpToFactId = fact.id
    }
    fun markChapterStudied(ch: ReaderChapter) {
        val name = ch.facts.firstOrNull()?.book ?: return
        val units = screenUnitsByBook[name].orEmpty()
        val ids = ch.facts.mapTo(HashSet()) { it.id }
        val first = units.indexOfFirst { unit -> unit.any { it in ids } }
        if (first < 0) return
        if (units.take(first).any { unit -> unit.any { it !in studiedIds } && unit.any { it !in hidden } }) {
            message = context.getString(R.string.v_mark_earlier_chapters_first_or)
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
            message = context.getString(R.string.v_already_on_round, (round).toString())
            return
        }
        if (next < round) {
            // Going backward is always allowed (review an earlier round).
            round = next
            prefs.edit().putInt("round", round).apply()
            scope.launch { repo.ensureRound(round); refreshMarks() }
            message = context.getString(R.string.v_back_to_round_review, (round).toString())
            return
        }
        // Only one step forward at a time, and only when every chapter of every book is Done.
        if (next > round + 1) {
            message = context.getString(R.string.v_move_one_round_at_a, (round).toString(), (round + 1).toString())
            return
        }
        if (!canAdvanceRound) {
            if (round <= 1) {
                val sample = incompleteForRound.take(5).joinToString("; ") { (b, ch) ->
                    if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
                }
                val more = if (incompleteForRound.size > 5) " (+${incompleteForRound.size - 5} more)" else ""
                message = context.getString(R.string.v_round_1_needs_every_chapter, (booksDoneCount).toString(), (books.size).toString(), (sample).toString(), (more).toString())
            } else {
                val sample = incompleteStarredForRound.take(5).joinToString("; ") { (b, ch) ->
                    if (ch == 0) "$b · unchaptered" else "$b · ch.$ch"
                }
                val more = if (incompleteStarredForRound.size > 5) " (+${incompleteStarredForRound.size - 5} more)" else ""
                message = context.getString(R.string.v_round_next_finish_chapters_that, (round).toString(), (sample).toString(), (more).toString())
            }
            return
        }
        round = next
        prefs.edit().putInt("round", round).apply()
        scope.launch { repo.ensureRound(round); refreshMarks() }
        message = context.getString(R.string.v_now_on_round_all_books, (round).toString())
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

    /** The one wording for a book's Final 70 size, used by Search and Book sizes. A share needs PAGES.txt. */
    fun sizeText(name: String): String {
        val share = if (pageCounts.isEmpty()) null else bookNumber(name)?.let { shares[it] }
        return "≈ %.1f pages".format(pagesUsed[name] ?: 0.0) + if (share == null) "" else " · share %.1f".format(share)
    }
}
