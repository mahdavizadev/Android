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
internal fun ColumnScope.FactsChapterList(frame: FactsFrame) = with(frame) {
    with(ui) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            McqTextButton(onClick = { book = null }) { Text(stringResource(R.string.t_all_books)) }
            Text(
                stringResource(R.string.v_round_chapters_done, (round).toString(), (chapters.count { ch -> chapterDone.any { it.roundNumber == round && it.book == book && it.chapter == ch.number && it.done } }).toString(), (chapters.size).toString()),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            continueFact(book)?.let { next ->
                McqButton(onClick = { continueAt(next) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(stringResource(R.string.continue_facts_chapter, next.chapter))
                }
            }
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
                        Text(if (ch.number == 0) stringResource(R.string.v_unchaptered) else stringResource(R.string.v_chapter_3, (ch.number).toString(), (embeddedBidiText(ch.title)).toString()), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.v_studied_hard_in_70, (chStudied).toString(), (chCounted.size).toString(), (hard).toString(), (in70).toString()), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        if (isDone) stringResource(R.string.v_done) else stringResource(R.string.v_open),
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
                    Text(stringResource(R.string.v_review_tables_after_the_last, (tableCount).toString()))
                }
            }
        }
    }
}
