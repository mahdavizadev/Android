package com.mcqbooks.study.ui.facts

import com.mcqbooks.study.ui.common.McqButton
import com.mcqbooks.study.ui.common.McqOutlinedButton
import com.mcqbooks.study.ui.common.McqTextButton
import com.mcqbooks.study.ui.common.McqDialog
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.FactEntity
import com.mcqbooks.study.data.facts.*
import kotlinx.coroutines.launch
import java.util.Base64
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
private fun FactOutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
) {
    val rtl = containsPersianArabic(value)
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr) {
        androidx.compose.material3.OutlinedTextField(
            value = value, onValueChange = onValueChange, modifier = modifier, label = label,
            singleLine = singleLine, minLines = minLines,
            textStyle = LocalTextStyle.current.copy(
                textAlign = if (rtl) androidx.compose.ui.text.style.TextAlign.Right else androidx.compose.ui.text.style.TextAlign.Left,
                textDirection = if (rtl) androidx.compose.ui.text.style.TextDirection.Rtl else androidx.compose.ui.text.style.TextDirection.Ltr,
            ),
        )
    }
}

@Composable
private fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    fontSize: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    fontStyle: androidx.compose.ui.text.font.FontStyle? = null,
    fontWeight: FontWeight? = null,
    letterSpacing: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    textDecoration: androidx.compose.ui.text.style.TextDecoration? = null,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
    overflow: androidx.compose.ui.text.style.TextOverflow = androidx.compose.ui.text.style.TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    style: androidx.compose.ui.text.TextStyle = LocalTextStyle.current,
) {
    val rtl = containsPersianArabic(text)
    CompositionLocalProvider(LocalLayoutDirection provides if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr) {
        androidx.compose.material3.Text(
            text = text, modifier = modifier, color = color, fontSize = fontSize, fontStyle = fontStyle,
            fontWeight = fontWeight, letterSpacing = letterSpacing, textDecoration = textDecoration,
            textAlign = if (rtl) androidx.compose.ui.text.style.TextAlign.Right else androidx.compose.ui.text.style.TextAlign.Left,
            lineHeight = lineHeight, overflow = overflow, softWrap = softWrap, maxLines = maxLines,
            minLines = minLines, style = style.copy(textDirection = if (rtl) androidx.compose.ui.text.style.TextDirection.Rtl else androidx.compose.ui.text.style.TextDirection.Ltr),
        )
    }
}

private data class PageRange(val book: String, val from: Int, val to: Int)
private data class TopicKey(val book: String, val chapter: Int, val topic: String)
private fun tableKey(value: String): String = value.filterNot { it.isWhitespace() }.lowercase()

