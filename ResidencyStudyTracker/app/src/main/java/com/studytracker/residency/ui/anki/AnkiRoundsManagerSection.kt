package com.studytracker.residency.ui.anki

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.studytracker.residency.pace.AnkiPaceReader
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private const val ROUND_MANAGER_PREFS = "anki_progress_preferences"
private const val ROUND_MANAGER_GROUPS = "round_manager_group_by_deck_id"
private const val ROUND_MANAGER_ROUND = "round_manager_display_round"
private const val ROUND_MANAGER_SNAPSHOT = "round_manager_snapshot"
private val ROUND_MANAGER_CARDS_URI = Uri.parse("content://com.ichi2.anki.flashcards/cards")
private val ROUND_MANAGER_DECKS_URI = Uri.parse("content://com.ichi2.anki.flashcards/decks")
private const val ROUND_MANAGER_PARENT = "The Daughter"

private val roundManagerRefreshScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
private val roundManagerRefreshing = MutableStateFlow(false)
private val roundManagerMessage = MutableStateFlow<String?>(null)

private data class RoundManagerDeck(
    val id: Long,
    val name: String,
    val counts: AnkiRoundDeckCounts
)

private fun loadRoundManagerGroups(
    prefs: android.content.SharedPreferences,
    decks: List<RoundManagerDeck>
): Map<Long, AnkiRoundGroup> {
    val result = decodeAnkiRoundGroups(
        prefs.getStringSet(ROUND_MANAGER_GROUPS, emptySet()).orEmpty()
    ).toMutableMap()
    decks.forEach { deck ->
        if (deck.id !in result) result[deck.id] = defaultAnkiRoundGroup(deck.name)
    }
    return result
}

private fun saveRoundManagerGroups(
    prefs: android.content.SharedPreferences,
    groups: Map<Long, AnkiRoundGroup>
) {
    prefs.edit().putStringSet(ROUND_MANAGER_GROUPS, encodeAnkiRoundGroups(groups)).apply()
}

private fun loadRoundManagerSnapshot(prefs: android.content.SharedPreferences): List<RoundManagerDeck> {
    val json = runCatching {
        JSONArray(prefs.getString(ROUND_MANAGER_SNAPSHOT, "[]").orEmpty())
    }.getOrNull() ?: return emptyList()
    return (0 until json.length()).mapNotNull { index ->
        val item = json.optJSONObject(index) ?: return@mapNotNull null
        val id = item.optLong("id", -1L)
        if (id <= 0L) return@mapNotNull null
        val name = item.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val counts = AnkiRoundDeckCounts(
            deckId = id,
            total = item.optInt("total").coerceAtLeast(0),
            suspended = item.optInt("suspended").coerceAtLeast(0),
            newCards = item.optInt("new").coerceAtLeast(0),
            learning = item.optInt("learning").coerceAtLeast(0),
            review = item.optInt("review").coerceAtLeast(0),
            dueToday = item.optInt("dueToday").coerceAtLeast(0)
        )
        RoundManagerDeck(id, name, counts)
    }.sortedBy { it.name.lowercase() }
}

private fun saveRoundManagerSnapshot(
    prefs: android.content.SharedPreferences,
    decks: List<RoundManagerDeck>
) {
    val json = JSONArray()
    decks.forEach { deck ->
        json.put(
            JSONObject()
                .put("id", deck.id)
                .put("name", deck.name)
                .put("total", deck.counts.total)
                .put("suspended", deck.counts.suspended)
                .put("new", deck.counts.newCards)
                .put("learning", deck.counts.learning)
                .put("review", deck.counts.review)
                .put("dueToday", deck.counts.dueToday)
        )
    }
    prefs.edit().putString(ROUND_MANAGER_SNAPSHOT, json.toString()).apply()
}

/**
 * Reads only direct children of The Daughter. Both provider scans run on Dispatchers.IO.
 * No ContentResolver insert/update/delete operation is used by this feature.
 */
