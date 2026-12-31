package com.mcqbooks.study.ui.exam

import androidx.compose.ui.res.stringResource
import com.mcqbooks.study.ui.common.TabHeader
import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import com.mcqbooks.study.ui.common.McqIcon
import com.mcqbooks.study.ui.common.IconLabel
import com.mcqbooks.study.ui.common.BackButton
import com.mcqbooks.study.R
import androidx.compose.foundation.layout.Row
import com.mcqbooks.study.ui.theme.status
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.exam.ExamStars
import com.mcqbooks.study.data.exam.ExamStatus
import com.mcqbooks.study.data.exam.isComprehensive
import com.mcqbooks.study.data.exam.statusOf
import com.mcqbooks.study.data.importer.libraryDir
import android.widget.Toast
import com.mcqbooks.study.data.exam.Exam
import com.mcqbooks.study.data.exam.ExamStore
import com.mcqbooks.study.data.exam.Q
import com.mcqbooks.study.data.exam.ResultFilter
import com.mcqbooks.study.data.exam.matches
import com.mcqbooks.study.ui.facts.containsPersianArabic
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.SystemClock
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.data.exam.secondsLeftAfter
import com.mcqbooks.study.ui.common.KeepScreenOn
import com.mcqbooks.study.ui.common.McqBottomSheet
import com.mcqbooks.study.ui.common.SoftProgress
import com.mcqbooks.study.ui.study.hasRightToLeftLetters
import com.mcqbooks.study.ui.study.isRightToLeftQuestion
import com.mcqbooks.study.ui.study.questionSp
import com.mcqbooks.study.ui.theme.Dimens

@Composable
fun ExamsScreen(onBack: () -> Unit, onRoot: (Boolean) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as McqApp
    val loaded by produceState<Result<ExamStore>?>(null) { value = withContext(Dispatchers.IO) { runCatching { app.exams } } }
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    var building by rememberSaveable { mutableStateOf(false) }
    val atRoot = openId == null && !building
    androidx.compose.runtime.LaunchedEffect(atRoot) { onRoot(atRoot) }
    // Kept here so the tab is still selected after opening an exam and coming back.
    var comprehensive by rememberSaveable { mutableStateOf(true) }
    var version by remember { mutableIntStateOf(0) }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding().padding(12.dp)) {
            val store = loaded?.getOrNull()
            val exam = openId?.let { store?.exam(it) }
            when {
                store == null -> Text(loaded?.exceptionOrNull()?.message ?: stringResource(R.string.v_loading))
                exam != null -> key(exam.id, version) {
                    BackHandler { openId = null }
                    if (exam.submittedAt == null) Take(store, exam, { openId = null }) { version++ }
                    else Results(store, exam, { openId = null }) { openId = it }
                }
                building -> {
                    BackHandler { building = false }
                    Build(store, { building = false }) { building = false; openId = it }
                }
                else -> Home(store, comprehensive, { comprehensive = it }, onBack, { building = true }) { openId = it }
            }
        }
    }
}

