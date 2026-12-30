package com.mcqbooks.study.ui.facts

import androidx.compose.ui.res.stringResource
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun ColumnScope.FactsSearchView(frame: FactsFrame) = with(frame) {
    with(ui) {
        ReaderField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp), label = stringResource(R.string.v_search_facts), singleLine = true)
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                FilterChip(selected = searchBook != null, onClick = { bookMenu = true }, label = { Text(searchBook ?: stringResource(R.string.v_all_books)) })
                DropdownMenu(bookMenu, { bookMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.t_all_books)) }, onClick = { searchBook = null; bookMenu = false })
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
            Text(stringResource(R.string.v_final_70, (sizeText(name)).toString()), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp))
        }
        if (filter == "In 70") {
            val removable = removableFrom70(searchResults, includeRows)
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalArrangement = Arrangement.Center) {
                McqTextButton(onClick = { removeRequest = removable }, enabled = removable.isNotEmpty()) { Text(stringResource(R.string.t_remove_all_shown_from_70)) }
                Row(Modifier.heightIn(min = 40.dp).clickable(role = Role.Checkbox) { includeRows = !includeRows }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = includeRows, onCheckedChange = null)
                    Text(stringResource(R.string.t_include_table_rows), Modifier.padding(start = 6.dp, end = 6.dp), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text(stringResource(R.string.v_found_tap_to_open_in, (searchResults.size).toString()), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 14.dp))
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
                        "${f.book} · p.${f.page}" + (if (f.chapter > 0) stringResource(R.string.v_ch_2, (f.chapter).toString()) else "") +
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
                    } else ReaderFactLine(f, (index + 1).toString(), hide, textSize, f.id in currentHard, f.id in wasHard, allMarked[f.id].orEmpty(), image = readerImages[f.id], onImageClick = { zoomedImage = it }, onTap = open, on70 = { yes -> scope.launch { repo.setFinal70(f.id, yes) } }, onEdit = { editing = f }, onDelete = { deleting = f }, studied = isFactSequentiallyRead(f), canMarkStudied = canMarkFactStudied(f), onMarkStudied = { markStudied(f) }, onUnmarkStudied = { askUnmark(f) }, onToggleHard = { scope.launch { repo.toggleHard(f.id, round); refreshMarks() } }, onStudiedUpTo = { studiedUpTo(f) }, onStudiedClick = { tapStudied(f) })
                }
            }
        }
    }
}
