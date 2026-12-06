package com.studytracker.residency.ui.imports

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.data.LogMode
import com.studytracker.residency.domain.ThemeMode
import com.studytracker.residency.plantext.Msg
import com.studytracker.residency.plantext.ParseOutcome
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.PreviewBox
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatusBanner
import com.studytracker.residency.ui.components.StatusKind
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors

@Composable
fun ImportScreen(container: AppContainer, onBack: () -> Unit) {
    val vm = appViewModel(container) { ImportViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val replaceConfirmationDays by vm.replaceConfirmationDays.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snackbar.showSnackbar(m)
            vm.consumeMessage()
        }
    }

    ImportContent(
        ui = ui,
        snackbar = snackbar,
        onBack = onBack,
        onTextChange = vm::setText,
        onPaste = {
            val t = clipboard.getText()?.text
            if (t.isNullOrBlank()) vm.postMessage("The clipboard is empty") else vm.setText(t)
        },
        onClear = vm::clear,
        onMode = vm::setMode,
        onApply = vm::apply,
        onExport = vm::export,
        onCopy = {
            ui.exported?.let {
                clipboard.setText(AnnotatedString(it))
                vm.postMessage("Plan text copied")
            }
        },
        onShare = {
            ui.exported?.let {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, it)
                }
                context.startActivity(Intent.createChooser(send, "Share plan text"))
            }
        }
    )

    replaceConfirmationDays?.let { days ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = vm::cancelReplaceAll,
            title = { Text("Replace your saved reading log?") },
            text = { Text("You currently have $days logged days. Replace all of them with the imported log? This cannot be undone unless you restore a backup.") },
            confirmButton = { TextButton(onClick = vm::confirmReplaceAll) { Text("Replace all") } },
            dismissButton = { TextButton(onClick = vm::cancelReplaceAll) { Text("Keep my log") } }
        )
    }
}

private fun Msg.display(): String = if (line != null) "Line $line: $text" else text

private fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"

@Composable
internal fun ImportContent(
    ui: ImportUi,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onTextChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onMode: (LogMode) -> Unit,
    onApply: () -> Unit,
    onExport: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize()) {
        ResponsiveContent {
            AppTopBar(title = "Import plan", onOpenSettings = null, onBack = onBack)
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(AppDimens.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
            ) {
                item {
                    AppCard {
                        OutlinedTextField(
                            value = ui.text,
                            onValueChange = onTextChange,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Plan text") },
                            placeholder = { Text("PLAN v1 ...") },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                            minLines = 8,
                            maxLines = 14
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                            OutlinedButton(
                                onClick = onPaste,
                                modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                            ) { Text("Paste") }
                            TextButton(
                                onClick = onClear,
                                enabled = ui.text.isNotEmpty(),
                                modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                            ) { Text("Clear") }
                        }
                    }
                }

                val p = ui.preview
                if (ui.text.isBlank()) {
                    item {
                        AppCard {
                            Text("Preview", style = MaterialTheme.typography.titleMedium)
                            Text("Paste a plan text to see every change before anything is saved.", style = AppText.caption, color = colors.muted)
                        }
                    }
                } else if (p == null || !ui.previewCurrent) {
                    item {
                        AppCard { Text("Reading the text...", style = AppText.caption, color = colors.muted) }
                    }
                } else {
                    val out = p.outcome
                    if (out.errors.isNotEmpty()) {
                        item {
                            StatusBanner(
                                summary = plural(out.errors.size, "error", "errors") + ": fix them to apply",
                                details = out.errors.map { it.display() },
                                kind = StatusKind.Error,
                                initiallyExpanded = true
                            )
                        }
                    }
                    if (out.warnings.isNotEmpty()) {
                        item {
                            StatusBanner(
                                summary = plural(out.warnings.size, "warning", "warnings") + " (they do not block)",
                                details = out.warnings.map { it.display() },
                                kind = StatusKind.Warning
                            )
                        }
                    }
                    item {
                        AppCard {
                            SectionHeader("Changes")
                            if (out.errors.isNotEmpty()) {
                                Text("Changes are shown once the errors are fixed.", style = AppText.caption, color = colors.muted)
                            } else {
                                if (out.changes.isEmpty()) {
                                    Text("No changes to the plan settings.", style = MaterialTheme.typography.bodyMedium)
                                }
                                out.changes.forEach {
                                    Text("\u2022 $it", style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
                                }
                                Text(
                                    "Log: " + plural(out.log.size, "day", "days") + " in the text",
                                    style = AppText.caption,
                                    color = colors.muted
                                )
                            }
                        }
                    }
                    item {
                        AppCard {
                            SectionHeader("Daily log")
                            LogModeRow(LogMode.KEEP, "Keep", "Leave the saved log untouched.", ui.mode, onMode)
                            LogModeRow(LogMode.MERGE_BY_DAY, "Merge by day", "Days in the text replace the same days; other days stay.", ui.mode, onMode)
                            LogModeRow(LogMode.REPLACE_ALL, "Replace all", "Delete the saved log and use only the text.", ui.mode, onMode)
                        }
                    }
                    item {
                        Button(
                            onClick = onApply,
                            enabled = ui.canApply,
                            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
                        ) { Text("Apply") }
                    }
                }

                item {
                    AppCard {
                        SectionHeader("Export")
                        OutlinedButton(
                            onClick = onExport,
                            enabled = !ui.busy,
                            modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
                        ) { Text("Export current plan text") }
                        val ex = ui.exported
                        if (ex != null) {
                            Text(
                                ex,
                                style = AppText.caption.copy(textDirection = TextDirection.Content),
                                color = colors.muted,
                                maxLines = 8,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
                                Button(
                                    onClick = onCopy,
                                    modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)
                                ) { Text("Copy") }
                                Button(
                                    onClick = onShare,
                                    modifier = Modifier.weight(1f).heightIn(min = AppDimens.MinTouch)
                                ) { Text("Share") }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(AppDimens.ScreenPadding)) }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun LogModeRow(
    mode: LogMode,
    label: String,
    description: String,
    selected: LogMode,
    onMode: (LogMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouch)
            .selectable(selected = selected == mode, onClick = { onMode(mode) }, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected == mode, onClick = null)
        Spacer(Modifier.width(AppDimens.Space))
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = AppText.caption, color = LocalAppColors.current.muted)
        }
    }
}

private fun previewUi(): ImportUi {
    val outcome = ParseOutcome(
        config = null,
        log = emptyList(),
        changes = listOf("Exam date: 9 Ordibehesht 1406 -> 12 Ordibehesht 1406", "6 mock days"),
        warnings = listOf(Msg(null, "Group A total 1228 differs from the sum of subject pages 1239")),
        errors = listOf(Msg(12, "Bad date '1405-13-40'"))
    )
    val text = "PLAN v1\n[SETTINGS]\nstart: 1405-13-40"
    return ImportUi(text = text, preview = ImportPreview(text, outcome, false), exported = "PLAN v1\n[SETTINGS]\nstart: 1405-09-09")
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ImportPreviewLight() {
    PreviewBox(ThemeMode.LIGHT) {
        Box(Modifier.height(880.dp)) {
            ImportContent(previewUi(), remember { SnackbarHostState() }, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ImportPreviewDark() {
    PreviewBox(ThemeMode.DARK) {
        Box(Modifier.height(880.dp)) {
            ImportContent(previewUi(), remember { SnackbarHostState() }, {}, {}, {}, {}, {}, {}, {}, {}, {})
        }
    }
}
