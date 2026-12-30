package com.mcqbooks.study.ui.facts

import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqBottomSheet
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FactsMenuDialogs(frame: FactsFrame) = with(frame) {
    with(ui) {
        zoomedImage?.let { encoded -> ZoomableFactImage(encoded, onDismiss = { zoomedImage = null }) }

        fun menuAction(action: String) {
            menu = false
            when (action) {
                "Import" -> importPicker.launch(arrayOf("application/json", "text/*"))
                "Backup all" -> backupPicker.launch("MCQ-Books-Facts-backup.json")
                "Restore" -> restorePicker.launch(arrayOf("application/json", "text/*"))
                "Copy report" -> {
                    val report = CrashReportStore.read(context)
                    if (report.isNullOrBlank()) message = context.getString(R.string.v_no_crash_report_is_saved)
                    else {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("MCQ Books crash report", report))
                        CrashReportStore.clear(context)
                        message = context.getString(R.string.v_crash_report_copied_paste_it)
                    }
                }
                "Print / Save PDF" -> {
                    printOptions = true
                    printCounted = false
                    scope.launch {
                        val result = runCatching {
                            val fullFacts = withContext(Dispatchers.IO) {
                                repo.allFactsForPdf().filterNot { it.deleted }
                            }
                            pdfFacts = fullFacts
                            withContext(Dispatchers.IO) {
                                FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks, face = pdfFace).measure(fullFacts, currentHard)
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
                "Show book sizes" -> showSizes = true
                "Add table row" -> addingTableRow = true
            }
        }

        if (menu) McqBottomSheet(onDismissRequest = { menu = false }) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
                listOf(
                    "Reading" to listOf("Round", "Add fact", "Add table row", "Deleted"),
                    "Print and export" to listOf("Print / Save PDF", "Export Final 70 (JSON)"),
                    "Backup" to listOf("Import", "Backup all", "Restore", "Copy report"),
                    "Book sizes" to listOf("Show book sizes", "Book sizes (PAGES.txt)"),
                ).forEach { (group, actions) ->
                    Text(group, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                    actions.forEach { action -> McqTextButton(onClick = { menuAction(action) }) { Text(action) } }
                    if (group == "Reading") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.v_text_size, (textSize).toString()), Modifier.padding(start = 12.dp))
                        fun resize(by: Int) { textSize = (textSize + by).coerceIn(14, 24); prefs.edit().putInt("text_size", textSize).apply() }
                        McqOutlinedButton(onClick = { resize(-2) }, enabled = textSize > 14) { Text("A−") }
                        McqOutlinedButton(onClick = { resize(2) }, enabled = textSize < 24) { Text("A+") }
                    }
                    HorizontalDivider()
                }
            }
        }

        if (showSizes) McqDialog(
            onDismissRequest = { showSizes = false },
            title = { Text(stringResource(R.string.t_book_sizes)) },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.x_final70_so_far, "%.1f").format(pagesUsed.values.sum()), style = MaterialTheme.typography.titleSmall)
                    if (pageCounts.isEmpty()) Text(stringResource(R.string.t_load_pages_txt_to_see), style = MaterialTheme.typography.bodySmall)
                    books.forEach { name -> Text("$name: ${sizeText(name)}", style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { McqTextButton(onClick = { showSizes = false }) { Text(stringResource(R.string.t_close)) } },
            dismissButton = { McqTextButton(onClick = { pagesPicker.launch(arrayOf("text/*")) }) { Text(stringResource(R.string.t_load_pages_txt)) } },
        )

        removeRequest?.let { chosen ->
            val rows = chosen.count { it.isRow }
            McqDialog(
                onDismissRequest = { removeRequest = null },
                title = { Text(stringResource(R.string.t_remove_from_final_70)) },
                text = { Text(stringResource(R.string.v_shown_items_leave_the_final, (chosen.size).toString(), (chosen.size - rows).toString(), (rows).toString())) },
                confirmButton = { McqTextButton(onClick = {
                    val ids = idsIn70(chosen)
                    removeRequest = null
                    scope.launch {
                        repo.setFinal70(ids, false)
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar("Removed ${chosen.size} from 70", actionLabel = "Undo", withDismissAction = true, duration = SnackbarDuration.Indefinite)
                        if (result == SnackbarResult.ActionPerformed) repo.setFinal70(ids, true)
                    }
                }) { Text(stringResource(R.string.v_remove, (chosen.size).toString())) } },
                dismissButton = { McqTextButton(onClick = { removeRequest = null }) { Text(stringResource(R.string.t_cancel)) } },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FactsEditDialogs(frame: FactsFrame) = with(frame) {
    with(ui) {
        if (adding) {
            var text by remember { mutableStateOf("") }
            var topic by remember { mutableStateOf("") }
            McqDialog(onDismissRequest = { adding = false }, title = { Text(stringResource(R.string.t_add_fact)) }, text = {
                Column { ReaderField(topic, { topic = it }, label = stringResource(R.string.v_topic), singleLine = true); ReaderField(text, { text = it }, label = stringResource(R.string.v_fact), minLines = 3) }
            }, confirmButton = { McqTextButton(onClick = { scope.launch { runCatching { repo.addMine(book ?: "Personal", topic.ifBlank { chapterRows.firstOrNull()?.topic ?: "General" }, chapterRows.minOfOrNull { it.page } ?: 0, text, 1, "other", "", "", "", "", chapter.coerceAtLeast(0), currentChapter?.title.orEmpty()) }.onSuccess { adding = false }.onFailure { message = it.message } } }) { Text(stringResource(R.string.t_save)) } }, dismissButton = { McqTextButton(onClick = { adding = false }) { Text(stringResource(R.string.t_cancel)) } })
        }

        if (addingTableRow) {
            var topic by remember { mutableStateOf("") }
            var table by remember { mutableStateOf("") }
            var row by remember { mutableStateOf("") }
            var cells by remember { mutableStateOf("") }
            McqDialog(onDismissRequest = { addingTableRow = false }, title = { Text(stringResource(R.string.t_add_table_row)) }, text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReaderField(topic, { topic = it }, label = stringResource(R.string.v_topic), singleLine = true)
                    ReaderField(table, { table = it }, label = stringResource(R.string.v_table_name), singleLine = true)
                    ReaderField(row, { row = it }, label = stringResource(R.string.v_row_name), singleLine = true)
                    ReaderField(cells, { cells = it }, label = stringResource(R.string.v_column_value_column_value), minLines = 2)
                }
            }, confirmButton = { McqTextButton(onClick = {
                val parsed = cells.split(";").mapNotNull { part -> part.split("=", limit = 2).takeIf { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() }?.let { it[0].trim() to it[1].trim() } }
                scope.launch {
                    runCatching {
                        require(book != null && table.isNotBlank() && row.isNotBlank() && parsed.isNotEmpty()) { "Choose a book and enter table, row and column values." }
                        parsed.forEach { (col, value) -> repo.addMine(book!!, topic.ifBlank { chapterRows.firstOrNull()?.topic ?: "General" }, chapterRows.minOfOrNull { it.page } ?: 0, value, 1, "other", "", table, row, col, chapter.coerceAtLeast(0), currentChapter?.title.orEmpty()) }
                    }.onSuccess { addingTableRow = false }.onFailure { message = it.message ?: "Could not add table row." }
                }
            }) { Text(stringResource(R.string.t_save_row)) } }, dismissButton = { McqTextButton(onClick = { addingTableRow = false }) { Text(stringResource(R.string.t_cancel)) } })
        }
        editing?.let { f ->
            var text by remember(f.id) { mutableStateOf(f.displayText()) }
            McqDialog(onDismissRequest = { editing = null }, title = { Text(stringResource(R.string.t_edit_fact)) }, text = { ReaderField(text, { text = it }, minLines = 3) },
                confirmButton = { McqTextButton(onClick = { scope.launch { repo.edit(f.id, text, f.displayStars(), f.displayType(), f.displayDrugs()); editing = null } }) { Text(stringResource(R.string.t_save)) } },
                dismissButton = { McqTextButton(onClick = { editing = null }) { Text(stringResource(R.string.t_cancel)) } })
        }
        deleting?.let { f -> McqDialog(onDismissRequest = { deleting = null }, title = { Text(stringResource(R.string.t_delete_fact)) }, text = { Text(f.displayText()) },
            confirmButton = { McqTextButton(onClick = { scope.launch { repo.delete(f.id); deleting = null } }) { Text(stringResource(R.string.t_delete)) } }, dismissButton = { McqTextButton(onClick = { deleting = null }) { Text(stringResource(R.string.t_cancel)) } }) }
        restoreUri?.let { uri -> McqDialog(onDismissRequest = { restoreUri = null }, title = { Text(stringResource(R.string.t_restore_facts_backup)) }, text = { Text(stringResource(R.string.t_this_replaces_facts_data_only)) },
            confirmButton = { McqTextButton(onClick = { restoreUri = null; scope.launch { runCatching { context.contentResolver.openInputStream(uri)?.use { repo.restoreBackup(it) } ?: error("Could not read backup.") }.onSuccess { refreshMarks(); message = context.getString(R.string.v_restored_facts, (it).toString()) }.onFailure { message = it.message } } }) { Text(stringResource(R.string.t_restore)) } },
            dismissButton = { McqTextButton(onClick = { restoreUri = null }) { Text(stringResource(R.string.t_cancel)) } }) }

        chapterBatchTarget?.let { ch ->
            McqDialog(
                onDismissRequest = { chapterBatchTarget = null },
                title = { Text(if (ch.number == 0) stringResource(R.string.v_unchaptered) else stringResource(R.string.v_chapter_2, (ch.number).toString())) },
                text = { Text(stringResource(R.string.t_mark_every_fact_in_this)) },
                confirmButton = {
                    McqTextButton(onClick = {
                        markChapterStudied(ch)
                        chapterBatchTarget = null
                    }) { Text(stringResource(R.string.t_mark_all_studied)) }
                },
                dismissButton = {
                    Row {
                        McqTextButton(onClick = {
                            unmarkChapterStudied(ch)
                            chapterBatchTarget = null
                        }) { Text(stringResource(R.string.t_mark_all_unread)) }
                        McqTextButton(onClick = { chapterBatchTarget = null }) { Text(stringResource(R.string.t_cancel)) }
                    }
                },
            )
        }

        unmarkIds?.let { ids ->
            McqDialog(
                onDismissRequest = { unmarkIds = null },
                title = { Text(stringResource(R.string.t_remove_marks)) },
                text = { Text(stringResource(R.string.v_this_removes_this_round_s, (ids.size).toString())) },
                confirmButton = { McqTextButton(onClick = {
                    val atRound = round
                    val gone = ids.toSet()
                    studiedMarks = studiedMarks.filterNot { it.roundNumber == atRound && it.factId in gone }
                    scope.launch { repo.removeStudied(ids, atRound) }
                    unmarkIds = null
                }) { Text(stringResource(R.string.t_remove)) } },
                dismissButton = { McqTextButton(onClick = { unmarkIds = null }) { Text(stringResource(R.string.t_cancel)) } },
            )
        }

        importSummary?.let { summary ->
            McqDialog(
                onDismissRequest = { importSummary = null },
                title = { Text(stringResource(R.string.t_import_complete)) },
                text = {
                    Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.v_new_updated_these_differ_from, (summary.new).toString(), (summary.updated).toString()))
                        summary.conflicts.forEach { conflict ->
                            val resolved = conflict.id in resolvedImportIds
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(stringResource(R.string.x_conflict_mine, stringResource(if (conflict.mineFinal70) R.string.x_yes else R.string.x_no), conflict.mineText), style = MaterialTheme.typography.bodySmall)
                                    Text(if (conflict.fileRemoved) stringResource(R.string.v_file_remove) else stringResource(R.string.x_conflict_file, stringResource(if (conflict.fileFinal70) R.string.x_yes else R.string.x_no), conflict.fileText), style = MaterialTheme.typography.bodySmall)
                                    Text(when { resolved -> stringResource(R.string.v_file_version_applied); conflict.id in keptImportIds -> stringResource(R.string.v_keeping_mine); else -> stringResource(R.string.v_default_keep_mine) }, color = MaterialTheme.colorScheme.primary)
                                    Row {
                                        McqTextButton(enabled = !resolved, onClick = { keptImportIds = keptImportIds + conflict.id }) { Text(stringResource(R.string.t_keep_mine)) }
                                        McqTextButton(enabled = !resolved, onClick = {
                                            scope.launch {
                                                runCatching { repo.useImportedConflict(conflict) }
                                                    .onSuccess { resolvedImportIds = resolvedImportIds + conflict.id }
                                                    .onFailure { message = it.message ?: "Could not apply the file's version." }
                                            }
                                        }) { Text(stringResource(R.string.t_use_the_file_s)) }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = { McqTextButton(onClick = { importSummary = null }) { Text(stringResource(R.string.t_done)) } },
            )
        }

        message?.let { McqDialog(onDismissRequest = { message = null }, text = { Text(it) }, confirmButton = { McqTextButton(onClick = { message = null }) { Text(stringResource(R.string.t_ok)) } }) }
    }
}