@Composable
fun FactsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { (context.applicationContext as McqApp).facts }
    val allFacts by repo.facts.collectAsStateWithLifecycle(initialValue = emptyList())
    val scope = rememberCoroutineScope()
    val active = allFacts.filterNot { it.deleted }
    val books = active.map { it.book }.distinct().sortedBy { it.lowercase() }
    var round by remember { mutableIntStateOf(1) }
    var forgot by remember { mutableStateOf(emptySet<String>()) }
    var hide by remember { mutableStateOf(repo.hideMode()) }
    var tab by rememberSaveable { mutableStateOf("Today") }
    var book by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedChapter by rememberSaveable { mutableStateOf<Int?>(null) }
    var topic by rememberSaveable { mutableStateOf<String?>(null) }
    var topicKeys by remember { mutableStateOf(emptyList<TopicKey>()) }
    var topicIndex by rememberSaveable { mutableIntStateOf(0) }
    val ranges = remember { mutableStateListOf<PageRange>() }
    var rangeBook by rememberSaveable { mutableStateOf("") }
    var from by rememberSaveable { mutableStateOf("0") }
    var to by rememberSaveable { mutableStateOf("9999") }
    var showAdd by remember { mutableStateOf(false) }
    var showAddRow by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FactEntity?>(null) }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var zoomImage by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var importSummary by remember { mutableStateOf<FactsImportSummary?>(null) }
    var resolvedImportIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var keptImportIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var restored by remember { mutableStateOf<Int?>(null) }
    var addDefaults by remember { mutableStateOf(Triple("", "", "")) }
    var reviewScopeIds by remember { mutableStateOf<Set<String>?>(null) }
    var easyType by rememberSaveable { mutableStateOf("number") }
    var easyBook by rememberSaveable { mutableStateOf("") }
    var selectedDrug by rememberSaveable { mutableStateOf<String?>(null) }
    var drugSearch by rememberSaveable { mutableStateOf("") }
    var tableSearch by rememberSaveable { mutableStateOf("") }
    var selectedTable by rememberSaveable { mutableStateOf<String?>(null) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var searchPage by rememberSaveable { mutableIntStateOf(0) }
    var drugPage by rememberSaveable { mutableIntStateOf(0) }
    var drugListPage by rememberSaveable { mutableIntStateOf(0) }
    var deletedPage by rememberSaveable { mutableIntStateOf(0) }
    var filterStars by rememberSaveable { mutableIntStateOf(0) }
    var filterType by rememberSaveable { mutableStateOf("All") }
    var filterFinal70 by rememberSaveable { mutableStateOf(false) }
    var filterMine by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(searchText, filterStars, filterType, filterFinal70, filterMine) { searchPage = 0 }
    LaunchedEffect(drugSearch) { drugListPage = 0 }
    LaunchedEffect(selectedDrug) { drugPage = 0 }
    var starMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        round = repo.currentRound(); forgot = repo.forgotIds()
        repo.lastReview()?.let { last ->
            rangeBook = last.book
            from = last.fromPage.toString()
            to = last.toPage.toString()
            ranges.clear()
            ranges.addAll(last.ranges.map { PageRange(it.book, it.fromPage, it.toPage) })
            topicKeys = last.topics.map { TopicKey(it.book, it.chapter, it.topic) }
            topicIndex = last.topicIndex.coerceIn(0, (topicKeys.size - 1).coerceAtLeast(0))
        }
    }
    LaunchedEffect(books) { if (rangeBook.isBlank() && books.isNotEmpty()) rangeBook = books.first() }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            runCatching {
                val texts = uris.map { uri -> context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Could not read selected file.") }
                repo.importFiles(texts)
            }.onSuccess { importSummary = it; resolvedImportIds = emptySet(); keptImportIds = emptySet(); status = null }.onFailure { status = it.message ?: "Import failed." }
        }
    }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val json = repo.backupJson()
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) } ?: error("Could not write backup.")
            }.onSuccess { status = "Facts backup saved." }.onFailure { status = it.message ?: "Backup failed." }
        }
    }
    val final70ExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val json = buildFinal70ExportJson(allFacts)
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    ?: error("Could not write Final 70 export.")
            }.onSuccess { status = "Final 70 JSON exported." }
                .onFailure { status = it.message ?: "Final 70 export failed." }
        }
    }
    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    val todayTopics = ranges.flatMap { range -> active.filter { it.book == range.book && it.page in range.from..range.to }.map { TopicKey(it.book, it.chapter, it.topic) } }
        .distinct().sortedWith(compareBy({ it.book.lowercase() }, { it.chapter }, { key -> active.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic }.minOfOrNull { it.page } ?: 0 }, { it.topic.lowercase() }))
    val currentFacts = if (book != null && topic != null) active.filter {
        it.book == book && it.chapter == selectedChapter && it.topic == topic &&
            (reviewScopeIds == null || it.id in reviewScopeIds!!) &&
            (tab != "Final 70" || it.displayFinal70())
    } else emptyList()
    BackHandler(enabled = topic != null || (tab == "Books" && (book != null || selectedChapter != null))) { if (topic != null) { topic = null; book = null; selectedChapter = null } else if (selectedChapter != null) selectedChapter = null else book = null }

    fun openTopics(keys: List<TopicKey>, index: Int, scopeIds: Set<String>? = null) {
        if (keys.isEmpty()) return
        topicKeys = keys; topicIndex = index.coerceIn(0, keys.lastIndex)
        reviewScopeIds = scopeIds
        val key = keys[topicIndex]; book = key.book; selectedChapter = key.chapter; topic = key.topic
        val range = ranges.firstOrNull { it.book == key.book } ?: PageRange(key.book, 0, 9999)
        if (tab == "Today") {
            repo.saveLastReview(LastFactsReview(
                key.book, key.topic, range.from, range.to,
                ranges.map { LastFactsRange(it.book, it.from, it.to) },
                keys.map { LastFactsTopic(it.book, it.topic, it.chapter) },
                topicIndex,
                key.chapter,
            ))
        }
    }
    fun openTopic(key: TopicKey, keys: List<TopicKey>, scopeIds: Set<String>? = null) =
        openTopics(keys, keys.indexOf(key).coerceAtLeast(0), scopeIds)
    fun scopeForTopic(key: TopicKey): Set<String>? = when (tab) {
        "Easy to forget" -> active.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic && it.displayType() == easyType }.map { it.id }.toSet()
        "Pathology" -> active.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic && it.displayType() == "pathology" }.map { it.id }.toSet()
        "Forgot" -> active.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic && it.id in forgot }.map { it.id }.toSet()
        "Final 70" -> active.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic && it.displayFinal70() }.map { it.id }.toSet()
        else -> null
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(topic ?: if (tab == "Books" && selectedChapter != null) "فصل $selectedChapter" else "Facts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    if (topic != null && selectedChapter != null && selectedChapter!! > 0) {
                        val chapterTitle = active.firstOrNull { it.book == book && it.chapter == selectedChapter && it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty()
                        Text("فصل $selectedChapter${chapterTitle.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                McqTextButton(onClick = { if (topic != null) { topic = null; book = null; selectedChapter = null } else if (tab == "Books" && selectedChapter != null) selectedChapter = null else if (tab == "Books" && book != null) book = null else onBack() }) { Text(if (topic != null || (tab == "Books" && (book != null || selectedChapter != null))) "Back" else "Close") }
            }
            if (topic == null) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Today", "Books", "Forgot", "Deleted", "Easy to forget", "By drug", "Pathology", "All tables", "Search").forEach { label ->
                        FilterChip(
                            selected = tab == label,
                            onClick = { tab = label },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    McqOutlinedButton(onClick = { importPicker.launch(arrayOf("application/json", "text/*")) }) { Text("Import") }
                    McqOutlinedButton(onClick = { backupPicker.launch("MCQ-Books-Facts-backup.json") }) { Text("Backup all") }
                    McqOutlinedButton(onClick = { restorePicker.launch(arrayOf("application/json", "text/*")) }) { Text("Restore") }
                    McqOutlinedButton(onClick = { final70ExportPicker.launch("MCQ-Books-Final-70.json") }) { Text("Export Final 70 (JSON)") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Round $round", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    McqTextButton(onClick = { scope.launch { round = repo.newRound(); status = "Round $round started. History and Forgot marks were kept." } }) { Text("New round") }
                }
                when (tab) {
                    "Today" -> {
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Choose one or more page ranges", fontWeight = FontWeight.SemiBold)
                                var expanded by remember { mutableStateOf(false) }
                                Box {
                                    McqOutlinedButton(onClick = { expanded = true }) { Text(rangeBook.ifBlank { "Choose book" }) }
                                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                                        books.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { rangeBook = name; expanded = false }) }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FactOutlinedTextField(from, { from = it.filter(Char::isDigit) }, label = { Text("From") }, modifier = Modifier.weight(1f), singleLine = true)
                                    FactOutlinedTextField(to, { to = it.filter(Char::isDigit) }, label = { Text("To") }, modifier = Modifier.weight(1f), singleLine = true)
                                }
                                McqButton(onClick = {
                                    val a = from.toIntOrNull(); val b = to.toIntOrNull()
                                    if (rangeBook.isBlank() || a == null || b == null || a > b) status = "Choose a book and valid page range."
                                    else { ranges.add(PageRange(rangeBook, a, b)); status = null }
                                }) { Text("Add range") }
                                ranges.forEachIndexed { i, r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("${r.book} · ${r.from}–${r.to}", style = MaterialTheme.typography.bodySmall)
                                    McqTextButton(onClick = { ranges.removeAt(i) }) { Text("Remove") }
                                } }
                                Text(
                                    "Today's plan · ${todayTopics.size} topics from ${ranges.size} range(s)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                McqButton(onClick = { openTopics(todayTopics, 0) }, enabled = todayTopics.isNotEmpty()) { Text("Start review · ${todayTopics.size} topics") }
                                repo.lastReview()?.let { last ->
                                    McqTextButton(onClick = {
                                        val savedTopics = last.topics.map { TopicKey(it.book, it.chapter, it.topic) }
                                        openTopics(savedTopics, last.topicIndex.coerceIn(0, (savedTopics.size - 1).coerceAtLeast(0)))
                                    }) { Text("Continue · ${last.book} / ${last.topic}") }
                                }
                            }
                        }
                        TopicList(todayTopics, active, round, repo, forgot) { openTopic(it, todayTopics) }
                    }
                    "Books" -> if (book == null) {
                        books.forEach { name -> Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { book = name }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Row(Modifier.fillMaxWidth().padding(13.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(name, fontWeight = FontWeight.SemiBold); Text("${active.count { it.book == name }} facts") }
                        } }
                    } else {
                        McqTextButton(onClick = { book = null }) { Text("← All books") }
                        val inBook = active.filter { it.book == book }
                        val chapters = inBook.groupBy { it.chapter }.toSortedMap()
                        if (selectedChapter == null && (chapters.size > 1 || chapters.keys.any { it > 0 })) {
                            chapters.forEach { (chapterNo, chapterFacts) ->
                                val chapterTitle = chapterFacts.firstOrNull { it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty()
                                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { selectedChapter = chapterNo }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                    Row(Modifier.fillMaxWidth().padding(13.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(if (chapterNo == 0) "Unassigned chapter" else "فصل $chapterNo${chapterTitle.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}", fontWeight = FontWeight.SemiBold)
                                        Text("${chapterFacts.size} facts")
                                    }
                                }
                            }
                        } else {
                            val chapterFacts = if (selectedChapter == null) inBook else inBook.filter { it.chapter == selectedChapter }
                            val keys = chapterFacts.map { TopicKey(it.book, it.chapter, it.topic) }.distinct()
                                .sortedBy { k -> chapterFacts.filter { it.chapter == k.chapter && it.topic == k.topic }.minOfOrNull { it.page } ?: 0 }
                            TopicList(keys, chapterFacts, round, repo, forgot) { openTopic(it, keys) }
                        }
                    }
                    "Forgot" -> {
                        val keys = active.filter { it.id in forgot }.map { TopicKey(it.book, it.chapter, it.topic) }.distinct().sortedWith(compareBy({ it.book }, { it.chapter }, { it.topic }))
                        TopicList(keys, active, round, repo, forgot, onlyForgot = forgot) { key -> openTopic(key, keys, scopeForTopic(key)) }
                    }
                    "Deleted" -> {
                        val deletedFacts = allFacts.filter { it.deleted }
                        Text("${deletedFacts.size} deleted facts", style = MaterialTheme.typography.labelSmall)
                        deletedFacts.drop(deletedPage * 20).take(20).forEach { f -> Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(f.displayText()); Text("${f.book} · p.${f.page}", style = MaterialTheme.typography.labelSmall) }
                            McqTextButton(onClick = { scope.launch { repo.restore(f.id) } }) { Text("Restore") }
                        } }
                        FactsPagination(deletedFacts.size, deletedPage) { deletedPage = it }
                    }
                    "Easy to forget" -> {
                        val forgetTypes = listOf("number", "drug", "sign", "most-common", "exception", "criteria")
                        val typeFacts = active.filter { it.displayType() == easyType }
                        val typeBooks = typeFacts.map { it.book }.distinct().sortedBy { it.lowercase() }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            forgetTypes.forEach { typeName ->
                                if (easyType == typeName) McqButton(onClick = { easyType = typeName; easyBook = "" }) { Text(typeName) }
                                else McqOutlinedButton(onClick = { easyType = typeName; easyBook = "" }) { Text(typeName) }
                            }
                        }
                        var easyBookMenu by remember { mutableStateOf(false) }
                        Box {
                            McqOutlinedButton(onClick = { easyBookMenu = true }) { Text(easyBook.ifBlank { "Choose book" }) }
                            DropdownMenu(easyBookMenu, onDismissRequest = { easyBookMenu = false }) {
                                typeBooks.forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { easyBook = name; easyBookMenu = false }) }
                            }
                        }
                        if (easyBook.isNotBlank()) {
                            val scoped = typeFacts.filter { it.book == easyBook }
                            val keys = scoped.map { TopicKey(it.book, it.chapter, it.topic) }.distinct()
                                .sortedBy { key -> scoped.filter { it.chapter == key.chapter && it.topic == key.topic }.minOfOrNull { it.page } ?: 0 }
                            TopicList(keys, scoped, round, repo, forgot) { key ->
                                val ids = scoped.filter { it.chapter == key.chapter && it.topic == key.topic }.map { it.id }.toSet()
                                openTopic(key, keys, ids)
                            }
                        } else Text("Choose a type and book to browse these facts.", style = MaterialTheme.typography.bodySmall)
                    }
                    "By drug" -> {
                        val drugNames = active.flatMap { it.displayDrugs().split(";") }
                            .map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
                        FactOutlinedTextField(drugSearch, { drugSearch = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Find a drug") }, singleLine = true)
                        if (selectedDrug == null) {
                            val matchingDrugs = drugNames.filter { it.contains(drugSearch, true) }
                            matchingDrugs.drop(drugListPage * 20).take(20).forEach { name ->
                                Card(Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable { selectedDrug = name }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                    Text(name, Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            FactsPagination(matchingDrugs.size, drugListPage) { drugListPage = it }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(selectedDrug!!, fontWeight = FontWeight.Bold)
                                McqTextButton(onClick = { selectedDrug = null }) { Text("All drugs") }
                            }
                            val matching = active.filter { f -> f.displayDrugs().split(";").any { it.trim().equals(selectedDrug, true) } }
                            Text("${matching.size} matching facts and table cells", style = MaterialTheme.typography.labelSmall)
                            matching.drop(drugPage * 20).take(20).forEach { fact -> FactRow(fact, hide, fact.id in forgot,
                                onForgot = { id -> scope.launch { repo.toggleForgot(id); forgot = repo.forgotIds() } },
                                onEdit = { editing = it }, onDelete = { scope.launch { repo.delete(it.id) } },
                                on70 = { f, yes -> scope.launch { repo.setFinal70(f.id, yes) } },
                                onZoom = { zoomImage = it })
                            }
                            FactsPagination(matching.size, drugPage) { drugPage = it }
                        }
                    }
                    "Pathology" -> {
                        val pathology = active.filter { it.displayType() == "pathology" }
                        val keys = pathology.map { TopicKey(it.book, it.chapter, it.topic) }.distinct()
                            .sortedWith(compareBy({ key -> pathology.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic }.minOfOrNull { it.page } ?: 0 }, { it.book.lowercase() }))
                        Text("${pathology.size} pathology facts and table cells", style = MaterialTheme.typography.labelSmall)
                        TopicList(keys, pathology, round, repo, forgot) { key ->
                            val ids = pathology.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic }.map { it.id }.toSet()
                            openTopic(key, keys, ids)
                        }
                    }
                    "All tables" -> {
                        FactOutlinedTextField(tableSearch, { tableSearch = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Search table names") }, singleLine = true)
                        val tableGroups = active.filter { it.tableName.isNotBlank() }.groupBy { tableKey(it.tableName) }
                        val names = tableGroups.values.map { cells -> cells.minBy { it.sortOrder }.tableName }
                            .filter { name ->
                                val cells = tableGroups[tableKey(name)].orEmpty()
                                tableSearch.isBlank() || (name + " " + cells.joinToString(" ") {
                                    listOf(it.displayText(), it.rowName, it.colName, it.book, it.topic).joinToString(" ")
                                }).contains(tableSearch, true)
                            }.sortedBy { it.lowercase() }
                        Text("${names.size} tables", style = MaterialTheme.typography.labelSmall)
                        if (selectedTable == null) {
                            names.forEach { name ->
                                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { selectedTable = name },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                    Text(name, Modifier.padding(12.dp), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            McqTextButton(onClick = { selectedTable = null }) { Text("← All tables") }
                            FactsTable(selectedTable!!, active.filter { tableKey(it.tableName) == tableKey(selectedTable!!) }.sortedBy { it.sortOrder },
                                hide, forgot,
                                onForgot = { id -> scope.launch { repo.toggleForgot(id); forgot = repo.forgotIds() } },
                                onEdit = { editing = it }, onDelete = { scope.launch { repo.delete(it.id) } },
                                on70 = { f, yes -> scope.launch { repo.setFinal70(f.id, yes) } },
                                onZoom = { zoomImage = it })
                        }
                    }
                    "Search" -> {
                        FactOutlinedTextField(searchText, { searchText = it }, modifier = Modifier.fillMaxWidth(),
                            label = { Text("Search facts, drugs, books, topics and tables") }, singleLine = true)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box {
                                McqOutlinedButton(onClick = { starMenu = true }) { Text(if (filterStars == 0) "All stars" else "${filterStars}★") }
                                DropdownMenu(starMenu, onDismissRequest = { starMenu = false }) {
                                    (0..3).forEach { n -> DropdownMenuItem(text = { Text(if (n == 0) "All stars" else "${n} stars") }, onClick = { filterStars = n; starMenu = false }) }
                                }
                            }
                            Box {
                                McqOutlinedButton(onClick = { typeMenu = true }) { Text(filterType) }
                                DropdownMenu(typeMenu, onDismissRequest = { typeMenu = false }) {
                                    (listOf("All", "number", "drug", "sign", "most-common", "exception", "criteria", "pathology", "other")).forEach { value ->
                                        DropdownMenuItem(text = { Text(value) }, onClick = { filterType = value; typeMenu = false })
                                    }
                                }
                            }
                            FilterChip(selected = filterFinal70, onClick = { filterFinal70 = !filterFinal70 }, label = { Text("In 70") })
                            FilterChip(selected = filterMine, onClick = { filterMine = !filterMine }, label = { Text("Mine") })
                        }
                        val matching = active.filter { fact ->
                            val haystack = listOf(fact.displayText(), fact.displayDrugs(), fact.book, fact.topic,
                                fact.tableName, fact.rowName, fact.colName).joinToString(" ")
                            (searchText.isBlank() || haystack.contains(searchText, true)) &&
                                (filterStars == 0 || fact.displayStars() == filterStars) &&
                                (filterType == "All" || fact.displayType() == filterType) &&
                                (!filterFinal70 || fact.displayFinal70()) && (!filterMine || fact.mine)
                        }
                        val filtering = searchText.isNotBlank() || filterStars != 0 || filterType != "All" || filterFinal70 || filterMine
                        if (filtering) {
                            Text("${matching.size} matching facts and cells", style = MaterialTheme.typography.labelSmall)
                            matching.drop(searchPage * 20).take(20).forEach { fact -> FactRow(fact, hide, fact.id in forgot,
                                onForgot = { id -> scope.launch { repo.toggleForgot(id); forgot = repo.forgotIds() } },
                                onEdit = { editing = it }, onDelete = { scope.launch { repo.delete(it.id) } },
                                on70 = { f, yes -> scope.launch { repo.setFinal70(f.id, yes) } },
                                onZoom = { zoomImage = it })
                            }
                            FactsPagination(matching.size, searchPage) { searchPage = it }
                        } else Text("Search text or choose one or more filters to see matching facts.", style = MaterialTheme.typography.bodySmall)
                    }
                    "Final 70" -> {
                        val chosen = final70Facts(active)
                        val estimated = estimateFinal70Pages(active)
                        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Final 70", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text("${chosen.size} selected facts and table cells")
                                Text("Estimated pages: $estimated of 70", style = MaterialTheme.typography.titleMedium)
                                Text("Estimate: text characters + 400 per picture, divided by 3500 and rounded up.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        val finalTopics = chosen.groupBy { TopicKey(it.book, it.chapter, it.topic) }.keys.sortedWith(
                            compareBy<TopicKey>({ it.book.lowercase() }, { it.chapter }, { chosen.filter { f -> f.book == it.book && f.chapter == it.chapter && f.topic == it.topic }.minOfOrNull { f -> f.page } ?: 0 }, { it.topic.lowercase() })
                        )
                        finalTopics.groupBy { it.book }.forEach { (bookName, bookKeys) ->
                            Text(bookName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            bookKeys.groupBy { it.chapter }.toSortedMap().forEach { (chapterNo, keys) ->
                                if (chapterNo > 0) Text("فصل $chapterNo: ${chosen.firstOrNull { it.book == bookName && it.chapter == chapterNo && it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                keys.forEach { key ->
                                val topicFacts = chosen.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic }
                                Card(Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable {
                                    val ids = topicFacts.map { it.id }.toSet()
                                    openTopics(finalTopics, finalTopics.indexOf(key), ids)
                                }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                    Text("${key.topic} · ${topicFacts.size} selected · p.${topicFacts.minOf { it.page }}–${topicFacts.maxOf { it.page }}",
                                        Modifier.padding(10.dp), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            }
                        }
                    }
                }
                }
            } else {
                TopicReview(currentFacts, active, round, hide, { hide = it; repo.setHideMode(it) }, forgot,
                    onForgot = { id -> scope.launch { repo.toggleForgot(id); forgot = repo.forgotIds() } },
                    onEdit = { editing = it }, onDelete = { scope.launch { repo.delete(it.id) } },
                    on70 = { f, yes -> scope.launch { repo.setFinal70(f.id, yes) } }, onZoom = { zoomImage = it },
                    onAdd = { addDefaults = Triple(book.orEmpty(), topic.orEmpty(), ""); showAdd = true },
                    onAddRow = { addDefaults = Triple(book.orEmpty(), topic.orEmpty(), ""); showAddRow = true },
                    onPrevious = { if (topicIndex > 0) { val key = topicKeys[topicIndex - 1]; openTopics(topicKeys, topicIndex - 1, scopeForTopic(key)) } },
                    onNext = { if (topicIndex < topicKeys.lastIndex) { val key = topicKeys[topicIndex + 1]; openTopics(topicKeys, topicIndex + 1, scopeForTopic(key)) } },
                    onDone = { scope.launch { repo.setTopicDone(round, book.orEmpty(), topic.orEmpty(), true); if (topicIndex < topicKeys.lastIndex) { val key = topicKeys[topicIndex + 1]; openTopics(topicKeys, topicIndex + 1, scopeForTopic(key)) } } },
                    canPrevious = topicIndex > 0, canNext = topicIndex < topicKeys.lastIndex)
            }
            status?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }

    importSummary?.let { s -> McqDialog(onDismissRequest = { importSummary = null }, title = { Text("Import complete") },
        text = { Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("New: ${s.new}\nUpdated: ${s.updated}\nUnchanged: ${s.unchanged}\nKept with your edits: ${s.keptWithChanges}\nMoved to Deleted: ${s.removed}\nEdited facts kept active: ${s.editedRemoved}")
            if (s.conflicts.isNotEmpty()) {
                Text("Your edited facts", fontWeight = FontWeight.Bold)
                Text("Keep mine is the default. Choose Use the file's only when you want to replace your saved edit.")
                s.conflicts.forEach { conflict ->
                    val resolved = conflict.id in resolvedImportIds
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${conflict.id}", fontWeight = FontWeight.SemiBold)
                            Text("Your version: ${conflict.mineText}", style = MaterialTheme.typography.bodySmall)
                            Text("Your Final 70: ${if (conflict.mineFinal70) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                            Text("File version: ${if (conflict.fileRemoved) "remove" else conflict.fileText}", style = MaterialTheme.typography.bodySmall)
                            if (!conflict.fileRemoved) Text("File Final 70: ${if (conflict.fileFinal70) "Yes" else "No"}", style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when { resolved -> "File version applied"; conflict.id in keptImportIds -> "Keeping mine"; else -> "Default: keep mine" },
                                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium
                                )
                                Row {
                                    McqTextButton(enabled = !resolved, onClick = { keptImportIds = keptImportIds + conflict.id }) { Text("Keep mine") }
                                    McqTextButton(enabled = !resolved, onClick = {
                                        scope.launch {
                                            runCatching { repo.useImportedConflict(conflict) }
                                                .onSuccess { resolvedImportIds = resolvedImportIds + conflict.id }
                                                .onFailure { status = it.message ?: "Could not apply imported fact." }
                                        }
                                    }) { Text("Use the file's") }
                                }
                            }
                        }
                    }
                }
            }
            if (s.keptOnRemoveIds.isNotEmpty()) {
                Text("Kept active (these were listed in remove):", fontWeight = FontWeight.SemiBold)
                s.keptOnRemoveIds.forEach { id ->
                    val kept = allFacts.firstOrNull { it.id == id }
                    Text("• ${kept?.let { "${it.book} / ${it.topic}: ${it.displayText().take(100)}" } ?: id}", style = MaterialTheme.typography.bodySmall)
                }
            }
        } },
        confirmButton = { McqTextButton(onClick = { importSummary = null }) { Text("OK") } }) }
    restoreUri?.let { uri -> McqDialog(onDismissRequest = { restoreUri = null }, title = { Text("Replace Facts data?") },
        text = { Text("This replaces Facts records, edits, deletions, done ticks, rounds, Forgot marks and pictures. MCQ books and progress are not affected.") },
        confirmButton = { McqTextButton(onClick = { restoreUri = null; scope.launch {
            runCatching { val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Could not read backup."); repo.restoreBackup(raw) }
                .onSuccess { restored = it }.onFailure { status = it.message ?: "Restore failed." }
        } }) { Text("Replace Facts") } }, dismissButton = { McqTextButton(onClick = { restoreUri = null }) { Text("Cancel") } }) }
    restored?.let { n -> McqDialog(onDismissRequest = { restored = null }, title = { Text("Restore complete") }, text = { Text("Restored $n facts and all Facts history.") }, confirmButton = { McqTextButton(onClick = { restored = null }) { Text("OK") } }) }
    editing?.let { f -> EditFactDialog(f, { editing = null }) { text, stars, type, drugs, onResult ->
        scope.launch { runCatching { repo.edit(f.id, text, stars, type, drugs) }
            .onSuccess { editing = null; status = null; onResult(null) }
            .onFailure { onResult(it.message ?: "Could not save fact.") } }
    } }
    if (showAdd) AddFactDialog(addDefaults, { showAdd = false }) { b, t, p, txt, stars, type, drugs, table, row, col, chapter, chapterTitle, onResult ->
        scope.launch { runCatching { repo.addMine(b, t, p, txt, stars, type, drugs, table, row, col, chapter, chapterTitle) }
            .onSuccess { showAdd = false; onResult(null) }
            .onFailure { onResult(it.message ?: "Could not add fact.") } }
    }
    if (showAddRow) AddTableRowDialog(addDefaults, { showAddRow = false }) { b, t, p, stars, type, drugs, table, row, cells, chapter, chapterTitle, onResult ->
        scope.launch {
            runCatching {
                val parsed = cells.split(";").mapNotNull { part ->
                    val pieces = part.split("=", limit = 2)
                    if (pieces.size == 2 && pieces[0].isNotBlank() && pieces[1].isNotBlank()) pieces[0].trim() to pieces[1].trim() else null
                }
                require(parsed.isNotEmpty()) { "Enter at least one Column = value pair, separated by semicolons." }
                parsed.forEach { (col, value) -> repo.addMine(b, t, p, value, stars, type, drugs, table, row, col, chapter, chapterTitle) }
            }.onSuccess { showAddRow = false; onResult(null) }
                .onFailure { onResult(it.message ?: "Could not add table row.") }
        }
    }
    zoomImage?.let { ImageZoomDialog(it) { zoomImage = null } }
}


@Composable
private fun FactsPagination(total: Int, page: Int, onPage: (Int) -> Unit) {
    val pages = ((total + 19) / 20).coerceAtLeast(1)
    if (pages > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        McqTextButton(onClick = { onPage((page - 1).coerceAtLeast(0)) }, enabled = page > 0) { Text("Previous") }
        Text("${page.coerceAtMost(pages - 1) + 1} / $pages", style = MaterialTheme.typography.labelSmall)
        McqTextButton(onClick = { onPage((page + 1).coerceAtMost(pages - 1)) }, enabled = page < pages - 1) { Text("Next") }
    }
}

@Composable
private fun TopicList(keys: List<TopicKey>, facts: List<FactEntity>, round: Int, repo: FactsRepository, forgot: Set<String>, onlyForgot: Set<String>? = null, onOpen: (TopicKey) -> Unit) {
    val scope = rememberCoroutineScope()
    var doneCount by remember(round, keys) { mutableIntStateOf(0) }
    LaunchedEffect(round, keys) { doneCount = keys.count { repo.topicDone(round, it.book, it.topic, it.chapter) } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$doneCount of ${keys.size} topics done · ${if (keys.isEmpty()) 0 else (doneCount * 100 / keys.size)}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            McqOutlinedButton(
                onClick = {
                    scope.launch {
                        keys.forEach { key ->
                            repo.setTopicDone(round, key.book, key.topic, true, key.chapter)
                        }
                        doneCount = keys.size
                    }
                },
                enabled = doneCount < keys.size,
            ) { Text("Mark all done") }
            if (doneCount > 0) {
                McqTextButton(
                    onClick = {
                        scope.launch {
                            keys.forEach { key ->
                                repo.setTopicDone(round, key.book, key.topic, false, key.chapter)
                            }
                            doneCount = 0
                        }
                    },
                ) { Text("Clear done") }
            }
        }
        keys.groupBy { it.book to it.chapter }.toList()
            .sortedWith(compareBy({ it.first.first.lowercase() }, { it.first.second }))
            .forEach { (group, chapterKeys) ->
            val bookName = group.first
            val chapterNo = group.second
            if (chapterNo > 0) {
                val title = facts.firstOrNull { it.book == bookName && it.chapter == chapterNo && it.chapterTitle.isNotBlank() }?.chapterTitle.orEmpty()
                val heading = "فصل $chapterNo${title.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}"
                Text(if (keys.map { it.book }.distinct().size > 1) "$bookName · $heading" else heading, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
            chapterKeys.forEach { key ->
            val rows = facts.filter { it.book == key.book && it.chapter == key.chapter && it.topic == key.topic && (onlyForgot == null || it.id in onlyForgot) }
            var done by remember(round, key) { mutableStateOf(false) }
            LaunchedEffect(round, key) { done = repo.topicDone(round, key.book, key.topic, key.chapter) }
            val q = rows.mapNotNull { it.q }.maxOrNull() ?: 0
            Card(Modifier.fillMaxWidth().clickable { onOpen(key) }, colors = CardDefaults.cardColors(containerColor = if (done) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(done, {
                val changed = it != done
                done = it
                if (changed) doneCount = (doneCount + if (it) 1 else -1).coerceIn(0, keys.size)
                scope.launch { repo.setTopicDone(round, key.book, key.topic, it, key.chapter) }
            })
                    Column(Modifier.weight(1f)) { Text(key.topic, fontWeight = FontWeight.SemiBold); Text("${key.book} · p.${rows.minOfOrNull { it.page } ?: 0} · ${rows.size} facts · $q questions", style = MaterialTheme.typography.labelSmall) }
                    Text("›", style = MaterialTheme.typography.titleLarge)
                }
            }
            }
        }
    }
}

@Composable
private fun TopicReview(
    facts: List<FactEntity>, all: List<FactEntity>, round: Int, hide: Boolean, onHide: (Boolean) -> Unit, forgot: Set<String>,
    onForgot: (String) -> Unit, onEdit: (FactEntity) -> Unit, onDelete: (FactEntity) -> Unit, on70: (FactEntity, Boolean) -> Unit,
    onZoom: (String) -> Unit, onAdd: () -> Unit, onAddRow: () -> Unit, onPrevious: () -> Unit, onNext: () -> Unit, onDone: () -> Unit,
    canPrevious: Boolean, canNext: Boolean,
) {
    val topicIdentity = facts.firstOrNull()?.let { Triple(it.book, it.chapter, it.topic) }
    var open3 by remember(topicIdentity) { mutableStateOf(false) }; var open2 by remember(topicIdentity) { mutableStateOf(false) }
    var open1 by remember(topicIdentity) { mutableStateOf(false) }; var openTables by remember(topicIdentity) { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Round $round · ${facts.size} facts · ${facts.mapNotNull { it.q }.maxOrNull() ?: 0} questions", style = MaterialTheme.typography.labelMedium)
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Hide", style = MaterialTheme.typography.labelSmall); Switch(hide, onHide) }
        }
        Section("★★★", facts.count { it.tableName.isBlank() && it.displayStars() == 3 }, open3) { open3 = !open3 }
        if (open3) facts.filter { it.tableName.isBlank() && it.displayStars() == 3 }.forEach { FactRow(it, hide, it.id in forgot, onForgot, onEdit, onDelete, on70, onZoom) }
        Section("★★", facts.count { it.tableName.isBlank() && it.displayStars() == 2 }, open2) { open2 = !open2 }
        if (open2) facts.filter { it.tableName.isBlank() && it.displayStars() == 2 }.forEach { FactRow(it, hide, it.id in forgot, onForgot, onEdit, onDelete, on70, onZoom) }
        Section("★", facts.count { it.tableName.isBlank() && it.displayStars() == 1 }, open1) { open1 = !open1 }
        if (open1) facts.filter { it.tableName.isBlank() && it.displayStars() == 1 }.forEach { FactRow(it, hide, it.id in forgot, onForgot, onEdit, onDelete, on70, onZoom) }
        val tables = facts.filter { it.tableName.isNotBlank() }
            .groupBy { tableKey(it.tableName) }
            .values.map { group -> group.minBy { it.sortOrder }.tableName }
        Section("Tables", tables.size, openTables) { openTables = !openTables }
        if (openTables) tables.forEach { name -> FactsTable(name, facts.filter { tableKey(it.tableName) == tableKey(name) }.sortedBy { it.sortOrder }, hide, forgot, onForgot, onEdit, onDelete, on70, onZoom) }
        McqOutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text("+ Add my fact / table cell") }
        McqOutlinedButton(onClick = onAddRow, modifier = Modifier.fillMaxWidth()) { Text("+ Add my table row") }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            McqOutlinedButton(onClick = onPrevious, enabled = canPrevious) { Text("Previous") }
            McqButton(onClick = onDone) { Text("Done") }
            McqOutlinedButton(onClick = onNext, enabled = canNext) { Text("Next") }
        }
    }
}

