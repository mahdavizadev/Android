package com.mcqbooks.study.ui.plan

import androidx.compose.material3.IconButton
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.ToggleRow
import com.mcqbooks.study.ui.common.McqTopBar
import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.R
import com.mcqbooks.study.ui.common.SectionCard
import com.mcqbooks.study.ui.common.SectionHeader
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqFilledTonalButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.plan.MAX_REVIEW_PERCENT
import com.mcqbooks.study.data.plan.PlanBook
import com.mcqbooks.study.data.plan.PlanOrder
import com.mcqbooks.study.data.plan.PlanParity
import com.mcqbooks.study.data.plan.PlanRepository
import com.mcqbooks.study.data.plan.PlanSettings
import com.mcqbooks.study.data.plan.studyDay
import com.mcqbooks.study.ui.theme.Dimens
import java.time.LocalDate
import kotlinx.coroutines.launch

private const val DAY_MS = 86_400_000L

/** Saturday first. Numbers are 1 (Monday) to 7 (Sunday). */
private val WEEK = listOf(6 to "Sat", 7 to "Sun", 1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri")

@Composable
fun PlanSettingsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as McqApp
    val repository = remember { PlanRepository(app.database) }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf<PlanSettings?>(null) }
    var names by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var chapters by remember { mutableStateOf<Map<Long, List<Int>>>(emptyMap()) }
    var chaptersFor by remember { mutableStateOf<Long?>(null) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        names = app.database.bookDao().all().associate { it.id to it.name }
        chapters = app.database.planDao().liveQuestions().groupBy { it.bookId }
            .mapValues { (_, rows) -> rows.map { it.chapter }.filter { it != 999 }.distinct().sorted() }
        settings = repository.settings()
    }
    val s = settings ?: return
    fun set(value: PlanSettings) { settings = value }
    fun setBook(index: Int, book: PlanBook) = set(s.copy(books = s.books.toMutableList().also { it[index] = book }))
    fun move(index: Int, by: Int) = set(s.copy(books = s.books.toMutableList().also { it.add(index + by, it.removeAt(index)) }))

    Column(Modifier.fillMaxSize().navigationBarsPadding()) {
        McqTopBar(
            navigationIcon = { McqTextButton(onClick = onBack) { Text(stringResource(R.string.common_cancel)) } },
            title = { Text(stringResource(R.string.plan_settings_title)) },
            actions = {
                McqButton(
                    enabled = !saving,
                    onClick = {
                        saving = true
                        scope.launch {
                            repository.saveSettings(s)
                            onBack()
                        }
                    },
                ) { Text(stringResource(R.string.common_save)) }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(Dimens.md),
            verticalArrangement = Arrangement.spacedBy(Dimens.sm),
        ) {
            item {
                SectionCard(stringResource(R.string.plan_how_many)) {
                    Chips(listOf(stringResource(R.string.plan_per_day), stringResource(R.string.plan_finish_date)), if (s.finishDay == null) 0 else 1) {
                        set(s.copy(finishDay = if (it == 0) null else s.finishDay ?: (studyDay(System.currentTimeMillis()) + 90)))
                    }
                    if (s.finishDay == null) {
                        Stepper(stringResource(R.string.plan_questions_day), s.perDay, 10, 10..500) { set(s.copy(perDay = it)) }
                    } else {
                        DateRow(stringResource(R.string.plan_finish_on), s.finishDay, clearable = false) { set(s.copy(finishDay = it)) }
                    }
                }
            }
            item {
                SectionCard(stringResource(R.string.plan_review)) {
                    Stepper(stringResource(R.string.plan_review_percent, MAX_REVIEW_PERCENT), s.reviewPercent, 5, 0..MAX_REVIEW_PERCENT) {
                        set(s.copy(reviewPercent = it))
                    }
                    Text(stringResource(R.string.plan_parts), style = MaterialTheme.typography.bodySmall)
                    Stepper(stringResource(R.string.plan_mistakes), s.mistakeWeight, 3, 0..48) { set(s.copy(mistakeWeight = it)) }
                    Stepper(stringResource(R.string.plan_starred_review), s.starredWeight, 3, 0..48) { set(s.copy(starredWeight = it)) }
                    Stepper(stringResource(R.string.plan_old), s.oldWeight, 3, 0..48) { set(s.copy(oldWeight = it)) }
                }
            }
            item {
                SectionCard(stringResource(R.string.plan_new)) {
                    Chips(listOf(stringResource(R.string.plan_all), stringResource(R.string.plan_odd), stringResource(R.string.plan_even)), s.parity.ordinal) { set(s.copy(parity = PlanParity.entries[it])) }
                    ToggleRow(stringResource(R.string.plan_starred_only), s.starredNewOnly) { set(s.copy(starredNewOnly = it)) }
                    ToggleRow(stringResource(R.string.plan_finish_chapter), s.finishChapter) { set(s.copy(finishChapter = it)) }
                    Text(stringResource(R.string.plan_books_at_once))
                    Chips(listOf("1", "2", "3"), s.booksAtOnce - 1) { set(s.copy(booksAtOnce = it + 1)) }
                }
            }
            item {
                SectionCard(stringResource(R.string.plan_order)) {
                    Chips(listOf(stringResource(R.string.plan_mixed), stringResource(R.string.plan_review_first), stringResource(R.string.plan_new_first)), s.order.ordinal) { set(s.copy(order = PlanOrder.entries[it])) }
                }
            }
            item {
                SectionCard(stringResource(R.string.plan_days)) {
                    Text(stringResource(R.string.plan_rest))
                    DayChips(s.restDays) { set(s.copy(restDays = it)) }
                    Text(stringResource(R.string.plan_light))
                    DayChips(s.lightDays) { set(s.copy(lightDays = it)) }
                    DateRow(stringResource(R.string.plan_exam_date), s.examDay, clearable = true) { set(s.copy(examDay = it)) }
                }
            }
            item {
                SectionHeader(stringResource(R.string.plan_books))
            }
            itemsIndexed(s.books, key = { _, book -> book.bookId }) { index, book ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Dimens.sm)) {
                        ToggleRow(names[book.bookId].orEmpty(), book.on) { setBook(index, book.copy(on = it)) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { move(index, -1) }, enabled = index > 0) {
                                McqIcon(R.drawable.ic_move_up, stringResource(R.string.plan_move_up))
                            }
                            IconButton(onClick = { move(index, 1) }, enabled = index < s.books.lastIndex) {
                                McqIcon(R.drawable.ic_move_down, stringResource(R.string.plan_move_down))
                            }
                            IconButton(onClick = { move(index, -index) }, enabled = index > 0) {
                                McqIcon(R.drawable.ic_move_top, stringResource(R.string.plan_move_top))
                            }
                            McqTextButton(onClick = { chaptersFor = book.bookId }) {
                                Text(if (book.chapters.isEmpty()) stringResource(R.string.plan_all_chapters) else stringResource(R.string.plan_n_chapters, book.chapters.size))
                            }
                        }
                        if (s.booksAtOnce > 1) Stepper(stringResource(R.string.plan_share), book.share, 1, 1..9) { setBook(index, book.copy(share = it)) }
                    }
                }
            }
        }
    }

    chaptersFor?.let { id ->
        val index = s.books.indexOfFirst { it.bookId == id }
        val book = s.books.getOrNull(index) ?: return@let
        McqDialog(
            onDismissRequest = { chaptersFor = null },
            title = { Text(stringResource(R.string.plan_chapters_title)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.plan_chapters_note), style = MaterialTheme.typography.bodySmall)
                    chapters[id].orEmpty().forEach { chapter ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = chapter in book.chapters,
                                onCheckedChange = { on ->
                                    setBook(index, book.copy(chapters = if (on) book.chapters + chapter else book.chapters - chapter))
                                },
                            )
                            Text(stringResource(R.string.plan_chapter_n, chapter))
                        }
                    }
                }
            },
            confirmButton = { McqTextButton(onClick = { chaptersFor = null }) { Text(stringResource(R.string.common_ok)) } },
            dismissButton = { McqTextButton(onClick = { setBook(index, book.copy(chapters = emptySet())) }) { Text(stringResource(R.string.plan_all)) } },
        )
    }
}

