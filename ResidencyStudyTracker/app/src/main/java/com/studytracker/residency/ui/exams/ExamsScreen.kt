package com.studytracker.residency.ui.exams

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.R
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.Exam
import com.studytracker.residency.domain.Institute
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.Round
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.common.ScreenBanner
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppCheckbox
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.EmptyState
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import java.time.LocalDate

@Composable
fun ExamsScreen(container: AppContainer, onOpenSettings: () -> Unit) {
    val vm = appViewModel(container) { ExamsViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snack.showSnackbar(m)
            vm.consumeMessage()
        }
    }
    ExamsContent(ui, snack, onOpenSettings, vm::setDone, vm::setScore)
}

@Composable
internal fun ExamsContent(
    ui: ExamsUi,
    snackbar: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onDone: (ExamRow, Boolean) -> Unit,
    onScore: (Int, String) -> Unit
) {
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize()) {
        ResponsiveContent {
            val ready = ui as? ExamsUi.Ready
            AppTopBar(
                title = ready?.title ?: stringResource(R.string.tab_exams),
                onOpenSettings = onOpenSettings,
                subtitle = ready?.subtitle
            )
            when (ui) {
                ExamsUi.Loading -> LoadingState(Modifier.weight(1f))
                is ExamsUi.Error -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyState(title = "Something went wrong", message = ui.message)
                }
                is ExamsUi.Ready -> if (ui.examCount == 0) {
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        EmptyState(
                            title = "No exams in the plan",
                            message = "Import a plan text with an [EXAMS] section from Settings."
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
                    ) {
                        if (ui.banner != null) item(key = "banner") { ScreenBanner(ui.banner) }
                        item(key = "hint") {
                            Text(
                                "Only Round 1 mock days affect the pace. The other exams are informational.",
                                style = AppText.caption,
                                color = colors.muted
                            )
                        }
                        val indexed = ui.groups.withIndex().toList()
                        items(indexed, key = { "round-${it.value.round.id}" }) { (index, group) ->
                            RoundCard(group, index == 0, onDone, onScore)
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun RoundCard(
    group: RoundGroup,
    openByDefault: Boolean,
    onDone: (ExamRow, Boolean) -> Unit,
    onScore: (Int, String) -> Unit
) {
    val colors = LocalAppColors.current
    var expanded by rememberSaveable(group.round.id) { mutableStateOf(openByDefault) }
    val header = "${group.round.name}, done ${group.doneCount} of ${group.rows.size}"
    AppCard(contentPadding = PaddingValues(AppDimens.CardPadding)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppDimens.MinTouch)
                .clickable { expanded = !expanded }
                .semantics { contentDescription = if (expanded) "$header, expanded" else "$header, collapsed" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(group.round.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${Jalali.formatShort(group.round.start)} \u2013 ${Jalali.formatShort(group.round.end)}" +
                        if (group.isPaceRound) " \u00B7 pace round" else "",
                    style = AppText.caption, color = colors.muted
                )
            }
            Text("done ${group.doneCount}/${group.rows.size}", style = MaterialTheme.typography.titleSmall)
            Box(Modifier.width(AppDimens.Space))
            Icon(
                painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                contentDescription = null
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(appTween()) + fadeIn(appTween()),
            exit = shrinkVertically(appTween()) + fadeOut(appTween())
        ) {
            Column {
                if (group.rows.isEmpty()) {
                    Text("No exams in this round.", style = AppText.caption, color = colors.muted)
                }
                group.rows.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = colors.outline, modifier = Modifier.padding(vertical = 4.dp))
                    ExamItem(row, onDone, onScore)
                }
            }
        }
    }
}

@Composable
private fun ExamItem(row: ExamRow, onDone: (ExamRow, Boolean) -> Unit, onScore: (Int, String) -> Unit) {
    val colors = LocalAppColors.current
    val e = row.exam
    var score by remember(e.id) { mutableStateOf(e.score ?: "") }
    val bg = if (row.isNext) Modifier.background(colors.highlight, RoundedCornerShape(12.dp)) else Modifier
    Row(
        Modifier.fillMaxWidth().then(bg).padding(vertical = 6.dp, horizontal = if (row.isNext) 8.dp else 0.dp),
        verticalAlignment = Alignment.Top
    ) {
        AppCheckbox(
            checked = row.done,
            onCheckedChange = { onDone(row, it) },
            contentDescription = "Exam on ${Jalali.format(e.date)}, ${e.subjects}: done"
        )
        Box(Modifier.width(AppDimens.Space))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                Text(Jalali.format(e.date), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                InstituteBadge(e.institute)
            }
            if (row.isNext) Text("Next exam", style = AppText.caption.copy(fontWeight = FontWeight.Bold))
            Text(
                e.subjects,
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
            )
            Text("${e.questions} questions", style = AppText.caption, color = colors.muted)
            if (e.note.isNotBlank()) {
                Text(
                    e.note,
                    style = AppText.caption.copy(textDirection = TextDirection.Content),
                    color = colors.muted
                )
            }
            if (row.autoDone && row.done) {
                Text("Ticked automatically: a mock is logged on this date", style = AppText.caption, color = colors.muted)
            }
            OutlinedTextField(
                value = score,
                onValueChange = {
                    score = it
                    onScore(e.id, it)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch),
                label = { Text("Score (optional)") },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content)
            )
        }
    }
}

@Composable
private fun InstituteBadge(inst: Institute) {
    val colors = LocalAppColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = colors.surfaceAlt,
        border = BorderStroke(1.dp, colors.outline)
    ) {
        Text(
            if (inst == Institute.KAMRAN) "Kamran" else "Medmoshaver",
            style = AppText.caption,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

private fun sampleReady(): ExamsUi.Ready {
    val r1 = Round(1, "Round 1", LocalDate.of(2026, 11, 30), LocalDate.of(2027, 1, 21))
    val r2 = Round(2, "Round 2", LocalDate.of(2027, 1, 22), LocalDate.of(2027, 2, 28))
    fun ex(id: Int, rid: Int, d: LocalDate, i: Institute, done: Boolean, next: Boolean) = ExamRow(
        Exam(id, rid, d, i, "Internal 2 (GI, hematology)", 100, "after GI", done, null), done, false, next
    )
    return ExamsUi.Ready(
        title = "13 Azar 1405",
        subtitle = "Day 5 of 53",
        banner = null,
        groups = listOf(
            RoundGroup(r1, listOf(ex(1, 1, LocalDate.of(2026, 12, 13), Institute.KAMRAN, true, false), ex(2, 1, LocalDate.of(2026, 12, 17), Institute.KAMRAN, false, true)), true),
            RoundGroup(r2, listOf(ex(7, 2, LocalDate.of(2027, 1, 25), Institute.MEDMOSHAVER, false, false)), false)
        ),
        examCount = 3
    )
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ExamsPreviewLight() {
    PreviewBox(ThemeMode.LIGHT) {
        Box(Modifier.height(760.dp)) { ExamsContent(sampleReady(), remember { SnackbarHostState() }, {}, { _, _ -> }, { _, _ -> }) }
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun ExamsPreviewDark() {
    PreviewBox(ThemeMode.DARK) {
        Box(Modifier.height(760.dp)) { ExamsContent(sampleReady(), remember { SnackbarHostState() }, {}, { _, _ -> }, { _, _ -> }) }
    }
}