@Composable
private fun Section(title: String, count: Int, open: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) { Text(title, fontWeight = FontWeight.SemiBold); Text("$count  ${if (open) "⌃" else "⌄"}") }
    }
}

@Composable
private fun FactRow(f: FactEntity, hide: Boolean, isForgot: Boolean, onForgot: (String) -> Unit, onEdit: (FactEntity) -> Unit, onDelete: (FactEntity) -> Unit, on70: (FactEntity, Boolean) -> Unit, onZoom: (String) -> Unit) {
    var reveal by remember(f.id, hide) { mutableStateOf(!hide) }
    var actionsOpen by remember(f.id, hide) { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (reveal) f.displayText() else "Tap to reveal", Modifier.fillMaxWidth().clickable {
                if (hide && !reveal) reveal = true else actionsOpen = !actionsOpen
            }, style = MaterialTheme.typography.bodyLarge)
            if (reveal && !f.image.isNullOrBlank()) {
                val bitmap = remember(f.image) { runCatching { val bytes = Base64.getMimeDecoder().decode(f.image); BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
                bitmap?.let { Image(it, "Fact image", Modifier.fillMaxWidth().height(130.dp).clickable { onZoom(f.image!!) }) }
            }
            Text("${f.book} · p.${f.page}${f.displayDrugs().takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (f.tableName.isNotBlank()) Text("${f.tableName} · ${f.rowName} · ${f.colName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                McqTextButton(onClick = { on70(f, !f.displayFinal70()) }) { Text(if (f.displayFinal70()) "✓ 70" else "+ 70") }
                McqTextButton(onClick = { onForgot(f.id) }) { Text(if (isForgot) "Forgot ✓" else "Forgot") }
                Spacer(Modifier.weight(1f))
                if (actionsOpen) {
                    McqTextButton(onClick = { onEdit(f) }) { Text("Edit") }
                    McqTextButton(onClick = { onDelete(f) }) { Text("Delete") }
                }
            }
        }
    }
}

@Composable
private fun FactsTable(title: String, cells: List<FactEntity>, hide: Boolean, forgot: Set<String>, onForgot: (String) -> Unit, onEdit: (FactEntity) -> Unit, onDelete: (FactEntity) -> Unit, on70: (FactEntity, Boolean) -> Unit, onZoom: (String) -> Unit) {
    var query by remember(title) { mutableStateOf("") }
    var rowPage by remember(title) { mutableIntStateOf(0) }
    val rows = cells.groupBy { tableKey(it.rowName) }.values.map { group -> group.minBy { it.sortOrder }.rowName }
        .filter { it.contains(query, true) }.sortedBy { r -> cells.filter { tableKey(it.rowName) == tableKey(r) }.minOfOrNull { it.sortOrder } ?: 0 }
    val cols = cells.groupBy { tableKey(it.colName) }.values.map { group -> group.minBy { it.sortOrder }.colName }
        .sortedBy { col -> cells.filter { tableKey(it.colName) == tableKey(col) }.minOfOrNull { it.sortOrder } ?: 0 }
    val pageCount = ((rows.size + 14) / 15).coerceAtLeast(1)
    val visibleRows = rows.drop(rowPage.coerceAtMost(pageCount - 1) * 15).take(15)
    val horizontalState = rememberScrollState()
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(7.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.SemiBold)
                McqTextButton(onClick = { val value = !cells.all { it.displayFinal70() }; cells.forEach { on70(it, value) } }) { Text("Tables all") }
            }
            if (rows.size > 15) FactOutlinedTextField(query, { query = it; rowPage = 0 }, label = { Text("Find row") }, singleLine = true)
            val firstColumnWidth = 88.dp
            val valueColumnWidth = 132.dp
            Column {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Box(Modifier.width(firstColumnWidth).padding(4.dp)) { Text("Row", fontWeight = FontWeight.Bold) }
                    Row(Modifier.weight(1f).horizontalScroll(horizontalState)) {
                        cols.forEach { col -> Box(Modifier.width(valueColumnWidth).padding(4.dp)) { Text(col, fontWeight = FontWeight.Bold) } }
                    }
                }
                visibleRows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.width(firstColumnWidth).padding(end = 3.dp, top = 5.dp)) {
                            Text(row, Modifier.clickable {
                                val rowFacts = cells.filter { tableKey(it.rowName) == tableKey(row) }
                                val selected = !rowFacts.all { it.displayFinal70() }
                                rowFacts.forEach { on70(it, selected) }
                            }, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            McqTextButton(onClick = {
                                val rowFacts = cells.filter { tableKey(it.rowName) == tableKey(row) }
                                val selected = !rowFacts.all { it.displayFinal70() }
                                rowFacts.forEach { on70(it, selected) }
                            }, contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp)) { Text("Tables row", style = MaterialTheme.typography.labelSmall) }
                        }
                        Row(Modifier.weight(1f).horizontalScroll(horizontalState), verticalAlignment = Alignment.Top) {
                            cols.forEach { col ->
                                Column(Modifier.width(valueColumnWidth).padding(horizontal = 4.dp, vertical = 5.dp)) {
                                    val matchingCells = cells.filter { tableKey(it.rowName) == tableKey(row) && tableKey(it.colName) == tableKey(col) }
                                    matchingCells.forEach { f ->
                                        var reveal by remember(f.id, hide) { mutableStateOf(!hide) }
                                        var actionsOpen by remember(f.id, hide) { mutableStateOf(false) }
                                        Text(
                                            if (reveal) f.displayText() else "Tap to reveal",
                                            Modifier.fillMaxWidth().clickable {
                                                if (hide && !reveal) reveal = true else actionsOpen = !actionsOpen
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        if (!f.image.isNullOrBlank() && reveal) {
                                            val bytes = remember(f.image) { runCatching { Base64.getMimeDecoder().decode(f.image) }.getOrNull() }
                                            val bitmap = remember(bytes) { bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }.getOrNull() } }
                                            bitmap?.let { Image(it, "Fact image", Modifier.fillMaxWidth().height(90.dp).clickable { onZoom(f.image!!) }) }
                                        }
                                        Text("${f.book} · p.${f.page}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(if (f.displayFinal70()) "Tables ✓" else "Tables", style = MaterialTheme.typography.labelSmall)
                                            Text(if (f.id in forgot) "Forgot ✓" else "Forgot", style = MaterialTheme.typography.labelSmall)
                                        }
                                        if (actionsOpen) Row {
                                            McqTextButton(onClick = { onEdit(f) }, contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) { Text("Edit") }
                                            McqTextButton(onClick = { onDelete(f) }, contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) { Text("Delete") }
                                            McqTextButton(onClick = { on70(f, !f.displayFinal70()) }, contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) { Text("Tables") }
                                            McqTextButton(onClick = { onForgot(f.id) }, contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)) { Text("Forgot") }
                                        }
                                        Spacer(Modifier.height(6.dp))
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
            if (rows.size > 15) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                McqTextButton(onClick = { rowPage = (rowPage - 1).coerceAtLeast(0) }, enabled = rowPage > 0) { Text("Previous 15") }
                Text("${rowPage.coerceAtMost(pageCount - 1) + 1} / $pageCount", style = MaterialTheme.typography.labelSmall)
                McqTextButton(onClick = { rowPage = (rowPage + 1).coerceAtMost(pageCount - 1) }, enabled = rowPage < pageCount - 1) { Text("Next 15") }
            }
        }
    }
}

