package com.studytracker.residency.ui.progress

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.GroupState
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.common.GroupSummary
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.common.ScreenBanner
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.EmptyState
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.ThinProgressBar
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(container: AppContainer, onOpenSettings: () -> Unit) {
    val vm = appViewModel(container) { ProgressViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    ProgressContent(ui, onOpenSettings)
}

@Composable
internal fun ProgressContent(ui: ProgressUi, onOpenSettings: () -> Unit) {
    val colors = LocalAppColors.current
    ResponsiveContent {
        val ready = ui as? ProgressUi.Ready
        AppTopBar(
            title = ready?.title ?: stringResource(R.string.tab_progress),
            onOpenSettings = onOpenSettings,
            subtitle = ready?.subtitle
        )
        when (ui) {
            ProgressUi.Loading -> LoadingState(Modifier.weight(1f))
            is ProgressUi.Error -> Box(Modifier.weight(1f).fillMaxWidth()) {
                EmptyState(title = "Something went wrong", message = ui.message)
            }
            is ProgressUi.Ready -> LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
            ) {
                if (ui.banner != null) item(key = "banner") { ScreenBanner(ui.banner) }
                if (ui.roundSummaries.isNotEmpty()) {
                    item(key = "round-report") {
                        AppCard {
                            SectionHeader("Round report")
                            Text(
                                "Each round has a separate record of pages and books completed.",
                                style = AppText.caption,
                                color = colors.muted
                            )
                            ui.roundSummaries.forEachIndexed { index, summary ->
                                if (index > 0) HorizontalDivider(color = colors.outline)
                                RoundSummaryRow(summary)
                            }
                        }
                    }
                }
                item(key = "chart") {
                    AppCard {
                        SectionHeader("Pages studied vs plan")
                        ProgressChart(
                            baseline = ui.baseline,
                            studied = ui.studied,
                            mockDays = ui.mockDays,
                            todayDay = ui.todayDay,
                            dayLabel = { day -> Jalali.formatShort(ui.anchor.plusDays((day - 1).toLong())) }
                        )
                        val r = abs(ui.ahead).roundToInt()
                        val (text, color) = when {
                            !ui.started -> "The plan has not started yet." to colors.muted
                            r == 0 -> "On plan." to colors.text
                            ui.ahead > 0 -> "${formatFigure(abs(ui.ahead))} pages ahead of plan." to colors.ok
                            else -> "${formatFigure(abs(ui.ahead))} pages behind plan." to colors.bad
                        }
                        Text(
                            text,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = color
                        )
                    }
                }
                items(ui.groups.size, key = { "group-${ui.groups[it].state.group}" }) { i ->
                    val g = ui.groups[i]
                    AppCard {
                        GroupSummary(g.state)
                        Text("Pages per day, last 7 days", style = AppText.caption, color = colors.muted)
                        MiniBars(
                            values = g.last7,
                            color = colors.group(g.state.group),
                            description = "Group ${g.state.group.name} pages per day over the last 7 days: " +
                                g.last7.joinToString(", ")
                        )
                    }
                }
                if (ui.subjectGroups.isNotEmpty()) {
                    item(key = "subjects") { SubjectSection(ui.subjectGroups) }
                }
            }
        }
    }
}