private fun readRoundManagerSnapshot(context: Context): List<RoundManagerDeck> {
    val deckNames = linkedMapOf<Long, String>()
    context.contentResolver.query(
        ROUND_MANAGER_DECKS_URI,
        arrayOf("deck_id", "deck_name"),
        null,
        null,
        null
    )?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow("deck_id")
        val nameColumn = cursor.getColumnIndexOrThrow("deck_name")
        while (cursor.moveToNext()) {
            deckNames[cursor.getLong(idColumn)] = cursor.getString(nameColumn)
        }
    } ?: throw IllegalStateException("AnkiDroid did not return deck data.")

    if (deckNames.values.none { it == ROUND_MANAGER_PARENT }) {
        throw IllegalStateException("The Daughter deck was not found.")
    }
    val prefix = "$ROUND_MANAGER_PARENT::"
    val roundDecks = deckNames.filter { (_, name) ->
        name.startsWith(prefix) && name.substringAfter(prefix).isNotBlank() &&
            !name.substringAfter(prefix).contains("::")
    }
    if (roundDecks.size != 27) {
        throw IllegalStateException(
            "Expected 27 direct subdecks under The Daughter, but found ${roundDecks.size}. Check the deck hierarchy in AnkiDroid."
        )
    }

    val dueTodayIds = linkedSetOf<Long>()
    context.contentResolver.query(
        ROUND_MANAGER_CARDS_URI,
        arrayOf("_id"),
        "deck:\"The Daughter\" is:due",
        null,
        null
    )?.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow("_id")
        while (cursor.moveToNext()) dueTodayIds += cursor.getLong(idColumn)
    } ?: throw IllegalStateException("AnkiDroid did not return due-today cards.")

    val rows = ArrayList<AnkiRoundCardRow>(50_000)
    fun scanCards(includeType: Boolean) {
        val projection = if (includeType) arrayOf("_id", "deck_id", "queue", "type")
            else arrayOf("_id", "deck_id", "queue")
        context.contentResolver.query(
            ROUND_MANAGER_CARDS_URI,
            projection,
            "deck:\"The Daughter\"",
            null,
            null
        )?.use { cursor ->
            val cardIdColumn = cursor.getColumnIndexOrThrow("_id")
            val deckIdColumn = cursor.getColumnIndexOrThrow("deck_id")
            val queueColumn = cursor.getColumnIndexOrThrow("queue")
            val typeColumn = if (includeType) cursor.getColumnIndex("type") else -1
            while (cursor.moveToNext()) {
                val deckId = cursor.getLong(deckIdColumn)
                if (deckId !in roundDecks) continue
                rows += AnkiRoundCardRow(
                    deckId = deckId,
                    queue = cursor.getInt(queueColumn),
                    type = if (typeColumn >= 0 && !cursor.isNull(typeColumn)) cursor.getInt(typeColumn) else null,
                    dueToday = cursor.getLong(cardIdColumn) in dueTodayIds
                )
            }
        } ?: throw IllegalStateException("AnkiDroid did not return card data.")
    }

    try {
        scanCards(includeType = true)
    } catch (_: Exception) {
        rows.clear()
        scanCards(includeType = false)
    }

    if (rows.any { it.dueToday && (it.queue == -1 || it.queue == 0) }) {
        throw IllegalStateException(
            "AnkiDroid ignored the \"is:due\" search, so Due today cannot be trusted. Nothing was saved."
        )
    }

    val counts = countAnkiRoundCards(roundDecks.keys, rows)
    return roundDecks.map { (id, name) ->
        RoundManagerDeck(id, name, counts[id] ?: AnkiRoundDeckCounts(id))
    }.sortedBy { it.name.lowercase() }
}

private fun formatRoundPercent(value: Double): String =
    "${"%.1f".format(java.util.Locale.ROOT, value)}%"

