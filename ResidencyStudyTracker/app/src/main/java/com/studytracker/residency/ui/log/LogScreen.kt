package com.studytracker.residency.ui.log

import com.studytracker.residency.ui.components.Collapsible

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.R
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.GroupId
import com.studytracker.residency.domain.Integrity
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.common.LoadingState
import com.studytracker.residency.ui.common.ScreenBanner
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.EmptyState
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.formatFigure
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.ui.theme.appTween
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun LogScreen(container: AppContainer, onOpenSettings: () -> Unit) {
    val vm = appViewModel(container) { LogViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    var sheetEpoch by rememberSaveable { mutableStateOf<Long?>(null) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    LogContent(
        ui = ui,
        snackbar = snack,
        onOpenSettings = onOpenSettings,
        onOpenDay = { sheetEpoch = it.toEpochDay() },
        onShowMore = vm::showMore,
        onCopyTemplate = {
            val t = (ui as? LogUi.Ready)?.template
            if (t != null) {
                clipboard.setText(AnnotatedString(t))
                scope.launch { snack.showSnackbar("Report template copied") }
            }
        },
        onCopyAll = {
            scope.launch {
                try {
                    clipboard.setText(AnnotatedString(vm.exportPlanText()))
                    snack.showSnackbar("All data copied as plan text")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    snack.showSnackbar("Could not copy: ${e.message ?: "unknown error"}")
                }
            }
        }
    )

    sheetEpoch?.let { epoch ->
        QuickLogSheet(
            container = container,
            initialDate = LocalDate.ofEpochDay(epoch),
            onDismiss = { sheetEpoch = null }
        )
    }
}

@Composable
internal fun LogContent(
    ui: LogUi,
    snackbar: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    onShowMore: () -> Unit,
    onCopyTemplate: () -> Unit,
    onCopyAll: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize()) {
        ResponsiveContent {
            val ready = ui as? LogUi.Ready
            AppTopBar(
                title = ready?.title ?: stringResource(R.string.tab_log),
                onOpenSettings = onOpenSettings,
                subtitle = ready?.subtitle
            )
            when (ui) {
                LogUi.Loading -> LoadingState(Modifier.weight(1f))
                is LogUi.Error -> Box(Modifier.weight(1f).fillMaxWidth()) {
                    EmptyState(title = "Something went wrong", message = ui.message)
                }
                is LogUi.Ready -> LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
                ) {
                    if (ui.banner != null) item(key = "banner") { ScreenBanner(ui.banner) }
                    item(key = "buttons") {
                        Collapsible("copy tools") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                                OutlinedButton(
                                    onClick = onCopyTemplate,
                                    modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)
                                ) { Text("Copy report template") }
                                OutlinedButton(
                                    onClick = onCopyAll,
                                    modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)
                                ) { Text("Copy all data") }
                            }
                        }
                    }
                    if (ui.rows.isEmpty()) {
                        item(key = "empty") {
                            AppCard {
                                Text("No days to show yet", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Days appear here once the pace round has started.",
                                    style = AppText.caption, color = colors.muted
                                )
                            }
                        }
                    }
                    items(ui.rows, key = { it.day }) { row ->
                        AppCard(
                            onClick = { onOpenDay(row.date) },
                            containerColor = if (row.isMock) colors.highlight else androidx.compose.ui.graphics.Color.Unspecified
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Day ${row.day} \u00B7 ${Jalali.formatShort(row.date)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    "${row.pages} pages",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            if (row.isMock) {
                                Text(row.mockLabel ?: "Mock day", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (row.read.isNotBlank()) {
                                Text(
                                    row.read,
                                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content)
                                )
                            }
                            if (!row.logged) {
                                Text("Nothing logged \u2013 tap to add", style = AppText.caption, color = colors.muted)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                                val vs = row.vsTarget
                                if (vs == null) {
                                    Text("vs target: -", style = AppText.caption, color = colors.muted)
                                } else {
                                    Text(
                                        "vs target: ${formatFigure(vs, 0, signed = true)}",
                                        style = AppText.caption.copy(fontWeight = FontWeight.Bold),
                                        color = if (vs >= 0) colors.ok else colors.bad
                                    )
                                }
                                Text("Sheet: ${row.sheet ?: "-"}", style = AppText.caption, color = colors.muted)
                                Text("Anki: ${row.anki ?: "-"}", style = AppText.caption, color = colors.muted)
                            }
                        }
                    }
                    if (ui.canShowMore) {
                        item(key = "more") {
                            OutlinedButton(
                                onClick = onShowMore,
                                modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
                            ) { Text("Show more") }
                        }
                    }
                    item(key = "setup") { SetupSection(ui) }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun SetupSection(ui: LogUi.Ready) {
    val colors = LocalAppColors.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    AppCard {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = AppDimens.MinTouch)
                .clickable { expanded = !expanded }
                .semantics {
                    contentDescription = if (expanded) "Setup and checks, expanded" else "Setup and checks, collapsed"
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Setup and checks", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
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
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                SectionHeader("Segments")
                Row(Modifier.fillMaxWidth()) {
                    listOf("Group", "From", "To", "Reading days").forEach {
                        Text(it, style = AppText.caption.copy(fontWeight = FontWeight.Bold), color = colors.muted, modifier = Modifier.weight(1f))
                    }
                }
                ui.segments.forEach { s ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.group.name, style = MaterialTheme.typography.bodyMedium, color = colors.group(s.group), modifier = Modifier.weight(1f))
                        Text("${s.fromDay}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${s.toDay}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${s.readingDays}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    }
                }
                Text(
                    if (ui.placeholder) "Placeholder segments: replace when the real order is known."
                    else "Segments were set by hand.",
                    style = MaterialTheme.typography.bodyMedium
                )
                SectionHeader("Integrity")
                Text(
                    if (ui.integrity.ok) "OK" else "Needs attention",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (ui.integrity.ok) colors.ok else colors.bad
                )
                Text(
                    "Reading days: ${ui.integrity.readingDays} of ${ui.integrity.expectedReadingDays}",
                    style = AppText.caption, color = colors.muted
                )
                ui.integrity.messages.forEach { Text("\u2022 $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

private fun sampleReady(): LogUi.Ready = LogUi.Ready(
    title = "13 Azar 1405",
    subtitle = "Day 5 of 53",
    banner = null,
    today = LocalDate.of(2026, 12, 4),
    rows = listOf(
        LogRow(LocalDate.of(2026, 12, 4), 5, "", 0, 258.0, false, null, null, null, false),
        LogRow(LocalDate.of(2026, 12, 3), 4, "Cardiology 178", 178, -22.0, false, null, null, 0, true),
        LogRow(LocalDate.of(2026, 12, 2), 3, "Cardiology 114, Pulmonology 64", 178, 8.0, false, null, "yes", 500, true),
        LogRow(LocalDate.of(2026, 12, 13), 14, "", 0, null, true, "Mock 1 (62%)", null, 40, true)
    ),
    canShowMore = true,
    template = "Day 5 (13 Azar): Cardiology 120, Rheumatology 90 | sheet: yes | anki: 60",
    segments = listOf(
        SegmentRow(GroupId.A, 1, 6, 6),
        SegmentRow(GroupId.B, 7, 42, 33),
        SegmentRow(GroupId.C, 43, 53, 8)
    ),
    placeholder = true,
    integrity = Integrity(true, emptyList(), 47, 47)
)

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun LogPreviewLight() {
    PreviewBox(ThemeMode.LIGHT) {
        Box(Modifier.height(860.dp)) { LogContent(sampleReady(), remember { SnackbarHostState() }, {}, {}, {}, {}, {}) }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun LogPreviewDark() {
    PreviewBox(ThemeMode.DARK) {
        Box(Modifier.height(860.dp)) { LogContent(sampleReady(), remember { SnackbarHostState() }, {}, {}, {}, {}, {}) }
    }
}
