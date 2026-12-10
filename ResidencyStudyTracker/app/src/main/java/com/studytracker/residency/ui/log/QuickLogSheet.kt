package com.studytracker.residency.ui.log

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.DayLog
import com.studytracker.residency.domain.Jalali
import com.studytracker.residency.ui.appViewModel
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatusBanner
import com.studytracker.residency.ui.components.StatusKind
import com.studytracker.residency.ui.settings.JalaliDatePickerDialog
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.domain.DailyTask
import com.studytracker.residency.ui.theme.AppDimens
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickLogSheet(
    container: AppContainer,
    initialDate: LocalDate,
    initialSubject: String? = null,
    initialPages: Int? = null,
    onDismiss: () -> Unit
) {
    val vm = appViewModel(container) { QuickLogViewModel(it) }
    LaunchedEffect(initialDate, initialSubject, initialPages) {
        vm.reset(initialDate, initialSubject, initialPages)
    }
    val st by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(st.done) { if (st.done) onDismiss() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val colors = LocalAppColors.current
    val enabledDailyTasks = remember(container) { DailyGoalPreferencesStore.load(container.appContext).enabled }
    val showCompensationLog = DailyTask.ANKI in enabledDailyTasks
    val showRapidReviewLog = DailyTask.RAPID_REVIEW in enabledDailyTasks
    val showTestLog = DailyTask.TEST in enabledDailyTasks

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = AppDimens.ScreenPadding)
                    .padding(bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(AppDimens.Space * 1.5f)
            ) {
                DayPickerRow(
                    label = st.dayLabel,
                    dayNumber = st.dayNumber,
                    existing = st.existing,
                    onToday = vm::setToday,
                    onYesterday = vm::setYesterday,
                    onPick = { showPicker = true }
                )
                TabRow(selectedTabIndex = st.tab) {
                    Tab(selected = st.tab == 0, onClick = { vm.setTab(0) }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) {
                        Text("Log day")
                    }
                    Tab(selected = st.tab == 1, onClick = { vm.setTab(1) }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) {
                        Text("Paste report")
                    }
                }
                if (st.tab == 0) LogDayTab(st, vm, showCompensationLog, showRapidReviewLog, showTestLog) else ReportTab(st, vm)
                st.message?.let { Text(it, color = colors.bad, style = MaterialTheme.typography.bodyMedium) }
                if (st.tab == 0 && st.existing) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = !st.saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = AppDimens.MinTouch)
                    ) { Text("Delete this day", color = colors.bad) }
                }
            }
            val rep = st.report
            val reportCount = rep?.days?.size ?: 0
            val canSave = if (st.tab == 0) {
                !st.saving && st.loaded
            } else {
                !st.saving && rep != null && rep.question == null && reportCount > 0
            }
            Button(
                onClick = if (st.tab == 0) vm::save else vm::saveReport,
                enabled = canSave,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = AppDimens.ScreenPadding, bottom = 12.dp)
                    .widthIn(min = 148.dp)
                    .heightIn(min = AppDimens.MinTouch)
            ) {
                Text(
                    if (st.tab == 0) {
                        if (st.existing) "Save changes" else "Save"
                    } else {
                        if (reportCount == 1) "Save 1 day" else "Save $reportCount days"
                    }
                )
            }
        }
    }

    if (showPicker) {
        JalaliDatePickerDialog(
            initial = st.date,
            onDismiss = { showPicker = false },
            onConfirm = {
                showPicker = false
                vm.setDate(it)
            }
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this day?") },
            text = { Text("The log for ${st.dayLabel} will be removed. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        vm.delete()
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                ) { Text("Delete", color = colors.bad) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun DayPickerRow(
    label: String,
    dayNumber: Int?,
    existing: Boolean,
    onToday: () -> Unit,
    onYesterday: () -> Unit,
    onPick: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
        Text(
            if (dayNumber != null && dayNumber >= 1) "$label \u00B7 Day $dayNumber" else label,
            style = MaterialTheme.typography.titleLarge
        )
        if (existing) Text("Editing a saved day", style = AppText.caption, color = colors.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onToday, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Today") }
            OutlinedButton(onClick = onYesterday, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Yesterday") }
            OutlinedButton(onClick = onPick, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Pick day") }
        }
    }
}

@Composable
private fun LogDayTab(
    st: QuickLogState,
    vm: QuickLogViewModel,
    showCompensationLog: Boolean,
    showRapidReviewLog: Boolean,
    showTestLog: Boolean
) {
    val colors = LocalAppColors.current
    val errors = vm.validationErrors()
    fun err(key: String) = if (st.showErrors) errors[key] else null

    SectionHeader("Reading")
    Text(
        "Enter the final page number you reached; pages studied are calculated automatically.",
        style = AppText.caption, color = colors.muted
    )
    if (st.catalog.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)
        ) {
            st.catalog.forEach { name ->
                AssistChip(
                    onClick = { vm.addSubject(name) },
                    label = { Text(name) },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouch)
                )
            }
        }
    }
    st.entries.forEach { e ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space), verticalAlignment = Alignment.Top) {
            Field(
                value = e.subject, onChange = { vm.setEntrySubject(e.id, it) }, label = "Book",
                modifier = Modifier.weight(1.6f), error = err("s${e.id}")
            )
            Field(
                value = e.lastPage, onChange = { vm.setEntryLastPage(e.id, it) }, label = "Last page",
                modifier = Modifier.weight(1f), error = err("p${e.id}"), number = true
            )
        }
        TextButton(onClick = { vm.removeEntry(e.id) }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) {
            Text("Remove ${e.subject.ifBlank { "this row" }}")
        }
    }
    OutlinedButton(onClick = vm::addEntry, modifier = Modifier.heightIn(min = AppDimens.MinTouch)) { Text("Add other subject") }

    if (showCompensationLog) {
        SectionHeader("Anki compensation")
        Text(
            "Log the number of cards completed toward today's compensation target. This is tracked separately from book-linked Anki progress.",
            style = AppText.caption, color = colors.muted
        )
        Field(
            value = st.anki,
            onChange = vm::setAnki,
            label = "Compensation cards completed",
            modifier = Modifier.fillMaxWidth(),
            error = err("anki"),
            number = true
        )
    }

    if (showRapidReviewLog || showTestLog) {
        SectionHeader("Parallel daily tasks")
        if (showRapidReviewLog) {
            FilterChip(
                selected = st.rapidReviewDone,
                onClick = { vm.setRapidReviewDone(!st.rapidReviewDone) },
                label = { Text(if (st.rapidReviewDone) "Rapid Review · Done" else "Rapid Review · Not yet") },
                modifier = Modifier.heightIn(min = AppDimens.MinTouch)
            )
        }
        if (showTestLog) {
            FilterChip(
                selected = st.testDone,
                onClick = { vm.setTestDone(!st.testDone) },
                label = { Text(if (st.testDone) "Tests · Done" else "Tests · Not yet") },
                modifier = Modifier.heightIn(min = AppDimens.MinTouch)
            )
        }
    }

    SectionHeader("Sheet pass")
    Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.Space)) {
        FilterChip(
            selected = st.sheet.equals("yes", true), onClick = { vm.setSheet(if (st.sheet.equals("yes", true)) "" else "yes") },
            label = { Text("Yes") }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)
        )
        FilterChip(
            selected = st.sheet.equals("no", true), onClick = { vm.setSheet(if (st.sheet.equals("no", true)) "" else "no") },
            label = { Text("No") }, modifier = Modifier.heightIn(min = AppDimens.MinTouch)
        )
    }
    Field(value = st.sheet, onChange = vm::setSheet, label = "Sheet note (optional)", modifier = Modifier.fillMaxWidth())

    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouch)
            .toggleable(value = st.mock, onValueChange = vm::setMock, role = Role.Switch),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Mock exam", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = st.mock, onCheckedChange = null)
    }
    if (st.mock) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimens.Space), verticalAlignment = Alignment.Top) {
            Field(
                value = st.mockN, onChange = vm::setMockN, label = "Mock number",
                modifier = Modifier.weight(1f), error = err("mockN"), number = true
            )
            Field(value = st.mockScore, onChange = vm::setMockScore, label = "Score (optional)", modifier = Modifier.weight(1f))
        }
    }
    Field(value = st.note, onChange = vm::setNote, label = "Note", modifier = Modifier.fillMaxWidth(), singleLine = false)
    if (!st.loaded) Text("Loading...", style = AppText.caption, color = colors.muted)
}