@Composable
internal fun AnkiRoundsManagerSection() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(ROUND_MANAGER_PREFS, Context.MODE_PRIVATE) }
    val colors = LocalAppColors.current
    var decks by remember { mutableStateOf(loadRoundManagerSnapshot(prefs)) }
    var groups by remember { mutableStateOf(loadRoundManagerGroups(prefs, decks)) }
    val refreshing by roundManagerRefreshing.collectAsState()
    val refreshMessage by roundManagerMessage.collectAsState()
    LaunchedEffect(refreshing) {
        if (!refreshing) {
            decks = loadRoundManagerSnapshot(prefs)
            groups = loadRoundManagerGroups(prefs, decks)
        }
    }
    var round by remember { mutableStateOf(prefs.getInt(ROUND_MANAGER_ROUND, 1).coerceIn(1, 4)) }
    var roundMenuExpanded by remember { mutableStateOf(false) }
    val message = refreshMessage

    fun persistGroups(next: Map<Long, AnkiRoundGroup>) {
        groups = next
        saveRoundManagerGroups(prefs, next)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    SectionHeader("Anki rounds manager")
                    Text(
                        "Classify the 27 books as Major or Minor. This marker is display-only; Round never changes Anki scheduling.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted
                    )
                }
                Button(
                    enabled = !refreshing,
                    onClick = {
                        if (!AnkiPaceReader.hasPermission(context)) {
                            message = "Connect AnkiDroid in Settings → Anki before refreshing."
                        } else {
                            roundManagerRefreshing.value = true
                            roundManagerMessage.value = null
                            roundManagerRefreshScope.launch {
                                val startedAt = System.nanoTime()
                                try {
                                    val appContext = context.applicationContext
                                    val fresh = readRoundManagerSnapshot(appContext)
                                    val appPrefs = appContext.getSharedPreferences(
                                        ROUND_MANAGER_PREFS,
                                        Context.MODE_PRIVATE
                                    )
                                    saveRoundManagerSnapshot(appPrefs, fresh)
                                    val elapsedSeconds = (System.nanoTime() - startedAt) / 1_000_000_000.0
                                    roundManagerMessage.value = "Updated " + fresh.size + " books in " +
                                        "%.1f".format(java.util.Locale.ROOT, elapsedSeconds) + " s."
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    roundManagerMessage.value = e.message ?: "Could not read AnkiDroid."
                                } finally {
                                    roundManagerRefreshing.value = false
                                }
                            }
                        }
                    }
                ) {
                    if (refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Refresh")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Round marker", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.layout.Box {
                    OutlinedButton(onClick = { roundMenuExpanded = true }) {
                        Text("Round $round / 4")
                    }
                    DropdownMenu(
                        expanded = roundMenuExpanded,
                        onDismissRequest = { roundMenuExpanded = false }
                    ) {
                        (1..4).forEach { value ->
                            DropdownMenuItem(
                                text = { Text("Round $value / 4") },
                                onClick = {
                                    round = value
                                    prefs.edit().putInt(ROUND_MANAGER_ROUND, value).apply()
                                    roundMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted) }
            if (decks.isEmpty()) {
                Text(
                    "No saved rounds snapshot yet. Tap Refresh to read the 27 subdecks under The Daughter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
            }
        }

        if (decks.isNotEmpty()) {
            RoundManagerGroupCard("Major", round, decks.filter { groups[it.id] == AnkiRoundGroup.MAJOR })
            RoundManagerGroupCard("Minor", round, decks.filter { groups[it.id] != AnkiRoundGroup.MAJOR })

            AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader("Books · Major / Minor")
                decks.forEach { deck ->
                    val major = groups[deck.id] == AnkiRoundGroup.MAJOR
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(deck.name.substringAfterLast("::"), style = MaterialTheme.typography.titleSmall)
                            if (isAnkiRoundDeckNotReady(deck.name)) {
                                Text("Not ready yet", style = MaterialTheme.typography.labelSmall, color = colors.muted)
                            }
                            Text(
                                "${deck.counts.total} total · ${deck.counts.suspended} suspended (${formatRoundPercent(deck.counts.suspendedPercent)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted
                            )
                            Text(
                                "New ${deck.counts.newCards} · Learning ${deck.counts.learning} · Review ${deck.counts.review} · Due today ${deck.counts.dueToday}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Switch(
                                checked = major,
                                onCheckedChange = { checked ->
                                    persistGroups(groups + (deck.id to if (checked) AnkiRoundGroup.MAJOR else AnkiRoundGroup.MINOR))
                                }
                            )
                            Text(if (major) "Major" else "Minor", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundManagerGroupCard(
    title: String,
    round: Int,
    decks: List<RoundManagerDeck>
) {
    val colors = LocalAppColors.current
    val total = decks.sumOf { it.counts.total }
    val suspended = decks.sumOf { it.counts.suspended }
    val newCards = decks.sumOf { it.counts.newCards }
    val learning = decks.sumOf { it.counts.learning }
    val review = decks.sumOf { it.counts.review }
    val dueToday = decks.sumOf { it.counts.dueToday }
    val suspendedPercent = if (total == 0) 0.0 else suspended * 100.0 / total
    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("$title · Round $round / 4")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("Total", total.toString(), Modifier.weight(1f))
            StatChip("Suspended", suspended.toString(), Modifier.weight(1f))
            StatChip("Suspended %", formatRoundPercent(suspendedPercent), Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("New", newCards.toString(), Modifier.weight(1f))
            StatChip("Learning", learning.toString(), Modifier.weight(1f))
            StatChip("Review", review.toString(), Modifier.weight(1f))
        }
        StatChip("Due today", dueToday.toString(), Modifier.fillMaxWidth())
        if (decks.isEmpty()) {
            Text("No books assigned to this group yet.", style = MaterialTheme.typography.bodySmall, color = colors.muted)
        }
    }
}
