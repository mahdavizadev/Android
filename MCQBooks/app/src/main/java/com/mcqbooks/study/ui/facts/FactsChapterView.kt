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
internal fun ColumnScope.FactsChapterView(frame: FactsFrame) = with(frame) {
    with(ui) {
        if (chapterRows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(if (chapter == -2) stringResource(R.string.v_no_rows_in_this_table) else stringResource(R.string.v_no_facts_in_this_chapter), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else LazyColumn(state = readerState, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            var lastTopic = ""
            lines.forEach { line ->
                val visible = !focusOn || line.key in keptKeys || line.topic in openTopics
                if (line.topic != lastTopic) {
                    item("topic-${line.key}") {
                        val headingRtl = containsPersianArabic(line.topic)
                        Column(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp)) {
                            Text("${readerBidiText(line.topic, headingRtl)}   ${isolateLtr("p.${line.page}")}",
                                Modifier.fillMaxWidth().padding(bottom = 4.dp),
                                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                                textAlign = if (headingRtl) TextAlign.Right else TextAlign.Left,
                                style = MaterialTheme.typography.titleMedium.copy(textDirection = if (headingRtl) TextDirection.Rtl else TextDirection.Ltr))
                            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                        }
                    }
                    val hiddenHere = if (focusOn) lines.count { it.topic == line.topic && it.tableTitle == null && it.key !in keptKeys } else 0
                    if (hiddenHere > 0) item("hidden-${line.key}") {
                        McqTextButton(onClick = { openTopics = if (line.topic in openTopics) openTopics - line.topic else openTopics + line.topic }) {
                            Text(if (line.topic in openTopics) stringResource(R.string.v_hide_again, (hiddenHere).toString()) else stringResource(R.string.v_hidden_tap_to_show, (hiddenHere).toString()), style = com.mcqbooks.study.ui.theme.McqType.small)
                        }
                    }
                    lastTopic = line.topic
                }
                if (visible) when {
                    line.fact != null -> item(line.key) {
                        val f = line.fact
                        ReaderFactLine(f, factNumbers[f.id]?.toString() ?: "•", hide, textSize, f.id in currentHard, f.id in wasHard, allMarked[f.id].orEmpty(), image = readerImages[f.id], onImageClick = { zoomedImage = it }, onTap = { tapStudied(f) }, on70 = { yes -> scope.launch { repo.setFinal70(f.id, yes) } }, onEdit = { editing = f }, onDelete = { deleting = f }, studied = isFactSequentiallyRead(f), canMarkStudied = canMarkFactStudied(f), onMarkStudied = { markStudied(f) }, onUnmarkStudied = { askUnmark(f) }, onToggleHard = { scope.launch { repo.toggleHard(f.id, round); refreshMarks() } }, onStudiedUpTo = { studiedUpTo(f) }, onStudiedClick = { tapStudied(f) })
                    }
                    line.tableTitle != null -> item(line.key) {
                        val rtl = tableRtl[line.tableKey] == true
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                val titleRtl = containsPersianArabic(line.tableTitle)
                                Text(readerBidiText(line.tableTitle, titleRtl), Modifier.weight(1f),
                                    fontWeight = FontWeight.Bold, fontSize = textSize.sp,
                                    textAlign = if (titleRtl) TextAlign.Right else TextAlign.Left,
                                    style = LocalTextStyle.current.copy(textDirection = if (titleRtl) TextDirection.Rtl else TextDirection.Ltr))
                                val all70 = line.table.all { it.displayFinal70() }
                                McqTextButton(onClick = { scope.launch { repo.setFinal70(line.table.map { it.id }, !all70) } }) { Text(if (all70) stringResource(R.string.v_all_in_70) else stringResource(R.string.v_add_all_to_70)) }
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
