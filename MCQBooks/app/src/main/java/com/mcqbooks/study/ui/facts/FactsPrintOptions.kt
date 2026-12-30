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
internal fun FactsPrintOptions(frame: FactsFrame) = with(frame) {
    with(ui) {
        if (printOptions) McqDialog(
            onDismissRequest = { printOptions = false; pdfFacts = null },
            title = { Text(stringResource(R.string.t_print_save_pdf)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.t_choose_what_to_print_tables))
                    Text(stringResource(R.string.t_pdf_text_size))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(9, 10, 11).forEach { size ->
                            FilterChip(selected = pdfTextSize == size, onClick = {
                                pdfTextSize = size
                                printCounted = false
                                scope.launch {
                                    val source = pdfFacts ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
                                    pdfFacts = source
                                    val result = runCatching { withContext(Dispatchers.IO) { FactsPrintPdfRenderer(size, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks, face = pdfFace).measure(source, currentHard) } }
                                    result.onSuccess { printSummary = it; printCounted = true }
                                        .onFailure { message = it.message ?: "Pages could not be counted. Close this window and open Print again." }
                                }
                            }, label = { Text(stringResource(R.string.v_pt, (size).toString())) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = joinBooks, onCheckedChange = { checked ->
                            joinBooks = checked
                            printCounted = false
                            scope.launch {
                                val source = pdfFacts ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
                                pdfFacts = source
                                val result = runCatching { withContext(Dispatchers.IO) { FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks, face = pdfFace).measure(source, currentHard) } }
                                result.onSuccess { printSummary = it; printCounted = true }
                                    .onFailure { message = it.message ?: "Pages could not be counted. Close this window and open Print again." }
                            }
                        })
                        Text(stringResource(R.string.t_join_books_tables))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(FactsPrintSelection.FINAL_70 to "Final 70", FactsPrintSelection.TABLES to "Tables", FactsPrintSelection.BOTH to "Both").forEach { (value, label) ->
                            FilterChip(selected = printSelection == value, onClick = {
                                printSelection = value
                                printCounted = false
                                scope.launch {
                                    val source = pdfFacts ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
                                    pdfFacts = source
                                    val result = runCatching { withContext(Dispatchers.IO) { FactsPrintPdfRenderer(pdfTextSize, printSelection, imageLoader = repo::imageForPdf, joinBooks = joinBooks, face = pdfFace).measure(source, currentHard) } }
                                    result.onSuccess { printSummary = it; printCounted = true }
                                        .onFailure { message = it.message ?: "Pages could not be counted. Close this window and open Print again." }
                                }
                            }, label = { Text(label) })
                        }
                    }
                    if (!printCounted) Text(stringResource(R.string.print_counting))
                    else {
                        if (printSummary.final70Pages == 0 && printSelection != FactsPrintSelection.TABLES &&
                            pdfFacts?.let { final70PdfTableCells(it).isNotEmpty() } == true
                        ) Text(stringResource(R.string.print_only_cells), color = MaterialTheme.colorScheme.error)
                    Text(stringResource(R.string.v_final_70_pages, (printSummary.final70Pages).toString()))
                    Text(stringResource(R.string.v_tables_pages, (printSummary.tablePages).toString()))
                    Text(stringResource(R.string.v_total_pdf_pages_suggested_about, (printSummary.totalPages).toString()))
                    printSummary.pagesByBook.toSortedMap().forEach { (name, pages) ->
                        Text(stringResource(R.string.v_pages, (name).toString(), (pages).toString()), style = MaterialTheme.typography.bodySmall)
                    }
                    }
                }
            },
            confirmButton = {
                // Saving before the count is ready would report "nothing selected".
                McqTextButton(enabled = printCounted, onClick = {
                    printOptions = false
                    if (printSummary.totalPages == 0) {
                        pdfFacts = null
                        message = context.getString(R.string.v_there_are_no_selected_items)
                    } else printPicker.launch(when (printSelection) { FactsPrintSelection.FINAL_70 -> "MCQ-Books-Final-70.pdf"; FactsPrintSelection.TABLES -> "MCQ-Books-Tables.pdf"; FactsPrintSelection.BOTH -> "MCQ-Books-Final-70-and-Tables.pdf" })
                }) { Text(stringResource(R.string.t_save_pdf)) }
            },
            dismissButton = { McqTextButton(onClick = { printOptions = false; pdfFacts = null }) { Text(stringResource(R.string.t_cancel)) } },
        )
    }
}