private val FACT_TYPE_OPTIONS = listOf("number", "drug", "sign", "most-common", "exception", "criteria", "pathology", "other")

@Composable
private fun FactTypePicker(value: String, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        McqOutlinedButton(onClick = { expanded = true }) { Text("Type: $value") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            FACT_TYPE_OPTIONS.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { onChange(option); expanded = false })
            }
        }
    }
}

@Composable
private fun EditFactDialog(f: FactEntity, onDismiss: () -> Unit, onSave: (String, Int, String, String, (String?) -> Unit) -> Unit) {
    var text by remember(f.id) { mutableStateOf(f.displayText()) }; var stars by remember(f.id) { mutableIntStateOf(f.displayStars().coerceIn(1, 3)) }
    var type by remember(f.id) { mutableStateOf(f.displayType().takeIf { it in FACT_TYPE_OPTIONS } ?: "other") }; var drugs by remember(f.id) { mutableStateOf(f.displayDrugs()) }
    var error by remember(f.id) { mutableStateOf<String?>(null) }
    McqDialog(onDismissRequest = onDismiss, title = { Text("Edit fact") }, text = { Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text("${f.book} · p.${f.page}", style = MaterialTheme.typography.labelSmall)
        FactOutlinedTextField(text, { text = it }, label = { Text("Text") })
        Row { (1..3).forEach { n -> McqTextButton(onClick = { stars = n }) { Text(if (stars == n) "●${"★".repeat(n)}" else "${"★".repeat(n)}") } } }
        FactTypePicker(type, { type = it })
        FactOutlinedTextField(drugs, { drugs = it }, label = { Text("Drugs") }, singleLine = true)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    } }, confirmButton = { McqTextButton(onClick = {
        error = when { text.isBlank() -> "Fact text is required."; type !in FACT_TYPE_OPTIONS -> "Choose a valid type."; stars !in 1..3 -> "Choose a valid star rating."; else -> null }
        if (error == null) onSave(text, stars, type, drugs) { error = it }
    }) { Text("Save") } }, dismissButton = { McqTextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun AddFactDialog(defaults: Triple<String, String, String>, onDismiss: () -> Unit, onSave: (String, String, Int, String, Int, String, String, String, String, String, Int, String, (String?) -> Unit) -> Unit) {
    var book by remember { mutableStateOf(defaults.first) }; var topic by remember { mutableStateOf(defaults.second) }; var page by remember { mutableStateOf("0") }
    var text by remember { mutableStateOf("") }; var stars by remember { mutableIntStateOf(2) }; var type by remember { mutableStateOf("other") }; var drugs by remember { mutableStateOf("") }
    var table by remember { mutableStateOf("") }; var row by remember { mutableStateOf("") }; var col by remember { mutableStateOf("") }
    var chapter by remember { mutableStateOf("0") }; var chapterTitle by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    McqDialog(onDismissRequest = onDismiss, title = { Text("Add my fact / table cell") }, text = { Column(Modifier.height(450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FactOutlinedTextField(book, { book = it }, label = { Text("Book") }, singleLine = true); FactOutlinedTextField(topic, { topic = it }, label = { Text("Topic") }, singleLine = true)
        FactOutlinedTextField(page, { page = it.filter(Char::isDigit) }, label = { Text("Page") }, singleLine = true); FactOutlinedTextField(text, { text = it }, label = { Text("Fact / cell text") })
        Row { (1..3).forEach { n -> McqTextButton(onClick = { stars = n }) { Text(if (stars == n) "●${"★".repeat(n)}" else "${"★".repeat(n)}") } } }
        FactTypePicker(type, { type = it }); FactOutlinedTextField(drugs, { drugs = it }, label = { Text("Drugs") }, singleLine = true)
        FactOutlinedTextField(chapter, { chapter = it.filter(Char::isDigit) }, label = { Text("Chapter number (0 = none)") }, singleLine = true)
        FactOutlinedTextField(chapterTitle, { chapterTitle = it }, label = { Text("Chapter title") }, singleLine = true)
        Text("Optional table cell", fontWeight = FontWeight.SemiBold); FactOutlinedTextField(table, { table = it }, label = { Text("Table") }, singleLine = true)
        FactOutlinedTextField(row, { row = it }, label = { Text("Row") }, singleLine = true); FactOutlinedTextField(col, { col = it }, label = { Text("Column") }, singleLine = true)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    } }, confirmButton = { McqTextButton(onClick = {
        error = when {
            book.isBlank() || topic.isBlank() || text.isBlank() -> "Book, topic and fact text are required."
            type !in FACT_TYPE_OPTIONS -> "Choose a valid type."
            chapter.toIntOrNull() == null -> "Chapter must be a non-negative number."
            listOf(table, row, col).count { it.isNotBlank() } !in listOf(0, 3) -> "Table, row and column must all be filled or all be empty."
            else -> null
        }
        if (error == null) onSave(book, topic, page.toIntOrNull() ?: 0, text, stars, type, drugs, table, row, col, chapter.toIntOrNull() ?: 0, chapterTitle) { error = it }
    }) { Text("Add") } }, dismissButton = { McqTextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun AddTableRowDialog(
    defaults: Triple<String, String, String>, onDismiss: () -> Unit,
    onSave: (String, String, Int, Int, String, String, String, String, String, Int, String, (String?) -> Unit) -> Unit,
) {
    var book by remember { mutableStateOf(defaults.first) }; var topic by remember { mutableStateOf(defaults.second) }; var page by remember { mutableStateOf("0") }
    var stars by remember { mutableIntStateOf(2) }; var type by remember { mutableStateOf("other") }; var drugs by remember { mutableStateOf("") }
    var table by remember { mutableStateOf("") }; var row by remember { mutableStateOf("") }
    var chapter by remember { mutableStateOf("0") }; var chapterTitle by remember { mutableStateOf("") }
    var cells by remember { mutableStateOf("Volume = Normal; Urine sodium = High; Treatment = Fluid restriction") }
    var error by remember { mutableStateOf<String?>(null) }
    McqDialog(onDismissRequest = onDismiss, title = { Text("Add my table row") }, text = {
        Column(Modifier.height(450.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FactOutlinedTextField(book, { book = it }, label = { Text("Book") }, singleLine = true)
            FactOutlinedTextField(topic, { topic = it }, label = { Text("Topic") }, singleLine = true)
            FactOutlinedTextField(page, { page = it.filter(Char::isDigit) }, label = { Text("Page") }, singleLine = true)
            FactOutlinedTextField(table, { table = it }, label = { Text("Table name") }, singleLine = true)
            FactOutlinedTextField(row, { row = it }, label = { Text("Row name") }, singleLine = true)
            FactOutlinedTextField(cells, { cells = it }, label = { Text("Cells: Column = value; Column = value") }, minLines = 3)
            Row { (1..3).forEach { n -> McqTextButton(onClick = { stars = n }) { Text(if (stars == n) "●${"★".repeat(n)}" else "${"★".repeat(n)}") } } }
            FactTypePicker(type, { type = it })
            FactOutlinedTextField(drugs, { drugs = it }, label = { Text("Drugs") }, singleLine = true)
            FactOutlinedTextField(chapter, { chapter = it.filter(Char::isDigit) }, label = { Text("Chapter number (0 = none)") }, singleLine = true)
            FactOutlinedTextField(chapterTitle, { chapterTitle = it }, label = { Text("Chapter title") }, singleLine = true)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }, confirmButton = { McqTextButton(onClick = {
        val hasCell = cells.split(";").any { part -> part.split("=", limit = 2).let { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() } }
        error = when {
            book.isBlank() || topic.isBlank() || table.isBlank() || row.isBlank() -> "Book, topic, table and row are required."
            type !in FACT_TYPE_OPTIONS -> "Choose a valid type."
            chapter.toIntOrNull() == null -> "Chapter must be a non-negative number."
            !hasCell -> "Enter at least one Column = value pair, separated by semicolons."
            else -> null
        }
        if (error == null) onSave(book, topic, page.toIntOrNull() ?: 0, stars, type, drugs, table, row, cells, chapter.toIntOrNull() ?: 0, chapterTitle) { error = it }
    }) { Text("Add row") } },
        dismissButton = { McqTextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun ImageZoomDialog(encoded: String, onDismiss: () -> Unit) {
    val bitmap = remember(encoded) { runCatching { val bytes = Base64.getMimeDecoder().decode(encoded); BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull() }
    McqDialog(onDismissRequest = onDismiss, confirmButton = { McqTextButton(onClick = onDismiss) { Text("Close") } }, text = { bitmap?.let { Image(it, "Fact image", Modifier.fillMaxWidth()) } ?: Text("Could not display image.") })
}