@Composable
private fun Stepper(label: String, value: Int, step: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        McqFilledTonalButton(onClick = { onChange((value - step).coerceIn(range.first, range.last)) }) { Text("\u2212") }
        Text("$value", Modifier.padding(horizontal = Dimens.sm), style = MaterialTheme.typography.titleMedium)
        McqFilledTonalButton(onClick = { onChange((value + step).coerceIn(range.first, range.last)) }) { Text("+") }
    }
}

@Composable
private fun Chips(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        labels.forEachIndexed { index, label ->
            FilterChip(selected = index == selected, onClick = { onSelect(index) }, label = { Text(label) })
        }
    }
}

@Composable
private fun DayChips(days: Set<Int>, onChange: (Set<Int>) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Dimens.xs)) {
        WEEK.forEach { (day, label) ->
            FilterChip(
                selected = day in days,
                onClick = { onChange(if (day in days) days - day else days + day) },
                label = { Text(label) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(label: String, day: Long?, clearable: Boolean, onChange: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        McqFilledTonalButton(onClick = { open = true }) { Text(day?.let { LocalDate.ofEpochDay(it).toString() } ?: stringResource(R.string.plan_not_set)) }
        if (clearable && day != null) McqTextButton(onClick = { onChange(null) }) { Text(stringResource(R.string.plan_clear)) }
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day?.let { it * DAY_MS })
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                McqTextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(it / DAY_MS) }
                    open = false
                }) { Text(stringResource(R.string.common_ok)) }
            },
        ) { DatePicker(state = state) }
    }
}