@Composable
private fun RoundSummaryRow(summary: RoundSummary) {
    val colors = LocalAppColors.current
    var expanded by rememberSaveable(summary.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(summary.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    "${summary.durationDays} days · ${summary.pagesRead} pages · ${summary.studyDays} study days",
                    style = AppText.caption,
                    color = colors.muted
                )
                Text(
                    summary.averagePagesPerDay?.let { "${formatFigure(it, 1)} pages / study day" }
                        ?: "No pages logged yet",
                    style = AppText.caption,
                    color = colors.brand
                )
            }
            Icon(
                painterResource(if (expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more),
                contentDescription = if (expanded) "Collapse ${summary.name}" else "Show ${summary.name} book progress",
                tint = colors.muted
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(appTween()) + fadeIn(appTween()),
            exit = shrinkVertically(appTween()) + fadeOut(appTween())
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                summary.subjects.forEach { subject ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                subject.name,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (subject.pages != null) "${subject.read} / ${subject.pages}" else "${subject.read} read",
                                style = AppText.caption,
                                color = colors.muted
                            )
                        }
                        if (subject.pages != null && subject.pages > 0) {
                            ThinProgressBar(
                                progress = (subject.read.toFloat() / subject.pages).coerceIn(0f, 1f),
                                color = colors.brand,
                                contentDescription = "${subject.name} in ${summary.name}: ${subject.read} of ${subject.pages} pages"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBars(values: List<Int>, color: Color, description: String, modifier: Modifier = Modifier) {
    val track = LocalAppColors.current.outline
    val maxV = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .semantics { contentDescription = description }
    ) {
        val n = values.size.coerceAtLeast(1)
        val gap = 6.dp.toPx()
        val bw = (size.width - gap * (n - 1)) / n
        values.forEachIndexed { i, v ->
            val x = i * (bw + gap)
            val hh = if (v <= 0) 2.dp.toPx() else (v.toFloat() / maxV) * size.height
            drawRoundRect(
                color = if (v <= 0) track else color,
                topLeft = Offset(x, size.height - hh),
                size = Size(bw, hh),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
        }
    }
}

@Composable
private fun SubjectSection(groups: List<SubjectGroup>) {
    val colors = LocalAppColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    AppCard(contentPadding = PaddingValues(AppDimens.CardPadding)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppDimens.MinTouch)
                .clickable { expanded = !expanded }
                .semantics { contentDescription = if (expanded) "Per-subject progress, expanded" else "Per-subject progress, collapsed" },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Per-subject progress", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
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
            Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)) {
                groups.forEach { sg ->
                    Text(
                        "Group ${sg.group.name}",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.group(sg.group)
                    )
                    sg.rows.forEach { row ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    row.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    if (row.pages != null) "${row.read} / ${row.pages}" else "${row.read} read",
                                    style = AppText.caption,
                                    color = colors.muted
                                )
                            }
                            if (row.pages != null && row.pages > 0) {
                                ThinProgressBar(
                                    progress = (row.read.toFloat() / row.pages).coerceIn(0f, 1f),
                                    color = colors.group(sg.group),
                                    contentDescription = "${row.name}: ${row.read} of ${row.pages} pages"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sampleReady(): ProgressUi.Ready {
    val baseline = List(53) { (it + 1) * 200.0 }
    val studied = List(53) { minOf(it + 1, 5) * 178.0 }
    return ProgressUi.Ready(
        title = "13 Azar 1405",
        subtitle = "Day 5 of 53 \u00B7 48 days to round end \u00B7 157 days to exam",
        banner = null,
        anchor = java.time.LocalDate.of(2026, 11, 30),
        baseline = baseline,
        studied = studied,
        mockDays = listOf(14, 18, 24, 35, 41, 47),
        todayDay = 5,
        ahead = -110.0,
        started = true,
        groups = listOf(
            GroupProgress(GroupState(GroupId.A, 1228, 712, 516, 2, 258.0, 0, 0), listOf(0, 0, 178, 178, 178, 0, 40)),
            GroupProgress(GroupState(GroupId.B, 5450, 0, 5450, 36, 151.4, 0, 0), List(7) { 0 })
        ),
        subjectGroups = listOf(
            SubjectGroup(GroupId.A, listOf(SubjectRow("Pulmonology", 242, 242), SubjectRow("Cardiology", 120, 470))),
            SubjectGroup(GroupId.C, listOf(SubjectRow("Pathology", 0, null)))
        ),
        roundSummaries = listOf(
            RoundSummary(1, "Round 1", 53, 420, 3, 140.0, listOf(SubjectRow("Pulmonology", 242, 242), SubjectRow("Cardiology", 178, 470))),
            RoundSummary(2, "Round 2", 40, 0, 0, null, listOf(SubjectRow("Pulmonology", 0, 242), SubjectRow("Cardiology", 0, 470)))
        )
    )
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProgressPreviewLight() {
    PreviewBox(ThemeMode.LIGHT) { Box(Modifier.height(860.dp)) { ProgressContent(sampleReady()) {} } }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProgressPreviewDark() {
    PreviewBox(ThemeMode.DARK) { Box(Modifier.height(860.dp)) { ProgressContent(sampleReady()) {} } }
}
