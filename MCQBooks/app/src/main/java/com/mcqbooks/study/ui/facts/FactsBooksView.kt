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
internal fun ColumnScope.FactsBooksView(frame: FactsFrame) = with(frame) {
    with(ui) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.v_round, (round).toString()), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                (FIRST_FACTS_ROUND..LAST_FACTS_ROUND).forEach { n ->
                    FilterChip(
                        selected = round == n,
                        onClick = { trySetRound(n) },
                        enabled = n <= round || (n == round + 1 && canAdvanceRound),
                        label = { Text("$n") },
                    )
                }
            }
            Text(
                when {
                    canAdvanceRound && round < LAST_FACTS_ROUND -> stringResource(R.string.v_round_ready_you_can_move, (round).toString())
                    round <= 1 -> stringResource(R.string.v_round_1_mark_every_chapter, (booksDoneCount).toString(), (books.size).toString())
                    else -> stringResource(R.string.v_round_mark_done_on_chapters, (round).toString(), (incompleteStarredForRound.size).toString())
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            val next = continueFact()
            McqButton(
                onClick = {
                    if (next != null) continueAt(next)
                    else {
                        val last = prefs.getString("last_book", null)
                        val c = prefs.getInt("last_chapter", -1)
                        if (last != null && c >= 0 && active.any { it.book == last && it.chapter == c }) openChapter(last, c, restorePosition = true)
                        else message = context.getString(R.string.v_all_facts_are_marked_studied)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Text(
                    if (next == null) stringResource(R.string.t_continue)
                    else stringResource(R.string.continue_facts_book, next.book, next.chapter),
                    textAlign = TextAlign.Center,
                )
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
            item("total") {
                Column(Modifier.padding(bottom = 6.dp)) {
                    Text(stringResource(R.string.x_final70_so_far, "%.1f").format(pagesUsed.values.sum()), style = MaterialTheme.typography.titleSmall)
                    if (pageCounts.isEmpty()) Text(stringResource(R.string.t_suggested_pages_per_book_are), style = MaterialTheme.typography.bodySmall)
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
                            Text(if (completed == bookChapters.size) stringResource(R.string.v_round_2, (round).toString()) else stringResource(R.string.v_chapters, (completed).toString(), (bookChapters.size).toString()), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                        }
                        SoftProgress(if (counted.isEmpty()) 0f else studied.toFloat() / counted.size, Modifier.fillMaxWidth())
                        Text(stringResource(R.string.v_studied_hard, (studied).toString(), (counted.size).toString(), (hard).toString()), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (share == null) "≈ %.1f pages".format(used)
                            else "≈ %.1f of %.1f suggested pages  ·  %.1f %s".format(used, share, kotlin.math.abs(used - share), if (used > share) stringResource(R.string.v_over) else stringResource(R.string.v_to_spare)),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (share != null && used > share) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