@Composable
private fun ReportTab(st: QuickLogState, vm: QuickLogViewModel) {
    val colors = LocalAppColors.current
    val clipboard = LocalClipboardManager.current
    Text(
        "Paste one or more report lines, for example: Day 6 (14 Azar): Cardiology 120 | sheet: yes",
        style = AppText.caption, color = colors.muted
    )
    Field(
        value = st.reportText, onChange = vm::setReportText, label = "Report",
        modifier = Modifier.fillMaxWidth(), singleLine = false, minLines = 4
    )
    OutlinedButton(
        onClick = { clipboard.getText()?.text?.takeIf { it.isNotBlank() }?.let(vm::setReportText) },
        modifier = Modifier.heightIn(min = AppDimens.MinTouch)
    ) { Text("Paste") }
    val rep = st.report
    if (rep != null) {
        val q = rep.question
        if (q != null) {
            StatusBanner(summary = q, kind = StatusKind.Warning)
        } else {
            SectionHeader("Will be saved")
            rep.days.forEach {
                Text(describe(it), style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content))
            }
        }
        if (rep.warnings.isNotEmpty()) {
            StatusBanner(
                summary = "${rep.warnings.size} warning(s)",
                details = rep.warnings.map { if (it.line != null) "Line ${it.line}: ${it.text}" else it.text },
                kind = StatusKind.Warning
            )
        }
    }
}

private fun describe(d: DayLog): String {
    val parts = mutableListOf<String>()
    if (d.entries.isNotEmpty()) parts += d.entries.joinToString(", ") { "${it.subject} ${it.pages}" }
    d.sheet?.let { parts += "sheet $it" }
    d.mock?.let { parts += "mock ${it.n}" + (it.score?.let { s -> " ($s)" } ?: "") }
    if (d.note.isNotBlank()) parts += "note: ${d.note}"
    return "${Jalali.formatShort(d.date)}: ${parts.joinToString(" \u00B7 ")}"
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    error: String? = null,
    number: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.heightIn(min = AppDimens.MinTouch),
        label = { Text(label) },
        isError = error != null,
        supportingText = if (error != null) ({ Text(error) }) else null,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default
    )
}
