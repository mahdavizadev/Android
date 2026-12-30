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
internal fun FactsBottomBar(frame: FactsFrame) = with(frame) {
    with(ui) {
        val name = book
        // In a chapter the tools hide while you scroll down, like the top bar.
        val showTools = chapter < 0 || showToolbar || search || deletedView || tablesView
        Column {
        if (!search && !deletedView && !tablesView && chapter >= 0 && name != null) {
            val index = chapters.indexOfFirst { it.number == chapter }
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row((if (showTools) Modifier else Modifier.navigationBarsPadding()).padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BarAction(label = stringResource(R.string.v_previous), icon = R.drawable.ic_study_prev, enabled = index > 0,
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
                                message = context.getString(R.string.v_all_chapters_done_now_review)
                            } else message = context.getString(R.string.v_chapter_marked_done_for_round, (atRound).toString())
                        }
                        snackbar.currentSnackbarData?.dismiss()
                        val result = snackbar.showSnackbar("Done · ${added.size} ticked", actionLabel = "Undo", duration = SnackbarDuration.Long)
                        if (result == SnackbarResult.ActionPerformed) {
                            repo.removeStudied(added, atRound)
                            repo.setChapterDone(atRound, name, number, false)
                            refreshMarks()
                        }
                    }
                }, modifier = Modifier.weight(1.6f).heightIn(min = 48.dp)) { if (done) IconLabel(R.drawable.ic_check, stringResource(R.string.v_done_undo)) else Text(stringResource(R.string.t_done), maxLines = 1) }
                BarAction(label = stringResource(R.string.v_next), icon = R.drawable.ic_study_next, enabled = index < chapters.lastIndex,
                    onClick = { if (index < chapters.lastIndex) openChapter(name, chapters[index + 1].number) }, modifier = Modifier.weight(1f))
            }
            }
        }
        if (showTools) BottomActionBar {
            BarAction(label = stringResource(R.string.v_search), icon = R.drawable.ic_facts_search, selected = search, modifier = Modifier.weight(1f),
                onClick = { deletedView = false; search = true })
            BarAction(label = stringResource(R.string.v_tables), icon = R.drawable.ic_facts_tables, selected = tablesView || chapter == -2, modifier = Modifier.weight(1f), onClick = {
                val from = book
                search = false; deletedView = false; returnToSearch = false
                chapter = -1; selectedTableName = null
                tablesBookChoice = from; tablesView = true
            })
            BarAction(label = "≈${kotlin.math.ceil(pagesUsed.values.sum()).toInt()}/70", glyph = "70", description = stringResource(R.string.v_book_sizes),
                modifier = Modifier.weight(1f), onClick = { showSizes = true })
            BarAction(label = stringResource(R.string.v_focus), icon = R.drawable.ic_facts_focus, selected = focusChoice, enabled = chapter >= 0, modifier = Modifier.weight(1f),
                onClick = { focusChoice = !focusChoice; prefs.edit().putBoolean("focus_r$round", focusChoice).apply() })
            BarAction(label = stringResource(R.string.v_menu), icon = R.drawable.ic_study_more, modifier = Modifier.weight(1f), onClick = { menu = true })
        }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FactsTopBar(frame: FactsFrame, onBack: () -> Unit) = with(frame) {
    with(ui) {
        if (chapter < 0 || showToolbar || search || deletedView || tablesView) Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val inner = search || deletedView || chapter != -1 || book != null || tablesView
            BarAction(label = if (inner) stringResource(R.string.v_back) else stringResource(R.string.v_close), icon = R.drawable.ic_back, onClick = {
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
                    when { deletedView -> stringResource(R.string.v_deleted); search -> stringResource(R.string.v_search); tablesView && tablesBookChoice == null -> stringResource(R.string.v_tables_choose_book); tablesView -> if (tablesBookChoice == ALL_BOOKS_TABLES) stringResource(R.string.v_tables_all_books) else stringResource(R.string.v_tables_2, (tablesBookChoice).toString()); chapter == -2 -> stringResource(R.string.v_table, (selectedTableName.orEmpty()).toString()); chapter >= 0 -> stringResource(R.string.v_ch, (chapter).toString(), (embeddedBidiText(currentChapter?.title.orEmpty())).toString()); book != null -> book!!; else -> stringResource(R.string.v_facts) },
                    fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            val count = if (chapter >= 0 && book != null) {
                val bookFacts = byBook[book].orEmpty().filterNot { it.id in hidden }
                " · ${bookFacts.count { it.id in studiedIds }}/${bookFacts.size}"
            } else ""
            AssistChip(onClick = { menu = true }, label = { Text("R$round$count", maxLines = 1) })
            if (atRoot) com.mcqbooks.study.ui.common.SettingsGear()
            if (chapter != -1 && !search) BarAction(
                label = if (hide) stringResource(R.string.v_show) else stringResource(R.string.v_hide),
                icon = if (hide) R.drawable.ic_facts_show else R.drawable.ic_facts_hide,
                selected = hide,
                onClick = { hide = !hide; repo.setHideMode(hide) },
            )
        }
    }
}
