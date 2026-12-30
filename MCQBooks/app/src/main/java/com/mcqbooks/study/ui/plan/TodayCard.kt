package com.mcqbooks.study.ui.plan

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mcqbooks.study.R
import com.mcqbooks.study.data.plan.TodaySummary
import com.mcqbooks.study.ui.common.McqBottomSheet
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.theme.Dimens
import com.mcqbooks.study.ui.theme.status

private const val STEP = 10

/** The Today tab: ring, main button, [middle] (continue studying), then the rows. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun TodayCard(
    bookCount: Int,
    onContinue: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onCalendar: () -> Unit,
    middle: @Composable () -> Unit,
) {
    val model: TodayViewModel = viewModel()
    val summary by model.summary.collectAsStateWithLifecycle()
    val exam by model.nextExamRow.collectAsStateWithLifecycle()
    var adjust by remember { mutableStateOf(false) }
    LaunchedEffect(bookCount) { model.refresh() }
    val today = summary ?: return

    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Dimens.sm), Alignment.CenterHorizontally) {
        Ring(today)
        if (today.total == 0) {
            Text(stringResource(R.string.t_nothing_planned_today_open_adjust))
        } else {
            McqButton(onClick = onContinue, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(
                    when (today.done) {
                        0 -> stringResource(R.string.v_start_2)
                        today.total -> stringResource(R.string.v_done_for_today_look_again)
                        else -> stringResource(R.string.v_continue)
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        McqTextButton(onClick = { adjust = true }) { Text(stringResource(R.string.t_adjust_today)) }
        middle()
        Column(Modifier.fillMaxWidth()) {
            PlanRow(exam.first, exam.second, onCalendar)
            HorizontalDivider()
            PlanRow("Stats", null, onStats)
            HorizontalDivider()
            PlanRow("Plan settings", null, onSettings)
        }
    }

    if (adjust) McqBottomSheet(onDismissRequest = { adjust = false }) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Dimens.md).padding(bottom = Dimens.lg)) {
            Text(stringResource(R.string.t_adjust_today), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.v_done_left, (today.done).toString(), (today.total - today.done).toString()))
            if (today.total > today.done) PlanRow("Fewer", "$STEP questions less", { model.change(more = -STEP) })
            PlanRow("More", "$STEP questions more", { model.change(more = STEP) })
            today.books.forEach { (id, name) ->
                PlanRow("Skip a book today", name, { model.change(skip = id) })
            }
            PlanRow("Rebuild", "Make today's list again", { model.rebuild() })
        }
    }
}

/** Three arcs, one for each kind of question; the filled part of each is done. */
@Composable
private fun Ring(today: TodaySummary) {
    val parts = listOf(
        Triple("New", today.new, MaterialTheme.colorScheme.onSurface),
        Triple("Mistakes", today.mistakes, MaterialTheme.status.danger),
        Triple("Review", today.review, MaterialTheme.status.warning),
    )
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val left = today.total - today.done
    Box(Modifier.size(180.dp), Alignment.Center) {
        val spoken = stringResource(R.string.x_done_left, today.done, left)
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = spoken }) {
            val width = 14.dp.toPx()
            val box = Size(size.width - width, size.height - width)
            val corner = Offset(width / 2, width / 2)
            val stroke = Stroke(width)
            fun arc(color: Color, start: Float, sweep: Float) = drawArc(color, start, sweep, false, corner, box, style = stroke)
            if (today.total == 0) arc(empty, 0f, 360f) else {
                var start = -90f
                parts.forEach { (_, count, color) ->
                    val sweep = 360f * count.second / today.total
                    if (count.second > 0) {
                        val shown = (sweep - 3f).coerceAtLeast(1f)
                        arc(color.copy(alpha = 0.22f), start, shown)
                        arc(color, start, shown * count.first / count.second)
                    }
                    start += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$left", style = MaterialTheme.typography.displayMedium)
            Text(stringResource(R.string.t_left))
            Text(stringResource(R.string.v_done_2, (today.done).toString()), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        parts.forEach { (label, count, color) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(color, CircleShape))
                    Text(" $label", style = MaterialTheme.typography.labelMedium)
                }
                Text("${count.first}/${count.second}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun PlanRow(title: String, note: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = Dimens.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        McqIcon(R.drawable.ic_study_next, null)
    }
}
