package com.mcqbooks.study.ui.plan

import com.mcqbooks.study.ui.common.McqTopBar
import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.SectionCard
import com.mcqbooks.study.ui.common.SectionHeader
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.PlanMetaEntity
import com.mcqbooks.study.data.plan.*
import com.mcqbooks.study.ui.theme.Dimens
import kotlinx.coroutines.launch

const val CALENDAR_KEY = "calendar"

@Composable
fun ExamCalendarScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as McqApp
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Entry>?>(null) }
    var editing by remember { mutableStateOf<Entry?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { list = decodeCalendar(app.database.planDao().get(CALENDAR_KEY)) }
    val entries = list ?: return
    val today = studyDay(System.currentTimeMillis())
    fun save(value: List<Entry>) {
        list = sortEntries(value)
        scope.launch { app.database.planDao().put(PlanMetaEntity(CALENDAR_KEY, encodeCalendar(sortEntries(value)))) }
    }

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        McqTopBar(
            navigationIcon = { McqTextButton(onClick = onBack) { Text(stringResource(R.string.common_back)) } },
            title = { Text(stringResource(R.string.calendar_title)) },
            actions = { McqTextButton(onClick = { adding = true }) { Text(stringResource(R.string.common_add)) } },
        )
        LazyColumn(contentPadding = PaddingValues(Dimens.md), verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
            items(entries) { e ->
                Row(Modifier.fillMaxWidth().clickable { editing = e }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            e.name,
                            style = if (e.kind == EntryKind.EXAM) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                        )
                        val left = e.start - today
                        val whenText = when {
                            e.kind == EntryKind.ROUND -> "${jalaliText(e.start)} تا ${jalaliText(e.end)}"
                            e.done -> stringResource(R.string.calendar_done, jalaliText(e.start))
                            left < 0 -> stringResource(R.string.calendar_not_done, jalaliText(e.start))
                            else -> stringResource(R.string.calendar_in_days, jalaliText(e.start), left)
                        }
                        Text(whenText, style = MaterialTheme.typography.bodySmall)
                    }
                    if (e.kind == EntryKind.EXAM) Checkbox(e.done, { done -> save(entries.map { if (it === e) e.copy(done = done) else it }) })
                }
            }
        }
    }
    val old = editing
    if (old != null || adding) {
        fun close() { editing = null; adding = false }
        EditEntry(
            old ?: Entry(EntryKind.EXAM, "", today),
            onDismiss = ::close,
            onDelete = old?.takeIf { it.kind == EntryKind.EXAM }?.let { { save(entries.filter { e -> e !== it }); close() } },
            onSave = { new -> save(if (old == null) entries + new else entries.map { if (it === old) new else it }); close() },
        )
    }
}

@Composable
private fun EditEntry(entry: Entry, onDismiss: () -> Unit, onDelete: (() -> Unit)?, onSave: (Entry) -> Unit) {
    var name by remember { mutableStateOf(entry.name) }
    var start by remember { mutableStateOf(numbers(entry.start)) }
    var end by remember { mutableStateOf(numbers(entry.end)) }
    val from = parse(start)
    val to = if (entry.kind == EntryKind.ROUND) parse(end) else from
    McqDialog(
        onDismissRequest = onDismiss,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.sm)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.calendar_name)) })
                OutlinedTextField(start, { start = it }, label = { Text(stringResource(R.string.calendar_date)) }, singleLine = true)
                if (entry.kind == EntryKind.ROUND) OutlinedTextField(end, { end = it }, label = { Text(stringResource(R.string.calendar_last_day)) }, singleLine = true)
                if (onDelete != null) McqTextButton(onClick = onDelete) { Text(stringResource(R.string.calendar_delete)) }
            }
        },
        confirmButton = {
            McqTextButton(
                onClick = { onSave(entry.copy(name = name.trim(), start = from!!, end = to!!)) },
                enabled = name.isNotBlank() && from != null && to != null && to >= from,
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { McqTextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } },
    )
}

private fun numbers(day: Long) = jalaliOf(day).let { (y, m, d) -> "$y/$m/$d" }

/** Accepts Persian or Latin digits. */
private fun parse(text: String): Long? {
    val parts = text.map { if (it.isDigit()) Character.digit(it, 10).toString() else "/" }
        .joinToString("").split("/").filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
    return if (parts.size == 3) jalaliDay(parts[0], parts[1], parts[2]) else null
}
