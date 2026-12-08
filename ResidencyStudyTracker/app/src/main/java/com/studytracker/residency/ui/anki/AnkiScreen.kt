package com.studytracker.residency.ui.anki

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import com.studytracker.residency.ui.components.ThinProgressBar
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val ANKI_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
private const val PREFS = "anki_progress_preferences"
private const val KEY_SELECTED = "selected_deck_ids"
private const val KEY_SEPARATE = "separate_subdecks"
private const val KEY_DAILY_HISTORY = "daily_deck_history"
private const val KEY_LAST_REFRESH = "last_refresh_at"
private val CARDS_URI = Uri.parse("content://com.ichi2.anki.flashcards/cards")
private val DECKS_URI = Uri.parse("content://com.ichi2.anki.flashcards/decks")

private data class DeckProgress(val id: Long, val name: String, val newCards: Int, val studied: Int, val suspended: Int, val totalCards: Int)
private data class AnkiData(val decks: List<DeckProgress>)

// Keep the last local snapshot in memory so reopening this tab never starts blank.
private object AnkiDataCache {
    @Volatile var data: AnkiData? = null
}
private sealed interface ScreenState {
    data object NotConnected : ScreenState
    data object Denied : ScreenState
    data class Ready(val data: AnkiData) : ScreenState
    data class Failed(val message: String) : ScreenState
}

private fun readAnkiData(context: Context): AnkiData {
    val names = linkedMapOf<Long, String>()
    context.contentResolver.query(DECKS_URI, arrayOf("deck_id", "deck_name"), null, null, null)
        ?.use { c ->
            val id = c.getColumnIndexOrThrow("deck_id")
            val name = c.getColumnIndexOrThrow("deck_name")
            while (c.moveToNext()) names[c.getLong(id)] = c.getString(name)
        } ?: throw IllegalStateException("AnkiDroid did not return deck data.")

    val counts = mutableMapOf<Long, Pair<Int, Int>>()
    val suspendedCounts = mutableMapOf<Long, Int>()
    val totals = mutableMapOf<Long, Int>()
    context.contentResolver.query(CARDS_URI, arrayOf("deck_id", "reps", "queue"), null, null, null)
        ?.use { c ->
            val deck = c.getColumnIndexOrThrow("deck_id")
            val reps = c.getColumnIndexOrThrow("reps")
            val queue = c.getColumnIndexOrThrow("queue")
            while (c.moveToNext()) {
                val id = c.getLong(deck)
                totals[id] = (totals[id] ?: 0) + 1
                if (c.getInt(queue) == -1) {
                    suspendedCounts[id] = (suspendedCounts[id] ?: 0) + 1
                    continue
                }
                val old = counts[id] ?: (0 to 0)
                counts[id] = if (c.getLong(reps) == 0L) (old.first + 1) to old.second
                    else old.first to (old.second + 1)
            }
        } ?: throw IllegalStateException("AnkiDroid did not return card data.")

    return AnkiData(names.map { (id, name) ->
        val count = counts[id] ?: (0 to 0)
        DeckProgress(id, name, count.first, count.second, suspendedCounts[id] ?: 0, totals[id] ?: 0)
    }.sortedBy { it.name.lowercase() })
}

private fun selectedDecks(data: AnkiData, selectedIds: Set<Long>): List<DeckProgress> {
    val selectedNames = data.decks.filter { it.id in selectedIds }.map { it.name }
    val effectiveNames = selectedNames.filter { name ->
        selectedNames.none { other -> other != name && name.startsWith("${other}::") }
    }
    return data.decks.filter { deck ->
        effectiveNames.any { root -> deck.name == root || deck.name.startsWith("${root}::") }
    }
}

/** Store one daily count per selected deck; retain 30 snapshots per deck. */
private fun loadSavedSnapshot(prefs: android.content.SharedPreferences): AnkiData? {
    val root = runCatching { JSONObject(prefs.getString(KEY_DAILY_HISTORY, "{}").orEmpty()) }
        .getOrNull() ?: return null
    val decks = mutableListOf<DeckProgress>()
    val keys = root.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val id = key.toLongOrNull() ?: continue
        val entries = root.optJSONArray(key) ?: continue
        val latest = (0 until entries.length()).mapNotNull { entries.optJSONObject(it) }
            .maxByOrNull { it.optString("date") } ?: continue
        val name = latest.optString("name").takeIf { it.isNotBlank() } ?: continue
        decks += DeckProgress(
            id, name, latest.optInt("new"), latest.optInt("studied"),
            latest.optInt("suspended"), latest.optInt("total")
        )
    }
    return decks.takeIf { it.isNotEmpty() }?.let { AnkiData(it.sortedBy { d -> d.name.lowercase() }) }
}

