package com.mcqbooks.study.ui.exam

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
                store == null -> Text(loaded?.exceptionOrNull()?.message ?: "Loading…")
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
    confirmButton = { McqTextButton({ onYes(); onNo() }) { Text("Yes") } },
    dismissButton = { McqTextButton(onNo) { Text("Cancel") } },
)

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
        item {
            TabHeader("Exams")
            McqButton({ pick(false) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Import question banks (ZIP)") }
            McqOutlinedButton({ pick(true) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Import ready-made exams (ZIP)") }
            McqButton({ quick = true }, Modifier.fillMaxWidth(), enabled = !busy) { IconLabel(R.drawable.ic_bolt, "Quick exam") }
            McqButton(onBuild, Modifier.fillMaxWidth(), enabled = !busy) { Text("Build a new exam") }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (store.bankSize() > 0) McqTextButton({ clearing = true }, enabled = !busy) {
                Text("Clear question banks (${store.bankSize()} questions)")
            }
            val bad = store.unanswerable()
            if (bad.isNotEmpty()) McqTextButton({ message = bad.joinToString("\n") { "${it.id} (${it.subject}) ${it.note}" } }) {
                Text("${bad.size} questions without an answer (excluded)")
            }
        }
        val (full, single) = exams.asReversed().partition { isComprehensive(it) { id -> store.question(id)?.subject } }
        val shown = if (comprehensive) full else single
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(comprehensive, { onTab(true) }, { Text("جامع (${full.size})") })
                FilterChip(!comprehensive, { onTab(false) }, { Text("Single subject (${single.size})") })
            }
            if (!comprehensive) {
                val free = store.available().groupingBy { it.subject }.eachCount().toSortedMap()
                if (free.isNotEmpty()) Text("Questions not in any exam yet: " + free.entries.joinToString { "${it.key} ${it.value}" })
            }
        }
        ExamStatus.entries.forEach { status ->
            val group = shown.filter { statusOf(it) == status }
            item(key = status.name) { Text("${status.label}: ${group.size}", style = MaterialTheme.typography.titleLarge) }
            items(group, key = { it.id }) { e ->
                Card({ onOpen(e.id) }, Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(e.name, style = MaterialTheme.typography.titleMedium)
                        Text(DateFormat.getDateInstance().format(Date(e.submittedAt ?: e.id)) + " · " +
                            e.ids.mapNotNull { store.question(it)?.subject }.distinct().joinToString())
                        Text(if (e.submittedAt == null) "${e.answers.size}/${e.ids.size} answered · open"
                            else "Score %.1f%%".format(Locale.US, store.score(e).percent))
                        Row {
                            McqTextButton({ deleting = e }) { Text("Delete") }
                            if (e.readyMade && e.submittedAt != null) McqTextButton({ store.retake(e, false)?.let { onOpen(it.id) } }) { Text("Take again") }
                        }
                    }
                }
            }
        }
    }
    if (quick) Quick(store, { quick = false; exams = store.exams() }, onOpen)
    if (clearing) Confirm(
        "Remove all imported question banks? Exams you built but did not start are deleted too. " +
            "Started and finished exams and ready-made exams stay. This cannot be undone.",
        { clearing = false },
    ) { store.clearBanks(); exams = store.exams() }
    deleting?.let { e ->
        Confirm("Delete \"${e.name}\"?", { deleting = null }) { store.delete(e.id); exams = store.exams() }
    }
    message?.let { text ->
        McqDialog(onDismissRequest = { message = null }, confirmButton = { McqTextButton({ message = null }) { Text("OK") } },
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
    fun timer() = minutes.toIntOrNull()?.takeIf { it > 0 }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            BackButton("Exams", onBack)
            OutlinedTextField(name, { name = it }, label = { Text("Exam name (optional)") }, modifier = Modifier.fillMaxWidth())
            NumberField(minutes, "Timer in minutes (optional)") { minutes = it }
            McqOutlinedButton({ everySubject = true }, Modifier.fillMaxWidth(), enabled = free.isNotEmpty()) {
                IconLabel(R.drawable.ic_bolt, "One exam for every subject")
            }
        }
        items(store.subjects(), key = { it }) { subject ->
            var menu by remember { mutableStateOf(false) }
            val mine = free.filter { it.subject == subject }
            val topic = topics[subject]
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text("$subject: ${mine.count { topic == null || it.topic == topic }} unused", style = MaterialTheme.typography.titleMedium)
                    Row {
                        Box {
                            McqTextButton({ menu = true }) { Text(topic ?: "All topics") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("All topics") }, { topics.remove(subject); menu = false })
                                mine.groupingBy { it.topic }.eachCount().toSortedMap().forEach { (t, n) ->
                                    DropdownMenuItem({ Text("$t ($n)") }, { topics[subject] = t; menu = false })
                                }
                            }
                        }
                        McqTextButton({ resetting = subject }) { Text("Reset used") }
                    }
                    NumberField(counts[subject].orEmpty(), "How many") { counts[subject] = it }
                    val all = mine.count { topic == null || it.topic == topic }
                    McqButton({ store.single(subject, topic = topic, minutes = timer()).firstOrNull()?.let { onCreated(it.id) } }, Modifier.fillMaxWidth(), enabled = all > 0) {
                        IconLabel(R.drawable.ic_bolt, "All $all as one exam")
                    }
                }
            }
        }
        item {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            McqButton({
                runCatching {
                    store.build(name.ifBlank { "Exam ${store.exams().size + 1}" },
                        counts.mapValues { topics[it.key] to (it.value.toIntOrNull() ?: 0) }, minutes.toIntOrNull()?.takeIf { it > 0 })
                }.onSuccess { onCreated(it.id) }.onFailure { error = it.message }
            }, Modifier.fillMaxWidth()) { Text("Create exam") }
        }
    }
    if (everySubject) Confirm(
        "Create a single-subject exam from all unused questions of each subject? They stay reserved until you submit or delete those exams.",
        { everySubject = false },
    ) { store.subjects().forEach { store.single(it, minutes = timer()) }; onBack() }
    resetting?.let { s ->
        Confirm("Make all used $s questions available again?", { resetting = null }) { store.reset(s); free = store.available() }
    }
}

