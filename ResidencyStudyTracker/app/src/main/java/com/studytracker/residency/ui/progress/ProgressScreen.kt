package com.studytracker.residency.ui.progress

import com.studytracker.residency.ui.components.Collapsible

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
import com.studytracker.residency.domain.NextExamReadiness
import com.studytracker.residency.domain.BookPageProgress
import com.studytracker.residency.domain.BookPagePosition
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
                ui.nextExamReadiness?.let { readiness ->
                    item(key = "next-exam-readiness") {
                        AppCard { NextExamReadinessSummary(readiness) }
                    }
                }
                item(key = "study-timeline") {
                    AppCard {
                        SectionHeader("Study plan timeline")
                        ProgressChart(
                            baseline = ui.chartBaseline,
                            studied = ui.chartStudied,
                            mockDays = ui.chartMockDays,
                            todayDay = ui.chartTodayDay,
                            dayLabel = { day -> ui.chartDayLabels.getOrNull(day - 1) ?: "Day $day" }
                        )
                    }
                }
                if (ui.roundSummaries.isNotEmpty()) {
                    item(key = "round-report") {
                        Collapsible("round report") {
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
                }
                item(key = "book-progress") {
                    Collapsible("book position") {
                        AppCard {
                            SectionHeader("Book/page progress")
                            BookPageProgressSummary(ui.bookProgress)
                        }
                    }
                }
                if (ui.groups.isNotEmpty()) {
                    item(key = "groups") {
                        Collapsible("group details") {
                            ui.groups.forEach { g ->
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
                        }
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
private fun NextExamReadinessSummary(readiness: NextExamReadiness) {
    val colors = LocalAppColors.current
    SectionHeader("Next exam readiness")
    Text(
        readiness.exam.subjects,
        style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
    )
    Text(
        "${Jalali.formatShort(readiness.exam.date)} · " +
            if (readiness.daysUntil == 0) "Today" else "in ${readiness.daysUntil} days",
        style = AppText.caption,
        color = colors.muted
    )
    if (readiness.unmatched) {
        Text(
            "I couldn't match this exam's subject description to your configured books. Check the exam subject names or book aliases.",
            style = AppText.caption,
            color = colors.bad
        )
        return
    }
    readiness.books.forEach { book ->
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(book.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (book.pages != null) "${book.readPages} / ${book.pages}" else "${book.readPages} read",
                    style = AppText.caption,
                    color = colors.muted
                )
            }
            if (book.pages != null && book.pages > 0) {
                ThinProgressBar(
                    progress = (book.readPages.toFloat() / book.pages).coerceIn(0f, 1f),
                    color = colors.brand,
                    contentDescription = "${book.name}: ${book.readPages} of ${book.pages} pages"
                )
            }
            val status = when {
                book.complete -> "Completed"
                book.pages == null || book.pages <= 0 -> "Add this book's page count"
                book.projectedCompletion == null -> "No reliable completion projection"
                book.projectedCompletion.isAfter(readiness.exam.date) ->
                    "At risk · projected ${Jalali.formatShort(book.projectedCompletion)}"
                else -> "On track · projected ${Jalali.formatShort(book.projectedCompletion)}"
            }
            Text(
                status,
                style = AppText.caption,
                color = when {
                    book.complete -> colors.brand
                    book.projectedCompletion != null && book.projectedCompletion.isAfter(readiness.exam.date) -> colors.bad
                    else -> colors.muted
                }
            )
        }
    }
    if (!readiness.projectionAvailable) {
        Text(
            "The schedule for this exam round is unavailable, so only logged book completion can be shown.",
            style = AppText.caption,
            color = colors.muted
        )
    } else if (readiness.projectionUsesDefaultSchedule) {
        Text(
            "This exam is in another round. Its projection uses the standard group allocation, not custom day boundaries from the active round.",
            style = AppText.caption,
            color = colors.muted
        )
    }
}

@Composable
private fun BookPageProgressSummary(progress: BookPageProgress) {
    val colors = LocalAppColors.current
    if (progress.missingBook != null || progress.totalPages <= 0) {
        Text(
            if (progress.missingBook == "No books configured") {
                "Add your books to see progress by book and page."
            } else {
                "Add a page count for ${progress.missingBook} (and any other books missing page counts) to show an accurate book/page position."
            },
            style = AppText.caption,
            color = colors.bad
        )
        Text(
            "Today · ${formatFigure(progress.pagesToday.toDouble(), 0)} pages",
            style = AppText.caption, color = colors.brand
        )
        return
    }

    BookPageProgressBar(progress)
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Plan", style = AppText.caption, color = colors.muted)
            Text(
                progress.planned?.let(::formatBookPosition) ?: "Not started",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Last page studied", style = AppText.caption, color = colors.muted)
            Text(
                progress.studied?.let(::formatBookPosition) ?: "Not started",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )
        }
    }
    Text(
        "Today · ${formatFigure(progress.pagesToday.toDouble(), 0)} pages",
        style = AppText.caption,
        color = colors.brand
    )
    Text(
        "The comparison follows your saved group and book order.",
        style = AppText.caption,
        color = colors.muted
    )
}

private fun formatBookPosition(position: BookPagePosition): String =
    "${position.book} · p. ${formatFigure(position.page.toDouble(), 0)} / ${formatFigure(position.bookPages.toDouble(), 0)}"

@Composable
private fun BookPageProgressBar(progress: BookPageProgress) {
    val colors = LocalAppColors.current
    val description = buildString {
        append("Book progress. Planned: ")
        append(progress.planned?.let(::formatBookPosition) ?: "not started")
        append(". Studied: ")
        append(progress.studied?.let(::formatBookPosition) ?: "not started")
    }
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(24.dp)
            .semantics { contentDescription = description }
    ) {
        val trackHeight = 8.dp.toPx()
        val top = (size.height - trackHeight) / 2f
        val radius = CornerRadius(trackHeight / 2f)
        drawRoundRect(
            color = colors.outline,
            topLeft = Offset(0f, top),
            size = Size(size.width, trackHeight),
            cornerRadius = radius
        )
        val actualX = size.width * progress.studiedFraction.coerceIn(0f, 1f)
        if (actualX > 0f) {
            drawRoundRect(
                color = colors.brand,
                topLeft = Offset(0f, top),
                size = Size(actualX, trackHeight),
                cornerRadius = radius
            )
        }
        val planX = size.width * progress.plannedFraction.coerceIn(0f, 1f)
        drawLine(
            color = colors.muted,
            start = Offset(planX, 1.dp.toPx()),
            end = Offset(planX, size.height - 1.dp.toPx()),
            strokeWidth = 2.dp.toPx()
        )
        drawCircle(
            color = colors.text,
            radius = 5.dp.toPx(),
            center = Offset(actualX, size.height / 2f)
        )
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
    return ProgressUi.Ready(
        title = "Sample progress",
        subtitle = "Example schedule · preview only",
        banner = null,
        groups = listOf(
            GroupProgress(GroupState(GroupId.A, 300, 120, 180, 2, 60.0, 0, 0), listOf(0, 0, 60, 60, 60, 0, 15)),
            GroupProgress(GroupState(GroupId.B, 500, 0, 500, 5, 100.0, 0, 0), List(7) { 0 })
        ),
        subjectGroups = listOf(
            SubjectGroup(GroupId.A, listOf(SubjectRow("Core Medicine", 120, 300))),
            SubjectGroup(GroupId.B, listOf(SubjectRow("Surgery", 0, 500))),
            SubjectGroup(GroupId.C, listOf(SubjectRow("Pathology", 0, null)))
        ),
        bookProgress = BookPageProgress(
            totalPages = 800,
            planned = BookPagePosition("Core Medicine", 240, 300, 240),
            studied = BookPagePosition("Core Medicine", 180, 300, 180),
            missingBook = null
        ),
        roundSummaries = listOf(
            RoundSummary(1, "Round 1", 53, 120, 2, 60.0, listOf(SubjectRow("Core Medicine", 120, 300), SubjectRow("Surgery", 0, 500))),
            RoundSummary(2, "Round 2", 40, 0, 0, null, listOf(SubjectRow("Core Medicine", 0, 300), SubjectRow("Surgery", 0, 500)))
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