/** Store one daily count per selected deck; retain 30 snapshots per deck. */
private fun saveDailySnapshot(
    prefs: android.content.SharedPreferences,
    data: AnkiData,
    selectedIds: Set<Long>
): String {
    val root = runCatching { JSONObject(prefs.getString(KEY_DAILY_HISTORY, "{}").orEmpty()) }
        .getOrElse { JSONObject() }
    val today = java.time.LocalDate.now().toString()
    var delta = 0
    var compared = false
    selectedDecks(data, selectedIds).forEach { deck ->
        val key = deck.id.toString()
        val old = root.optJSONArray(key) ?: JSONArray()
        val previous = (0 until old.length()).mapNotNull { old.optJSONObject(it) }.lastOrNull()
        if (previous != null && previous.optString("date") != today) {
            delta += deck.newCards - previous.optInt("new")
            compared = true
        }
        val next = JSONArray()
        (0 until old.length()).mapNotNull { old.optJSONObject(it) }
            .filter { it.optString("date") != today }.takeLast(29).forEach { next.put(it) }
        next.put(JSONObject().put("date", today).put("name", deck.name).put("new", deck.newCards)
            .put("studied", deck.studied).put("suspended", deck.suspended).put("total", deck.totalCards))
        root.put(key, next)
    }
    val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM · HH:mm"))
    prefs.edit().putString(KEY_DAILY_HISTORY, root.toString()).putString(KEY_LAST_REFRESH, stamp).apply()
    val change = if (!compared) " · daily history started" else when {
        delta < 0 -> " · ${-delta} fewer new cards than the previous snapshot"
        delta > 0 -> " · $delta more new cards than the previous snapshot"
        else -> " · no change in new cards since the previous snapshot"
    }
    return "Snapshot saved $stamp$change"
}

