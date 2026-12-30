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

/** A table row without sideways scrolling: name and value side by side, or "column: value" lines under the name. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FactsFrame.TableRow(number: String, name: String, columns: List<String>, cells: List<FactEntity>, rtl: Boolean, onCellTap: (FactEntity) -> Unit) = with(ui) {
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
      Column(modifier) {
        val nameRtl = containsPersianArabic(name)
        Text(readerBidiText(name, nameRtl), Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), fontSize = (textSize - 1).sp,
            fontWeight = FontWeight.SemiBold,
            style = LocalTextStyle.current.copy(textAlign = if (rtl) TextAlign.Right else TextAlign.Left, textDirection = if (nameRtl) TextDirection.Rtl else TextDirection.Ltr),
            color = if (rowStudied) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Box(Modifier.padding(horizontal = 6.dp)) { FactMarks(cells.maxOf { it.displayStars() }.coerceIn(1, 3), false, false, emptyList()) }
      }
    }
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        val shaded = (number.toIntOrNull() ?: 1) % 2 == 0
        Column(Modifier.fillMaxWidth().background(if (shaded) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.background).padding(vertical = 2.dp)) {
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