@Composable
private fun Take(store: ExamStore, start: Exam, onBack: () -> Unit, onSubmitted: () -> Unit) {
    var exam by remember { mutableStateOf(start) }
    var left by remember { mutableStateOf(start.secondsLeft) }
    var jump by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    fun change(e: Exam) { exam = e.copy(secondsLeft = left); store.update(exam) }
    fun submit() { store.submit(exam.id); onSubmitted() }
    LaunchedEffect(Unit) {
        while ((left ?: 0) > 0) {
            delay(1000)
            left = left!! - 1
            if (left!! % 10 == 0) change(exam)
        }
        if (left == 0) submit()
    }
    DisposableEffect(Unit) { onDispose { store.update(exam.copy(secondsLeft = left)) } }
    val i = exam.index.coerceIn(0, exam.ids.lastIndex)
    val id = exam.ids[i]
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BackButton("Exit", onBack)
            left?.let { s -> Text("%d:%02d".format(Locale.US, s / 60, s % 60), Modifier.padding(top = 12.dp)) }
            store.question(id)?.let { key(id) { Star(store, it) } }
            McqTextButton({ jump = true }) { IconLabel(R.drawable.ic_arrow_drop_down, "${i + 1}/${exam.ids.size}", end = true) }
        }
        key(id) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val q = store.question(id)
                if (q != null) {
                    Rich(q.stem)
                    Images(store, q.stemImages)
                    q.options.forEach { (k, text) ->
                        val chosen = exam.answers[id] == k
                        Card(
                            { change(exam.copy(answers = if (chosen) exam.answers - id else exam.answers + (id to k))) },
                            Modifier.fillMaxWidth(),
                            border = if (chosen) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                        ) { Rich("$k) $text", Modifier.padding(12.dp)) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            McqTextButton({ change(exam.copy(index = i - 1)) }, enabled = i > 0) { Text("Previous") }
            McqTextButton({ change(exam.copy(flags = if (id in exam.flags) exam.flags - id else exam.flags + id)) }) {
                IconLabel(if (id in exam.flags) R.drawable.ic_flag_fill else R.drawable.ic_flag, if (id in exam.flags) "Flagged" else "Flag")
            }
            if (i < exam.ids.lastIndex) McqTextButton({ change(exam.copy(index = i + 1)) }) { Text("Next") }
            else McqButton({ confirm = true }) { Text("Submit") }
        }
    }
    if (jump) McqDialog(
        onDismissRequest = { jump = false },
        confirmButton = { McqTextButton({ jump = false; confirm = true }) { Text("Submit exam") } },
        text = {
            LazyColumn {
                items(exam.ids.indices.toList()) { n ->
                    val x = exam.ids[n]
                    McqTextButton({ change(exam.copy(index = n)); jump = false }, Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            McqIcon(if (x in exam.answers) R.drawable.ic_circle_fill else R.drawable.ic_radio_button_unchecked, null)
                            Text("  ${n + 1}  ${if (x in exam.answers) "answered" else "blank"}  ")
                            if (x in exam.flags) McqIcon(R.drawable.ic_flag_fill, "Flagged")
                        }
                    }
                }
            }
        },
    )
    if (confirm) Confirm("Submit? ${exam.ids.size - exam.answers.size} questions are blank.", { confirm = false }) { submit() }
}