@Composable
fun AnkiScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var state by remember {
        val cached = AnkiDataCache.data ?: loadSavedSnapshot(prefs)?.also { AnkiDataCache.data = it }
        mutableStateOf(cached?.let { ScreenState.Ready(it) } ?: ScreenState.NotConnected)
    }
    var loading by remember { mutableStateOf(false) }
    var showDeckDialog by remember { mutableStateOf(false) }
    var availableDecks by remember { mutableStateOf<List<DeckProgress>>(emptyList()) }
    var selectedIds by remember {
        mutableStateOf(prefs.getStringSet(KEY_SELECTED, mutableSetOf<String>())?.mapNotNull { it.toLongOrNull() }?.toSet() ?: emptySet())
    }
    var separateSubdecks by remember { mutableStateOf(prefs.getBoolean(KEY_SEPARATE, true)) }
    var snapshotNote by remember { mutableStateOf(prefs.getString(KEY_LAST_REFRESH, null)?.let { "Last snapshot $it" }) }

    val refresh: () -> Unit = {
        if (context.checkSelfPermission(ANKI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            state = ScreenState.NotConnected
        } else {
            loading = true
            scope.launch {
                state = try {
                    val data = withContext(Dispatchers.IO) { readAnkiData(context) }
                    AnkiDataCache.data = data
                    availableDecks = data.decks
                    val validIds = selectedIds.intersect(data.decks.map { it.id }.toSet())
                    if (validIds != selectedIds) {
                        selectedIds = validIds
                        prefs.edit().putStringSet(KEY_SELECTED, validIds.map { it.toString() }.toSet()).apply()
                    }
                    if (prefs.getStringSet(KEY_SELECTED, null) == null) showDeckDialog = true
                    snapshotNote = saveDailySnapshot(prefs, data, validIds)
                    ScreenState.Ready(data)
                } catch (e: SecurityException) {
                    ScreenState.Denied
                } catch (e: Exception) {
                    ScreenState.Failed("Could not read AnkiDroid. Check that its API is enabled and database access is allowed.")
                } finally {
                    loading = false
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) refresh() else state = ScreenState.Denied
    }

    DisposableEffect(lifecycleOwner, selectedIds) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                context.checkSelfPermission(ANKI_PERMISSION) == PackageManager.PERMISSION_GRANTED
            ) refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    ResponsiveContent {
        AppTopBar(title = "Anki", onOpenSettings = onOpenSettings)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Collection")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                if (context.checkSelfPermission(ANKI_PERMISSION) == PackageManager.PERMISSION_GRANTED) refresh()
                                else permissionLauncher.launch(ANKI_PERMISSION)
                            },
                            enabled = !loading
                        ) {
                            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text(if (state is ScreenState.Ready) "Refresh" else "Connect AnkiDroid")
                        }
                        if (state is ScreenState.Ready) {
                            OutlinedButton(onClick = { availableDecks = (state as ScreenState.Ready).data.decks; showDeckDialog = true }) {
                                Text("Choose decks")
                            }
                        }
                    }
                    when (val current = state) {
                        ScreenState.NotConnected -> Text("Connect to AnkiDroid to read your collection locally. No AnkiWeb or internet connection is used.")
                        ScreenState.Denied -> Text("AnkiDroid database permission was not granted.")
                        is ScreenState.Failed -> Text(current.message)
                        is ScreenState.Ready -> {
                            val chosen = selectedDecks(current.data, selectedIds)
                            if (selectedIds.isEmpty()) {
                                Text("No decks selected yet. Choose one or more decks to begin.")
                            } else if (chosen.isEmpty()) {
                                Text("The selected decks are no longer available. Choose your decks again.")
                            } else {
                                val newTotal = chosen.sumOf { it.newCards }
                                val studiedTotal = chosen.sumOf { it.studied }
                                val allTotal = chosen.sumOf { it.totalCards }
                                val keptPercent = if (allTotal > 0) studiedTotal * 100.0 / allTotal else 0.0
                                val startedSubjects = chosen.filter {
                                    it.totalCards > 0 && it.studied > 0
                                }
                                val averageKeptPerStartedSubject =
                                    if (startedSubjects.isNotEmpty()) {
                                        studiedTotal.toDouble() / startedSubjects.size
                                    } else null
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StatChip(
                                        "Kept cards",
                                        studiedTotal.toString(),
                                        Modifier.weight(1f)
                                    )
                                    StatChip(
                                        "Kept / all cards",
                                        "${"%.1f".format(java.util.Locale.ROOT, keptPercent)}%",
                                        Modifier.weight(1f)
                                    )
                                }
                                StatChip(
                                    "Average kept per started subject · ${startedSubjects.size} started",
                                    averageKeptPerStartedSubject?.let {
                                        "%.1f".format(java.util.Locale.ROOT, it)
                                    } ?: "—",
                                    Modifier.fillMaxWidth()
                                )
                                snapshotNote?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.muted)
                                }
                                if (separateSubdecks) {
                                    chosen.forEach { deck ->
                                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            Text(deck.name, style = MaterialTheme.typography.titleSmall)
                                            val noLongerNew = deck.studied + deck.suspended
                                            val progress = if (deck.totalCards > 0) noLongerNew.toFloat() / deck.totalCards else 0f
                                            val appColors = LocalAppColors.current
                                            ThinProgressBar(
                                                progress = progress,
                                                color = appColors.ok,
                                                height = 9.dp,
                                                contentDescription = "${deck.name}: $noLongerNew of ${deck.totalCards} cards no longer new"
                                            )
                                            Text(
                                                "No longer new: $noLongerNew / ${deck.totalCards}  ·  ${"%.1f".format(java.util.Locale.ROOT, progress * 100)}%",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = appColors.muted
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                                StatChip("New", deck.newCards.toString(), Modifier.weight(1f))
                                                val pct = if (deck.totalCards > 0) deck.studied * 100.0 / deck.totalCards else 0.0
                                                StatChip(
                                                    "Kept / all (${deck.studied}/${deck.totalCards})",
                                                    "${"%.1f".format(java.util.Locale.ROOT, pct)}%",
                                                    Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        StatChip("New", newTotal.toString(), Modifier.weight(1f))
                                        StatChip("Studied & kept", studiedTotal.toString(), Modifier.weight(1f))
                                    }
                                    Text("${selectedIds.size} selected deck(s)", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text("Suspended cards are excluded. Counts update when you return to this tab or refresh.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (state is ScreenState.Ready && selectedIds.isNotEmpty()) {
                item {
                    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Display")
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = separateSubdecks, onClick = {
                                separateSubdecks = true
                                prefs.edit().putBoolean(KEY_SEPARATE, true).apply()
                            })
                            Text("Separate by subdeck")
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = !separateSubdecks, onClick = {
                                separateSubdecks = false
                                prefs.edit().putBoolean(KEY_SEPARATE, false).apply()
                            })
                            Text("Combined total")
                        }
                    }
                }
            }
        }
    }

    if (showDeckDialog) {
        var draftIds by remember(availableDecks, selectedIds) { mutableStateOf(selectedIds) }
        var draftSeparate by remember(availableDecks, selectedIds) { mutableStateOf(separateSubdecks) }
        AlertDialog(
            onDismissRequest = { if (selectedIds.isNotEmpty()) showDeckDialog = false },
            title = { Text("Choose Anki decks") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Select one or more decks. Selecting a parent includes its subdecks.")
                    Text("Show progress:")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = draftSeparate, onClick = { draftSeparate = true })
                        Text("Separate by subdeck")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !draftSeparate, onClick = { draftSeparate = false })
                        Text("Combined total")
                    }
                    LazyColumn(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        items(availableDecks, key = { it.id }) { deck ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = deck.id in draftIds,
                                    onCheckedChange = { checked ->
                                        draftIds = if (checked) draftIds + deck.id else draftIds - deck.id
                                    }
                                )
                                Text(deck.name, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    selectedIds = draftIds
                    separateSubdecks = draftSeparate
                    prefs.edit()
                        .putStringSet(KEY_SELECTED, draftIds.map { it.toString() }.toSet())
                        .putBoolean(KEY_SEPARATE, draftSeparate)
                        .apply()
                    (state as? ScreenState.Ready)?.let { snapshotNote = saveDailySnapshot(prefs, it.data, draftIds) }
                    showDeckDialog = false
                }) { Text("Save selection") }
            },
            dismissButton = {
                TextButton(onClick = { showDeckDialog = false }) { Text("Cancel") }
            }
        )
    }
}