@Composable
private fun Confirm(text: String, onNo: () -> Unit, onYes: () -> Unit) = McqDialog(
    onDismissRequest = onNo, text = { Text(text) },
    confirmButton = { McqTextButton({ onYes(); onNo() }) { Text(stringResource(R.string.t_yes)) } },
    dismissButton = { McqTextButton(onNo) { Text(stringResource(R.string.t_cancel)) } },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Home(store: ExamStore, comprehensive: Boolean, onTab: (Boolean) -> Unit, onBack: () -> Unit, onBuild: () -> Unit, onOpen: (Long) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asExam by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Exam?>(null) }
    var quick by remember { mutableStateOf(false) }
    var clearing by remember { mutableStateOf(false) }
    var exams by remember { mutableStateOf(store.exams()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            busy = true
            message = withContext(Dispatchers.IO) {
                uris.joinToString("\n\n") { uri ->
                    runCatching {
                        val r = context.contentResolver.openInputStream(uri)!!.use { store.importZip(it, asExam) }
                        (listOf("${r.source}:") + r.perSubject.map { "${it.key}: ${it.value}" } + r.errors).joinToString("\n")
                    }.getOrElse { "${uri.lastPathSegment}: ${it.message}" }
                }
            }
            exams = store.exams()
            busy = false
        }
    }
    fun pick(exam: Boolean) { asExam = exam; picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TabHeader("Exams")
            // One main button: build when there is a bank, import when there is none.
            val hasBank = store.bankSize() > 0
            if (hasBank) McqButton(onBuild, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.t_build_a_new_exam)) }
            else McqButton({ pick(false) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.t_import_question_banks_zip)) }
            McqOutlinedButton({ quick = true }, Modifier.fillMaxWidth(), enabled = !busy) { IconLabel(R.drawable.ic_bolt, stringResource(R.string.v_quick_exam)) }
            if (hasBank) McqOutlinedButton({ pick(false) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.t_import_question_banks_zip)) }
            else McqOutlinedButton(onBuild, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.t_build_a_new_exam)) }
            McqOutlinedButton({ pick(true) }, Modifier.fillMaxWidth(), enabled = !busy) { Text(stringResource(R.string.t_import_ready_made_exams_zip)) }
            if (exams.isEmpty()) Text(stringResource(R.string.t_no_exams_yet_import_a), style = MaterialTheme.typography.bodyMedium)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (store.bankSize() > 0) McqTextButton({ clearing = true }, enabled = !busy) {
                Text(stringResource(R.string.v_clear_question_banks_questions, (store.bankSize()).toString()))
            }
            val bad = store.unanswerable()
            if (bad.isNotEmpty()) McqTextButton({ message = bad.joinToString("\n") { "${it.id} (${it.subject}) ${it.note}" } }) {
                Text(stringResource(R.string.v_questions_without_an_answer_excluded, (bad.size).toString()))
            }
        } }
        val (full, single) = exams.asReversed().partition { isComprehensive(it) { id -> store.question(id)?.subject } }
        val shown = if (comprehensive) full else single
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(comprehensive, { onTab(true) }, { Text("جامع (${full.size})") })
                FilterChip(!comprehensive, { onTab(false) }, { Text(stringResource(R.string.v_single_subject, (single.size).toString())) })
            }
            if (!comprehensive) {
                val free = store.available().groupingBy { it.subject }.eachCount().toSortedMap()
                if (free.isNotEmpty()) Text(stringResource(R.string.v_questions_not_in_any_exam) + free.entries.joinToString { "${it.key} ${it.value}" })
            }
        }
        ExamStatus.entries.forEach { status ->
            val group = shown.filter { statusOf(it) == status }
            item(key = status.name) { Text("${status.label}: ${group.size}", style = MaterialTheme.typography.titleMedium) }
            items(group, key = { it.id }) { e ->
                Card({ onOpen(e.id) }, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Imported exams keep their file name; the extension is only hidden here.
                        Text(e.name.replace(Regex("\\.(html?|json)$", RegexOption.IGNORE_CASE), ""), style = MaterialTheme.typography.titleMedium)
                        Text(
                            DateFormat.getDateInstance().format(Date(e.submittedAt ?: e.id)) + " · " +
                                stringResource(R.string.exam_card_questions, e.ids.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (e.submittedAt == null) {
                            SoftProgress(if (e.ids.isEmpty()) 0f else e.answers.size.toFloat() / e.ids.size)
                            Text(stringResource(R.string.v_answered_open, (e.answers.size).toString(), (e.ids.size).toString()))
                        } else {
                            Text("Score %.1f%%".format(Locale.US, store.score(e).percent), style = MaterialTheme.typography.titleMedium)
                        }
                        val subjects = e.ids.mapNotNull { store.question(it)?.subject }.groupingBy { it }.eachCount()
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            subjects.forEach { (subject, count) ->
                                Surface(shape = RoundedCornerShape(Dimens.cornerSm), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                                    Text("$subject  $count", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        Row {
                            McqTextButton({ deleting = e }) { Text(stringResource(R.string.t_delete)) }
                            if (e.readyMade && e.submittedAt != null) McqTextButton({ store.retake(e, false)?.let { onOpen(it.id) } }) { Text(stringResource(R.string.t_take_again)) }
                        }
                    }
                }
            }
        }
    }
    if (quick) Quick(store, { quick = false; exams = store.exams() }, onOpen)
    if (clearing) Confirm(
        "Remove all imported question banks? Exams you built but did not start are deleted too. " +
            "Started and finished exams and ready-made exams stay. " +
            "Questions you already did stay marked as done. This cannot be undone.",
        { clearing = false },
    ) { store.clearBanks(); exams = store.exams() }
    deleting?.let { e ->
        Confirm("Delete \"${e.name}\"?", { deleting = null }) { store.delete(e.id); exams = store.exams() }
    }
    message?.let { text ->
        McqDialog(onDismissRequest = { message = null }, confirmButton = { McqTextButton({ message = null }) { Text(stringResource(R.string.t_ok)) } },
            text = { Text(text, Modifier.verticalScroll(rememberScrollState())) })
    }
}

@Composable
private fun NumberField(value: String, label: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, { onChange(it.filter(Char::isDigit).take(4)) }, label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
)

@Composable
private fun Build(store: ExamStore, onBack: () -> Unit, onCreated: (Long) -> Unit) {
    var free by remember { mutableStateOf(store.available()) }
    val counts = remember { mutableStateMapOf<String, String>() }
    val topics = remember { mutableStateMapOf<String, String>() }
    var name by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var resetting by remember { mutableStateOf<String?>(null) }
    var everySubject by remember { mutableStateOf(false) }
    var quick by remember { mutableStateOf(false) }
    fun timer() = minutes.toIntOrNull()?.takeIf { it > 0 }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            BackButton("Exams", onBack)
            OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.t_exam_name_optional)) }, modifier = Modifier.fillMaxWidth())
            NumberField(minutes, "Timer in minutes (optional)") { minutes = it }
            SectionTitle("Quick exam")
            McqOutlinedButton({ quick = true }, Modifier.fillMaxWidth()) { IconLabel(R.drawable.ic_bolt, stringResource(R.string.v_quick_exam)) }
            SectionTitle("One subject")
        }
        items(store.subjects(), key = { it }) { subject ->
            var menu by remember { mutableStateOf(false) }
            val mine = free.filter { it.subject == subject }
            val topic = topics[subject]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(stringResource(R.string.v_unused, (subject).toString(), (mine.count { topic == null || it.topic == topic }).toString()), style = MaterialTheme.typography.titleMedium)
                    Row {
                        Box {
                            McqTextButton({ menu = true }) { Text(topic ?: stringResource(R.string.v_all_topics)) }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text(stringResource(R.string.t_all_topics)) }, { topics.remove(subject); menu = false })
                                mine.groupingBy { it.topic }.eachCount().toSortedMap().forEach { (t, n) ->
                                    DropdownMenuItem({ Text("$t ($n)") }, { topics[subject] = t; menu = false })
                                }
                            }
                        }
                        McqTextButton({ resetting = subject }) { Text(stringResource(R.string.t_reset_used)) }
                    }
                    NumberField(counts[subject].orEmpty(), "How many") { counts[subject] = it }
                    val all = mine.count { topic == null || it.topic == topic }
                    McqOutlinedButton({ store.single(subject, topic = topic, minutes = timer()).firstOrNull()?.let { onCreated(it.id) } }, Modifier.fillMaxWidth(), enabled = all > 0) {
                        IconLabel(R.drawable.ic_bolt, stringResource(R.string.v_all_as_one_exam, (all).toString()))
                    }
                }
            }
        }
        item {
            SectionTitle("All subjects")
            Text(stringResource(R.string.t_create_exam_uses_the_how), style = MaterialTheme.typography.bodyMedium)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            McqButton({
                runCatching {
                    store.build(name.ifBlank { "Exam ${store.exams().size + 1}" },
                        counts.mapValues { topics[it.key] to (it.value.toIntOrNull() ?: 0) }, minutes.toIntOrNull()?.takeIf { it > 0 })
                }.onSuccess { onCreated(it.id) }.onFailure { error = it.message }
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.t_create_exam)) }
            McqOutlinedButton({ everySubject = true }, Modifier.fillMaxWidth(), enabled = free.isNotEmpty()) {
                IconLabel(R.drawable.ic_bolt, stringResource(R.string.v_one_exam_for_every_subject))
            }
        }
    }
    if (quick) Quick(store, { quick = false; free = store.available() }, onCreated)
    if (everySubject) Confirm(
        "Create a single-subject exam from all unused questions of each subject? They stay reserved until you submit or delete those exams.",
        { everySubject = false },
    ) { store.subjects().forEach { store.single(it, minutes = timer()) }; onBack() }
    resetting?.let { s ->
        Confirm("Make all used $s questions available again?", { resetting = null }) { store.reset(s); free = store.available() }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, Modifier.padding(top = 12.dp, bottom = 4.dp), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Take(store: ExamStore, start: Exam, onBack: () -> Unit, onSubmitted: () -> Unit) {
    var exam by remember { mutableStateOf(start) }
    // The time left comes from the phone's clock, so it stays right while the phone is locked.
    val base = remember { start.secondsLeft }
    val openedAt = remember { SystemClock.elapsedRealtime() }
    fun timeNow() = secondsLeftAfter(base, SystemClock.elapsedRealtime() - openedAt)
    var left by remember { mutableStateOf(base) }
    var jump by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun change(e: Exam) { exam = e.copy(secondsLeft = timeNow()); store.update(exam) }
    fun submit() { store.submit(exam.id); onSubmitted() }
    KeepScreenOn()
    LaunchedEffect(Unit) {
        if (base == null) return@LaunchedEffect
        var saved: Int = base
        while (true) {
            val now = timeNow()!!
            left = now
            if (now == 0) break
            if (saved - now >= 10) { saved = now; change(exam) }
            delay(250)
        }
        submit()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { change(exam) }
    DisposableEffect(Unit) { onDispose { store.update(exam.copy(secondsLeft = timeNow())) } }
    val i = exam.index.coerceIn(0, exam.ids.lastIndex)
    val id = exam.ids[i]
    val q = store.question(id)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            BackButton("Pause and exit", onBack)
            left?.let { s -> Text("%d:%02d".format(Locale.US, s / 60, s % 60), style = MaterialTheme.typography.titleLarge) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            McqTextButton({ jump = true }) { IconLabel(R.drawable.ic_arrow_drop_down, stringResource(R.string.v_of, (i + 1).toString(), (exam.ids.size).toString()), end = true) }
            q?.let { key(id) { Star(store, it) } }
        }
        SoftProgress((i + 1f) / exam.ids.size)
        key(id) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (q != null) {
                    val look = lookOf(q)
                    QuestionCard(store, q, "Question ${i + 1}", look)
                    q.options.forEach { (k, text) ->
                        val chosen = exam.answers[id] == k
                        OptionRow(
                            k, text, look, if (chosen) OptionState.CHOSEN else OptionState.PLAIN,
                            onClick = { change(exam.copy(answers = if (chosen) exam.answers - id else exam.answers + (id to k))) },
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            McqTextButton({ change(exam.copy(index = i - 1)) }, enabled = i > 0) { Text(stringResource(R.string.t_previous)) }
            McqTextButton({ change(exam.copy(flags = if (id in exam.flags) exam.flags - id else exam.flags + id)) }) {
                IconLabel(if (id in exam.flags) R.drawable.ic_flag_fill else R.drawable.ic_flag, if (id in exam.flags) stringResource(R.string.v_flagged) else stringResource(R.string.v_flag))
            }
            if (i < exam.ids.lastIndex) McqButton({ change(exam.copy(index = i + 1)) }) { Text(stringResource(R.string.t_next)) }
            else McqButton({ confirm = true }) { Text(stringResource(R.string.t_submit)) }
        }
    }
    if (jump) QuestionGrid(exam, i, { jump = false }, { change(exam.copy(index = it)); jump = false }) { jump = false; confirm = true }
    val blank = exam.ids.count { it !in exam.answers }
    val flagged = exam.ids.count { it in exam.flags }
    if (confirm) Confirm("Submit the exam?\n\nBlank: $blank\nFlagged: $flagged", { confirm = false }) { submit() }
}

/** All question numbers: filled = answered, outline = blank, flag = flagged, thick edge = current. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuestionGrid(exam: Exam, current: Int, onClose: () -> Unit, onPick: (Int) -> Unit, onSubmit: () -> Unit) {
    val answered = exam.ids.count { it in exam.answers }
    McqBottomSheet(onClose, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.v_filled_answered_outline_blank, (answered).toString(), (exam.ids.size - answered).toString()), style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                McqIcon(R.drawable.ic_flag_fill, null)
                Text(stringResource(R.string.v_flagged_2, (exam.ids.count { it in exam.flags }).toString()), style = MaterialTheme.typography.bodyMedium)
            }
            LazyVerticalGrid(
                GridCells.Adaptive(56.dp), Modifier.weight(1f, fill = false),
                state = rememberLazyGridState(current),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(exam.ids.size) { n ->
                    val x = exam.ids[n]
                    val done = x in exam.answers
                    val flag = x in exam.flags
                    val spoken = stringResource(if (done) R.string.x_q_answered else R.string.x_q_blank, n + 1) +
                        if (flag) stringResource(R.string.x_flagged_suffix) else ""
                    Surface(
                        onClick = { onPick(n) },
                        modifier = Modifier.height(52.dp).semantics {
                            contentDescription = spoken
                        },
                        shape = RoundedCornerShape(Dimens.cornerSm),
                        color = if (done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        contentColor = if (done) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        border = if (n == current) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                            else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("${n + 1}", maxLines = 1)
                            if (flag) McqIcon(R.drawable.ic_flag_fill, null, Modifier.size(14.dp))
                        }
                    }
                }
            }
            McqButton(onSubmit, Modifier.fillMaxWidth().padding(bottom = 12.dp)) { Text(stringResource(R.string.t_submit_exam)) }
        }
    }
}

@Composable
private fun Results(store: ExamStore, exam: Exam, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val total = store.score(exam)
    var filter by rememberSaveable { mutableStateOf(ResultFilter.ALL) }
    val questions = exam.ids.mapNotNull { store.question(it) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            BackButton("Exams", onBack)
            Text("%.1f%%".format(Locale.US, total.percent), Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.displayLarge, textAlign = TextAlign.Center)
            Text(stringResource(R.string.v_right_wrong_blank, (total.correct).toString(), (total.wrong).toString(), (total.blank).toString()), Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        items(questions.map { it.subject }.distinct(), key = { "subject-$it" }) { s ->
            val x = store.score(exam, s)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("$s: %.1f%%".format(Locale.US, x.percent), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.v_right_wrong_blank, (x.correct).toString(), (x.wrong).toString(), (x.blank).toString()))
                }
            }
        }
        item {
            if (total.wrong > 0) McqButton({ store.retake(exam, true)?.let { onOpen(it.id) } }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.t_retake_my_wrong_answers)) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ResultFilter.entries.forEach { f ->
                    val count = questions.count { matches(f, exam.answers[it.id], it.correct) }
                    FilterChip(filter == f, { filter = f }, { Text("${f.label} ($count)") })
                }
            }
        }
        items(questions.filter { matches(filter, exam.answers[it.id], it.correct) }, key = { it.id }) { q -> Review(store, q, exam.answers[q.id]) }
    }
}

@Composable
private fun Review(store: ExamStore, q: Q, mine: Int?) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val look = lookOf(q)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("${q.id} · ${q.subject}" + if (mine == null) stringResource(R.string.v_blank) else "", Modifier.weight(1f))
        Star(store, q)
    }
    QuestionCard(store, q, "Question ${q.number}", look)
    q.options.forEach { (k, text) ->
        val state = when { k == q.correct -> OptionState.RIGHT; k == mine -> OptionState.WRONG; else -> OptionState.PLAIN }
        OptionRow(k, text, look, state, note = if (k == mine) "Your answer" else null)
    }
    if (q.explanation.isNotBlank()) Rich(q.explanation, base = look.style)
    Images(store, q.explanationImages)
    HorizontalDivider()
}

/** Text size from Settings and one side for the whole question, as on the study screen. */
private data class Look(val style: TextStyle, val rtl: Boolean)

@Composable
private fun lookOf(q: Q): Look {
    val app = LocalContext.current.applicationContext as McqApp
    val size by app.settings.questionTextSize.collectAsStateWithLifecycle()
    val sp = size.questionSp()
    val line = if (sp <= 16f) 28 else if (sp <= 19f) 34 else 40
    val rtl = remember(q) { isRightToLeftQuestion(listOf(q.stem) + q.options.map { it.second }) }
    return Look(MaterialTheme.typography.bodyLarge.copy(fontSize = sp.sp, lineHeight = line.sp), rtl)
}

@Composable
private fun QuestionCard(store: ExamStore, q: Q, title: String, look: Look) = Surface(
    modifier = Modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.surface,
    shape = RoundedCornerShape(Dimens.corner),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Rich(q.stem, base = look.style, side = look.rtl)
        Images(store, q.stemImages)
    }
}

private enum class OptionState { PLAIN, CHOSEN, RIGHT, WRONG }

@Composable
private fun OptionRow(number: Int, text: String, look: Look, state: OptionState, note: String? = null, onClick: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val status = MaterialTheme.status
    val background = when (state) {
        OptionState.PLAIN -> colors.surface
        OptionState.CHOSEN -> colors.secondaryContainer
        OptionState.RIGHT -> status.successContainer
        OptionState.WRONG -> colors.errorContainer
    }
    val foreground = when (state) {
        OptionState.PLAIN -> colors.onSurface
        OptionState.CHOSEN -> colors.onSecondaryContainer
        OptionState.RIGHT -> status.onSuccessContainer
        OptionState.WRONG -> colors.onErrorContainer
    }
    val edge = when (state) {
        OptionState.PLAIN -> colors.outlineVariant
        OptionState.CHOSEN -> colors.primary
        OptionState.RIGHT -> status.success
        OptionState.WRONG -> colors.error
    }
    val chosenText = stringResource(R.string.x_chosen)
    Surface(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics { if (state == OptionState.CHOSEN) contentDescription = chosenText },
        color = background,
        contentColor = foreground,
        shape = RoundedCornerShape(Dimens.cornerSm),
        border = BorderStroke(if (state == OptionState.CHOSEN) 2.dp else 1.dp, edge),
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides if (look.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("$number", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Rich(text, Modifier.weight(1f), base = look.style, side = look.rtl)
                    val icon = when (state) {
                        OptionState.PLAIN -> null
                        OptionState.CHOSEN -> R.drawable.ic_circle_fill
                        OptionState.RIGHT -> R.drawable.ic_check
                        OptionState.WRONG -> R.drawable.ic_close
                    }
                    if (icon != null) McqIcon(icon, when (state) { OptionState.RIGHT -> "Right"; OptionState.WRONG -> "Wrong"; else -> null })
                }
                note?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            }
        }
    }
}

/** Markdown-light text: tables, headings and bold. [side] sets right-to-left for a whole question. */
@Composable
private fun Rich(text: String, modifier: Modifier = Modifier, base: TextStyle = MaterialTheme.typography.bodyLarge, side: Boolean? = null) {
    val rtl = side ?: containsPersianArabic(text)
    // A line with no Persian inside a Persian question reads left to right but stays on the right.
    fun styleOf(line: String) = base.copy(
        textDirection = if (rtl && hasRightToLeftLetters(line)) TextDirection.Rtl else if (rtl) TextDirection.Ltr else TextDirection.Content,
        textAlign = if (rtl) TextAlign.Right else TextAlign.Left,
    )
    fun bold(line: String) = buildAnnotatedString {
        line.split("**").forEachIndexed { n, part ->
            if (n % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
        }
    }
    val blocks = mutableListOf<MutableList<String>>()
    text.lines().forEach { line ->
        val table = line.trim().startsWith("|")
        if (table && blocks.lastOrNull()?.first()?.trim()?.startsWith("|") == true) blocks.last().add(line)
        else blocks.add(mutableListOf(line))
    }
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(modifier.fillMaxWidth()) {
            blocks.forEach { block ->
                if (!block.first().trim().startsWith("|")) {
                    val line = block.first()
                    val heading = line.startsWith("#")
                    Text(bold(line.trimStart('#', ' ')), Modifier.fillMaxWidth(),
                        style = if (heading) styleOf(line).copy(fontWeight = FontWeight.Bold) else styleOf(line))
                } else {
                    val rows = block.map { row -> row.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() } }
                        .filterNot { cells -> cells.all { it.matches(Regex(":?-+:?")) } }
                    val columns = rows.maxOfOrNull { it.size } ?: 0
                    val wide = columns > 3
                    Column(if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
                        rows.forEach { cells ->
                            Row(Modifier.height(IntrinsicSize.Min)) {
                                repeat(columns) { c ->
                                    val size = if (wide) Modifier.width(140.dp) else Modifier.weight(1f)
                                    Text(bold(cells.getOrElse(c) { "" }),
                                        size.fillMaxHeight().border(1.dp, MaterialTheme.colorScheme.outline).padding(6.dp), style = styleOf(cells.getOrElse(c) { "" }))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Images(store: ExamStore, paths: List<String>) {
    var zoomed by remember { mutableStateOf<String?>(null) }
    paths.forEach { AsyncImage(store.image(it), "Tap to zoom", Modifier.fillMaxWidth().clickable { zoomed = it }) }
    zoomed?.let { path ->
        Dialog({ zoomed = null }, DialogProperties(usePlatformDefaultWidth = false)) {
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Box(Modifier.fillMaxSize().background(Color.White).pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            }) {
                AsyncImage(store.image(path), null, Modifier.fillMaxSize().graphicsLayer(
                    scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y))
                McqTextButton({ zoomed = null }, Modifier.safeDrawingPadding()) { Text(stringResource(R.string.t_close)) }
            }
        }
    }
}

/** Star button: asks which book every time; tapping a starred book removes the star there. */
@Composable
private fun Star(store: ExamStore, q: Q) {
    val context = LocalContext.current
    val app = context.applicationContext as McqApp
    val stars = remember { ExamStars(app.database, libraryDir(app), store::image) }
    val scope = rememberCoroutineScope()
    var books by remember { mutableStateOf(emptyList<Pair<Long, String>>()) }
    var starred by remember { mutableStateOf(emptySet<Long>()) }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(q.id) { books = stars.books(); starred = stars.starredIn(q) }
    McqTextButton({ open = true }) { IconLabel(if (starred.isEmpty()) R.drawable.ic_star else R.drawable.ic_star_fill, if (starred.isEmpty()) stringResource(R.string.v_star) else stringResource(R.string.v_starred)) }
    if (open) McqDialog(
        onDismissRequest = { open = false },
        confirmButton = { McqTextButton({ open = false }) { Text(stringResource(R.string.t_cancel)) } },
        title = { Text(stringResource(R.string.t_star_in_which_book)) },
        text = {
            LazyColumn {
                if (books.isEmpty()) item { Text(stringResource(R.string.t_import_a_book_first)) }
                items(books, key = { it.first }) { (id, name) ->
                    McqTextButton({
                        open = false
                        scope.launch {
                            runCatching { stars.set(id, q, id !in starred); starred = stars.starredIn(q) }
                                .onFailure { Toast.makeText(context, it.message ?: "The question was not starred. Try again.", Toast.LENGTH_LONG).show() }
                        }
                    }, Modifier.fillMaxWidth()) { if (id in starred) IconLabel(R.drawable.ic_star_fill, stringResource(R.string.v_tap_to_remove, (name).toString())) else Text(name) }
                }
            }
        },
    )
}

/** One-tap exams. A single new exam opens at once; several are just added to the list. */
@Composable
private fun Quick(store: ExamStore, onClose: () -> Unit, onOpen: (Long) -> Unit) {
    var part by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val left = remember { store.available().groupingBy { it.subject }.eachCount().toSortedMap() }
    val missed = remember { store.missed().size }
    fun done(made: List<Exam>) {
        onClose()
        made.singleOrNull()?.let { onOpen(it.id) }
    }
    McqDialog(
        onDismissRequest = onClose,
        confirmButton = { McqTextButton(onClose) { Text(stringResource(R.string.t_cancel)) } },
        title = { Text(stringResource(R.string.t_quick_exam)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.t_mixed_all_subjects))
                Row {
                    listOf(20, 50, 100).forEach { n ->
                        McqTextButton({
                            runCatching { store.mix(n) }.onSuccess { done(listOf(it)) }.onFailure { error = it.message }
                        }) { Text("$n") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                McqTextButton({ done(listOfNotNull(store.reviewMissed())) }, enabled = missed > 0) { Text(stringResource(R.string.v_review_my_mistakes, (missed).toString())) }
                HorizontalDivider()
                Text(stringResource(R.string.t_one_subject_all_its_unused))
                NumberField(part, "Split into parts of (optional)") { part = it }
                left.forEach { (subject, n) ->
                    McqTextButton({ done(store.single(subject, part.toIntOrNull())) }) { Text("$subject ($n)") }
                }
                if (left.size > 1) McqOutlinedButton({
                    val made = left.keys.flatMap { store.single(it, part.toIntOrNull()) }
                    done(made)
                }) { Text(stringResource(R.string.t_create_one_for_every_subject)) }
                if (left.isEmpty()) Text(stringResource(R.string.t_no_unused_questions_left))
            }
        },
    )
}