@Composable
private fun Results(store: ExamStore, exam: Exam, onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val total = store.score(exam)
    var filter by rememberSaveable { mutableStateOf(ResultFilter.ALL) }
    val questions = exam.ids.mapNotNull { store.question(it) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            BackButton("Exams", onBack)
            Text("%.1f%%".format(Locale.US, total.percent), style = MaterialTheme.typography.displaySmall)
            Text("Correct ${total.correct} · Wrong ${total.wrong} · Blank ${total.blank}")
            exam.ids.mapNotNull { store.question(it)?.subject }.distinct().forEach { s ->
                val x = store.score(exam, s)
                Text("$s: %.1f%% (${x.correct} / ${x.wrong} / ${x.blank})".format(Locale.US, x.percent))
            }
            if (total.wrong > 0) McqButton({ store.retake(exam, true)?.let { onOpen(it.id) } }) { Text("Retake my wrong answers") }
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
private fun Review(store: ExamStore, q: Q, mine: Int?) = Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${q.id} · ${q.subject}" + if (mine == null) " · blank" else "", Modifier.padding(top = 12.dp))
            Star(store, q)
        }
        Rich(q.stem)
        Images(store, q.stemImages)
        q.options.forEach { (k, text) ->
            val mark = when { k == q.correct -> R.drawable.ic_check; k == mine -> R.drawable.ic_close; else -> null }
            val tint = when { k == q.correct -> MaterialTheme.status.successContainer; k == mine -> MaterialTheme.status.dangerContainer; else -> Color.Transparent }
            Row(Modifier.background(tint).padding(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                if (mark != null) McqIcon(mark, if (k == q.correct) "Correct answer" else "Wrong answer")
                Rich("$k) $text", Modifier.weight(1f).padding(horizontal = 4.dp))
                if (k == mine) McqIcon(R.drawable.ic_arrow_back, "Your answer")
            }
        }
        HorizontalDivider()
        Rich(q.explanation)
        Images(store, q.explanationImages)
    }
}

/** Markdown-light text: tables, headings and bold, right-to-left when it contains Persian. */
@Composable
private fun Rich(text: String, modifier: Modifier = Modifier) {
    val rtl = containsPersianArabic(text)
    val style = MaterialTheme.typography.bodyLarge.copy(textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr)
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
                        style = if (heading) style.copy(fontWeight = FontWeight.Bold) else style)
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
                                        size.fillMaxHeight().border(1.dp, MaterialTheme.colorScheme.outline).padding(6.dp), style = style)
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
                McqTextButton({ zoomed = null }, Modifier.safeDrawingPadding()) { Text("Close") }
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
    McqTextButton({ open = true }) { IconLabel(if (starred.isEmpty()) R.drawable.ic_star else R.drawable.ic_star_fill, if (starred.isEmpty()) "Star" else "Starred") }
    if (open) McqDialog(
        onDismissRequest = { open = false },
        confirmButton = { McqTextButton({ open = false }) { Text("Cancel") } },
        title = { Text("Star in which book?") },
        text = {
            LazyColumn {
                if (books.isEmpty()) item { Text("Import a book first.") }
                items(books, key = { it.first }) { (id, name) ->
                    McqTextButton({
                        open = false
                        scope.launch {
                            runCatching { stars.set(id, q, id !in starred); starred = stars.starredIn(q) }
                                .onFailure { Toast.makeText(context, it.message ?: "Could not star", Toast.LENGTH_LONG).show() }
                        }
                    }, Modifier.fillMaxWidth()) { if (id in starred) IconLabel(R.drawable.ic_star_fill, "$name (tap to remove)") else Text(name) }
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
        confirmButton = { McqTextButton(onClose) { Text("Cancel") } },
        title = { Text("Quick exam") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Mixed, all subjects")
                Row {
                    listOf(20, 50, 100).forEach { n ->
                        McqTextButton({
                            runCatching { store.mix(n) }.onSuccess { done(listOf(it)) }.onFailure { error = it.message }
                        }) { Text("$n") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                McqTextButton({ done(listOfNotNull(store.reviewMissed())) }, enabled = missed > 0) { Text("Review my mistakes ($missed)") }
                HorizontalDivider()
                Text("One subject, all its unused questions")
                NumberField(part, "Split into parts of (optional)") { part = it }
                left.forEach { (subject, n) ->
                    McqTextButton({ done(store.single(subject, part.toIntOrNull())) }) { Text("$subject ($n)") }
                }
                if (left.size > 1) McqOutlinedButton({
                    val made = left.keys.flatMap { store.single(it, part.toIntOrNull()) }
                    done(made)
                }) { Text("Create one for every subject") }
                if (left.isEmpty()) Text("No unused questions left.")
            }
        },
    )
}
