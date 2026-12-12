package com.studytracker.residency.ui.anki

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.text.Html
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.studytracker.residency.ResidencyApp
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DeckCardSnapshot
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import com.studytracker.residency.ui.components.ThinProgressBar
import com.studytracker.residency.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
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
private val NOTES_URI = Uri.parse("content://com.ichi2.anki.flashcards/notes")
private val SCHEDULE_URI = Uri.parse("content://com.ichi2.anki.flashcards/schedule")
private const val DAUGHTER_DECK = "The Daughter"
private const val EASY_CARD_SEARCH = """deck:"The Daughter" -is:new -is:suspended prop:reps=1"""

private data class DeckProgress(
    val id: Long,
    val name: String,
    val newCards: Int,
    val studied: Int,
    val reviewed: Int,
    val suspended: Int,
    val totalCards: Int
)
private data class AnkiData(val decks: List<DeckProgress>)
private data class ParentCard(
    val cardId: Long,
    val noteId: Long,
    val ordinal: Int,
    val questionPreview: String
)
internal data class RepeatedCardPreview(
    val cardId: Long,
    val questionPreview: String,
    val repetitions: Int
)
internal data class RepeatedCardDeckSummary(
    val deckName: String,
    val cards: List<RepeatedCardPreview>
) {
    val cardCount: Int get() = cards.size
}
private data class EasyCardCandidate(
    val cardId: Long,
    val noteId: Long,
    val cardOrd: Int,
    val deckName: String,
    val questionPreview: String,
    val studiedAtSeconds: Long
)
internal data class EasyCardPreviewGroup(
    val deckName: String,
    val cardCount: Int,
    val firstStudiedAtSeconds: Long,
    val lastStudiedAtSeconds: Long
)
internal data class EasyCardSuspensionPreview(
    val cardIds: Set<Long>,
    val groups: List<EasyCardPreviewGroup>,
    val repeatedCardsByDeck: List<RepeatedCardDeckSummary> = emptyList()
) {
    val totalCards: Int get() = cardIds.size
}
private data class SuspendResult(val suspended: Int, val skipped: Int)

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
    val reviewedCounts = mutableMapOf<Long, Int>()
    val totals = mutableMapOf<Long, Int>()
    context.contentResolver.query(CARDS_URI, arrayOf("deck_id", "reps", "queue"), null, null, null)
        ?.use { c ->
            val deck = c.getColumnIndexOrThrow("deck_id")
            val reps = c.getColumnIndexOrThrow("reps")
            val queue = c.getColumnIndexOrThrow("queue")
            while (c.moveToNext()) {
                val id = c.getLong(deck)
                totals[id] = (totals[id] ?: 0) + 1
                if (c.getLong(reps) > 0L) reviewedCounts[id] = (reviewedCounts[id] ?: 0) + 1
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
        DeckProgress(
            id, name, count.first, count.second, reviewedCounts[id] ?: 0,
            suspendedCounts[id] ?: 0, totals[id] ?: 0
        )
    }.sortedBy { it.name.lowercase() })
}

private fun readParentDeckCards(context: Context, parentDeckId: Long): List<ParentCard> {
    val projection = arrayOf("_id", "note_id", "ord", "deck_id", "question")
    val cursor = context.contentResolver.query(CARDS_URI, projection, null, null, null)
        ?: throw IllegalStateException("AnkiDroid did not return parent-deck cards.")
    val cards = mutableListOf<ParentCard>()
    cursor.use { c ->
        val cardId = c.getColumnIndexOrThrow("_id")
        val noteId = c.getColumnIndexOrThrow("note_id")
        val ordinal = c.getColumnIndexOrThrow("ord")
        val deckId = c.getColumnIndexOrThrow("deck_id")
        val question = c.getColumnIndexOrThrow("question")
        while (c.moveToNext()) {
            if (c.getLong(deckId) != parentDeckId) continue
            val preview = Html.fromHtml(
                c.getString(question).orEmpty(), Html.FROM_HTML_MODE_COMPACT
            ).toString().replace(Regex("\\s+"), " ").trim().take(180)
            cards += ParentCard(
                c.getLong(cardId), c.getLong(noteId), c.getInt(ordinal),
                preview.ifBlank { "(No text preview available)" }
            )
        }
    }
    return cards.sortedBy { it.cardId }
}

private fun readRepeatedCards(
    context: Context,
    data: AnkiData
): List<RepeatedCardDeckSummary> {
    val deckNames = data.decks.associate { it.id to it.name }
    val projection = arrayOf("_id", "deck_id", "reps", "question")
    val cursor = context.contentResolver.query(CARDS_URI, projection, null, null, null)
        ?: throw IllegalStateException("AnkiDroid did not return card data for the repetition preview.")
    val groups = linkedMapOf<String, MutableList<RepeatedCardPreview>>()
    cursor.use { c ->
        val cardId = c.getColumnIndexOrThrow("_id")
        val deckId = c.getColumnIndexOrThrow("deck_id")
        val reps = c.getColumnIndexOrThrow("reps")
        val question = c.getColumnIndexOrThrow("question")
        while (c.moveToNext()) {
            val repetitionCount = c.getInt(reps)
            if (repetitionCount <= 1) continue
            val deckName = deckNames[c.getLong(deckId)] ?: continue
            if (deckName != DAUGHTER_DECK && !deckName.startsWith("$DAUGHTER_DECK::")) continue
            val preview = Html.fromHtml(
                c.getString(question).orEmpty(), Html.FROM_HTML_MODE_COMPACT
            ).toString().replace(Regex("\\s+"), " ").trim().take(140)
            groups.getOrPut(deckName) { mutableListOf() } += RepeatedCardPreview(
                c.getLong(cardId),
                preview.ifBlank { "(No text preview available)" },
                repetitionCount
            )
        }
    }
    return groups.map { (deckName, cards) ->
        RepeatedCardDeckSummary(deckName, cards.sortedBy { it.cardId })
    }.sortedBy { it.deckName.lowercase() }
}

/** Move one card through AnkiDroid's supported note-scoped Card update endpoint. */
private fun moveParentCardToSubdeck(context: Context, card: ParentCard, destinationDeckId: Long) {
    val noteUri = Uri.withAppendedPath(NOTES_URI, card.noteId.toString())
    val cardsUri = Uri.withAppendedPath(noteUri, "cards")
    val cardUri = Uri.withAppendedPath(cardsUri, card.ordinal.toString())
    val values = ContentValues().apply { put("deck_id", destinationDeckId) }
    val updated = context.contentResolver.update(cardUri, values, null, null)
    if (updated <= 0) throw IllegalStateException("AnkiDroid did not move this card.")
}

private fun findEasyCards(context: Context, data: AnkiData): List<EasyCardCandidate> {
    val deckNames = data.decks.associate { it.id to it.name }
    if (deckNames.values.none { it == DAUGHTER_DECK || it.startsWith("$DAUGHTER_DECK::") }) {
        throw IllegalStateException("The Daughter deck was not found in AnkiDroid.")
    }
    val projection = arrayOf("_id", "note_id", "ord", "deck_id", "reps", "queue", "question", "last_review_time_secs")
    val cursor = context.contentResolver.query(
        CARDS_URI, projection, EASY_CARD_SEARCH, null, null
    ) ?: throw IllegalStateException("AnkiDroid did not return the easy-card search results.")
    val matches = mutableListOf<EasyCardCandidate>()
    cursor.use { c ->
        val cardId = c.getColumnIndexOrThrow("_id")
        val noteId = c.getColumnIndexOrThrow("note_id")
        val ord = c.getColumnIndexOrThrow("ord")
        val deckId = c.getColumnIndexOrThrow("deck_id")
        val reps = c.getColumnIndexOrThrow("reps")
        val queue = c.getColumnIndexOrThrow("queue")
        val question = c.getColumnIndexOrThrow("question")
        val studiedAt = c.getColumnIndexOrThrow("last_review_time_secs")
        while (c.moveToNext()) {
            val name = deckNames[c.getLong(deckId)] ?: continue
            val repetitionCount = c.getInt(reps)
            val queueValue = c.getInt(queue)
            // Re-check the essential conditions locally; never act on an unexpected provider row.
            if (repetitionCount != 1 || queueValue == -1) continue
            if (name != DAUGHTER_DECK && !name.startsWith("$DAUGHTER_DECK::")) continue
            // Only include cards with a real recorded first-study time. Unknown timestamps
            // are deliberately excluded from suspension rather than guessed.
            if (c.isNull(studiedAt) || c.getLong(studiedAt) <= 0L) continue
            val plainQuestion = Html.fromHtml(
                c.getString(question).orEmpty(),
                Html.FROM_HTML_MODE_COMPACT
            ).toString().replace(Regex("\\s+"), " ").trim().take(180)
            matches += EasyCardCandidate(
                c.getLong(cardId), c.getLong(noteId), c.getInt(ord), name,
                plainQuestion.ifBlank { "(No text preview available)" },
                c.getLong(studiedAt)
            )
        }
    }
    return matches.sortedWith(compareBy<EasyCardCandidate> { it.deckName.lowercase() }.thenBy { it.cardId })
}

private fun suspendEasyCards(context: Context, selectedCardIds: Set<Long>): SuspendResult {
    // Re-run the exact search immediately before writing. Cards that changed since preview are skipped.
    val latestCollection = readAnkiData(context)
    val stillEligible = findEasyCards(context, latestCollection)
        .filter { it.cardId in selectedCardIds }
    var suspended = 0
    stillEligible.forEach { card ->
        try {
            // Re-read this exact note/card immediately before the write, guarding against changes
            // made after the fresh collection search (including moving the card to another deck).
            val noteUri = Uri.withAppendedPath(NOTES_URI, card.noteId.toString())
            val cardsUri = Uri.withAppendedPath(noteUri, "cards")
            val cardUri = Uri.withAppendedPath(cardsUri, card.cardOrd.toString())
            val stillMatches = context.contentResolver.query(
                cardUri, arrayOf("_id", "deck_id", "reps", "queue", "last_review_time_secs"), null, null, null
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    false
                } else {
                    val currentDeckName = latestCollection.decks.firstOrNull {
                        it.id == cursor.getLong(cursor.getColumnIndexOrThrow("deck_id"))
                    }?.name
                    cursor.getLong(cursor.getColumnIndexOrThrow("_id")) == card.cardId &&
                        cursor.getInt(cursor.getColumnIndexOrThrow("reps")) == 1 &&
                        cursor.getInt(cursor.getColumnIndexOrThrow("queue")) != -1 &&
                        !cursor.isNull(cursor.getColumnIndexOrThrow("last_review_time_secs")) &&
                        cursor.getLong(cursor.getColumnIndexOrThrow("last_review_time_secs")) == card.studiedAtSeconds &&
                        currentDeckName == card.deckName
                }
            } ?: false
            if (!stillMatches) return@forEach

            val values = ContentValues().apply {
                put("note_id", card.noteId)
                put("ord", card.cardOrd)
                put("suspended", 1)
            }
            val updated = context.contentResolver.update(SCHEDULE_URI, values, null, null)
            if (updated > 0) suspended++
        } catch (_: Exception) {
            // Keep processing the remaining confirmed cards; the final count reports this one as skipped.
        }
    }
    return SuspendResult(suspended, selectedCardIds.size - suspended)
}

/**
 * Shared entry points for the single Today refresh action. The preview count is only
 * informational; suspension always performs a fresh search and revalidates each card.
 */
internal fun previewEasyCardsForSuspension(context: Context): EasyCardSuspensionPreview {
    val latestCollection = readAnkiData(context)
    val matches = findEasyCards(context, latestCollection)
    val groups = matches.groupBy { it.deckName }.map { (deckName, cards) ->
        EasyCardPreviewGroup(
            deckName = deckName,
            cardCount = cards.size,
            firstStudiedAtSeconds = cards.minOf { it.studiedAtSeconds },
            lastStudiedAtSeconds = cards.maxOf { it.studiedAtSeconds }
        )
    }.sortedBy { it.deckName.lowercase() }
    val repeated = readRepeatedCards(context, latestCollection)
    return EasyCardSuspensionPreview(matches.map { it.cardId }.toSet(), groups, repeated)
}

internal fun suspendPreviewedEasyCards(
    context: Context,
    selectedCardIds: Set<Long>
): Pair<Int, Int> {
    val result = suspendEasyCards(context, selectedCardIds)
    return result.suspended to result.skipped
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
            latest.optInt("reviewed", latest.optInt("studied")), latest.optInt("suspended"),
            latest.optInt("total")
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
            .put("studied", deck.studied).put("suspended", deck.suspended)
            .put("total", deck.totalCards))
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
fun AnkiScreen(
    onOpenSettings: () -> Unit,
    onOpenTimerSettings: () -> Unit,
    settingsOnly: Boolean = false,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var sortExpanded by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(prefs.getString("deck_progress_sort", "BOOK_FORWARD") ?: "BOOK_FORWARD") }
    var bookOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        bookOrder = runCatching { (context.applicationContext as? ResidencyApp)?.container?.repo?.config?.first()?.subjects?.map { it.name }.orEmpty() }.getOrDefault(emptyList())
    }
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
    var easyCards by remember { mutableStateOf<List<EasyCardCandidate>>(emptyList()) }
    var selectedEasyCardIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showEasyPreview by remember { mutableStateOf(false) }
    var showSuspendConfirm by remember { mutableStateOf(false) }
    var easyActionLoading by remember { mutableStateOf(false) }
    var easyActionNote by remember { mutableStateOf<String?>(null) }
    var assignmentParent by remember { mutableStateOf<DeckProgress?>(null) }
    var assignmentTargets by remember { mutableStateOf<List<DeckProgress>>(emptyList()) }
    var parentCards by remember { mutableStateOf<List<ParentCard>>(emptyList()) }
    var assignmentLoading by remember { mutableStateOf(false) }
    var assignmentError by remember { mutableStateOf<String?>(null) }
    var expandedAssignmentCardId by remember { mutableStateOf<Long?>(null) }
    var showMappingDialog by remember { mutableStateOf(false) }
    var mappingDraft by remember { mutableStateOf(DailyGoalPreferencesStore.loadDeckMappings(context)) }
    var availableBookNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var bookAliases by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    val findEasyCardsAction: () -> Unit = {
        if (context.checkSelfPermission(ANKI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            state = ScreenState.Denied
        } else if (!easyActionLoading && !loading) {
            easyActionLoading = true
            easyActionNote = null
            scope.launch {
                try {
                    val found = withContext(Dispatchers.IO) {
                        val latest = readAnkiData(context)
                        findEasyCards(context, latest)
                    }
                    easyCards = found
                    selectedEasyCardIds = found.map { it.cardId }.toSet()
                    showEasyPreview = true
                } catch (e: Exception) {
                    easyActionNote = e.message ?: "Could not safely search for easy cards."
                } finally {
                    easyActionLoading = false
                }
            }
        }
    }

    val refresh: () -> Unit = {
        if (context.checkSelfPermission(ANKI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            state = ScreenState.NotConnected
        } else {
            loading = true
            scope.launch {
                state = try {
                    val data = withContext(Dispatchers.IO) { readAnkiData(context) }
                    DailyGoalPreferencesStore.saveDeckSnapshot(context, data.decks.map { DeckCardSnapshot(it.id, it.name, it.totalCards, it.studied, it.suspended, it.reviewed) })
                    AnkiDataCache.data = data
                    availableDecks = data.decks
                    val planConfig = (context.applicationContext as? ResidencyApp)?.container?.repo?.config?.first()
                    if (planConfig != null) {
                        availableBookNames = planConfig.subjects.map { it.name }
                        bookAliases = planConfig.aliases
                        val leaves = data.decks.filterNot { deck ->
                            data.decks.any { it.name.startsWith("${deck.name}::") }
                        }
                        val existing = DailyGoalPreferencesStore.loadDeckMappings(context)
                        val inferred = leaves.mapNotNull { deck ->
                            if (existing[deck.id].isNullOrBlank()) {
                                AnkiDeckBookMatcher.inferBook(deck.name, availableBookNames, bookAliases)
                                    ?.let { deck.id to it }
                            } else null
                        }.toMap()
                        if (inferred.isNotEmpty()) {
                            DailyGoalPreferencesStore.saveDeckMappings(context, existing + inferred)
                        }
                    }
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

    ResponsiveContent {
        AppTopBar(title = if (settingsOnly) "Anki settings" else "Anki",
            onOpenSettings = if (settingsOnly) null else onOpenSettings,
            onBack = if (settingsOnly) onBack else null)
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
                            OutlinedButton(onClick = {
                                availableDecks = (state as ScreenState.Ready).data.decks
                                scope.launch {
                                    val planConfig = (context.applicationContext as? ResidencyApp)?.container?.repo?.config?.first()
                                    availableBookNames = planConfig?.subjects?.map { it.name }.orEmpty()
                                    bookAliases = planConfig?.aliases.orEmpty()
                                    val leaves = availableDecks.filterNot { deck ->
                                        availableDecks.any { it.name.startsWith("${deck.name}::") }
                                    }
                                    val existing = DailyGoalPreferencesStore.loadDeckMappings(context)
                                    val inferred = leaves.mapNotNull { deck ->
                                        if (existing[deck.id].isNullOrBlank()) {
                                            AnkiDeckBookMatcher.inferBook(deck.name, availableBookNames, bookAliases)
                                                ?.let { deck.id to it }
                                        } else null
                                    }.toMap()
                                    mappingDraft = existing + inferred
                                    if (inferred.isNotEmpty()) {
                                        DailyGoalPreferencesStore.saveDeckMappings(context, mappingDraft)
                                    }
                                    showMappingDialog = true
                                }
                            }) { Text("Review deck → book mapping") }
                        }
                    }
                    when (val current = state) {
                        ScreenState.NotConnected -> Text("Connect to AnkiDroid to read your collection locally. No AnkiWeb or internet connection is used.")
                        ScreenState.Denied -> Text("AnkiDroid database permission was not granted.")
                        is ScreenState.Failed -> Text(current.message)
                        is ScreenState.Ready -> {
                            if (!settingsOnly) {
                            val chosen = selectedDecks(current.data, selectedIds)
                            // Parent decks with direct cards stay visible as an explicit unassigned bucket.
                            // This prevents those cards from disappearing from totals while the user sorts them.
                            val parentDecks = chosen.filter { deck ->
                                current.data.decks.any { it.name.startsWith("${deck.name}::") } &&
                                    deck.totalCards > 0
                            }
                            val visibleDecks = chosen.filter { deck ->
                                val hasChildren = current.data.decks.any { it.name.startsWith("${deck.name}::") }
                                !hasChildren || deck.totalCards > 0
                            }.filter { it.totalCards > 0 }
                            if (selectedIds.isEmpty()) {
                                Text("No decks selected yet. Choose one or more decks to begin.")
                            } else if (visibleDecks.isEmpty()) {
                                Text("The selected decks are no longer available. Choose your subdecks again.")
                            } else {
                                val newTotal = visibleDecks.sumOf { it.newCards }
                                val studiedTotal = visibleDecks.sumOf { it.studied }
                                val allTotal = visibleDecks.sumOf { it.totalCards }
                                val keptPercent = if (allTotal > 0) studiedTotal * 100.0 / allTotal else 0.0
                                val startedSubjects = visibleDecks.filter {
                                    it !in parentDecks && it.totalCards > 0 && it.studied > 0
                                }
                                val averageKeptPerStartedSubject =
                                    if (startedSubjects.isNotEmpty()) {
                                        startedSubjects.sumOf { it.studied }.toDouble() / startedSubjects.size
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

                                if (parentDecks.isNotEmpty()) {
                                    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SectionHeader("Unassigned parent-deck cards")
                                        Text(
                                            "Cards stored directly in a parent deck are not yet assigned to a subject subdeck. Assign each card below; moved cards will immediately leave this list.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalAppColors.current.muted
                                        )
                                        parentDecks.forEach { parent ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(parent.name, style = MaterialTheme.typography.labelLarge)
                                                    Text("${parent.totalCards} unassigned card(s)", style = MaterialTheme.typography.bodySmall)
                                                }
                                                OutlinedButton(onClick = {
                                                    assignmentParent = parent
                                                    assignmentTargets = current.data.decks
                                                        .filter { it.name.startsWith("${parent.name}::") }
                                                        .sortedBy { it.name.lowercase() }
                                                    assignmentError = null
                                                    assignmentLoading = true
                                                    scope.launch {
                                                        try {
                                                            parentCards = withContext(Dispatchers.IO) {
                                                                readParentDeckCards(context, parent.id)
                                                            }
                                                        } catch (e: Exception) {
                                                            assignmentError = e.message ?: "Could not read parent-deck cards."
                                                        } finally {
                                                            assignmentLoading = false
                                                        }
                                                    }
                                                }) { Text("Assign cards") }
                                            }
                                        }
                                    }
                                }

                                val deckBookOrder = DailyGoalPreferencesStore.loadDeckMappings(context)
                                val sortedDecks = when (sortMode) {
                                    "BOOK_REVERSE" -> visibleDecks.sortedWith(compareBy<DeckProgress> {
                                        bookOrder.indexOf(deckBookOrder[it.id]).let { i -> if (i < 0) 1 else 0 }
                                    }.thenByDescending { bookOrder.indexOf(deckBookOrder[it.id]) }.thenBy { it.name })
                                    "PROGRESS_ASC" -> visibleDecks.sortedBy { if (it.totalCards > 0) (it.studied + it.suspended).toDouble() / it.totalCards else 0.0 }
                                    "PROGRESS_DESC" -> visibleDecks.sortedByDescending { if (it.totalCards > 0) (it.studied + it.suspended).toDouble() / it.totalCards else 0.0 }
                                    else -> visibleDecks.sortedWith(compareBy<DeckProgress> {
                                        bookOrder.indexOf(deckBookOrder[it.id]).let { i -> if (i < 0) Int.MAX_VALUE else i }
                                    }.thenBy { it.name })
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Sort progress", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Box {
                                        OutlinedButton(onClick = { sortExpanded = true }) {
                                            Text(when (sortMode) {
                                                "BOOK_REVERSE" -> "Book order ↓"
                                                "PROGRESS_ASC" -> "Progress ↑"
                                                "PROGRESS_DESC" -> "Progress ↓"
                                                else -> "Book order ↑"
                                            })
                                        }
                                        DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                                            listOf(
                                                "BOOK_FORWARD" to "Book order (first to last)",
                                                "BOOK_REVERSE" to "Book order (last to first)",
                                                "PROGRESS_ASC" to "Progress (lowest first)",
                                                "PROGRESS_DESC" to "Progress (highest first)"
                                            ).forEach { (value, label) ->
                                                DropdownMenuItem(text = { Text(label) }, onClick = {
                                                    sortMode = value
                                                    prefs.edit().putString("deck_progress_sort", value).apply()
                                                    sortExpanded = false
                                                })
                                            }
                                        }
                                    }
                                }
                                if (separateSubdecks) {
                                    sortedDecks.forEach { deck ->
                                        AppCard(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            val isUnassignedParent = deck in parentDecks
                                            Text(
                                                if (isUnassignedParent) "Unassigned · ${deck.name}" else deck.name,
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            if (isUnassignedParent) {
                                                Text("These cards still belong to the parent deck.", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.muted)
                                                OutlinedButton(onClick = {
                                                    assignmentParent = deck
                                                    assignmentTargets = current.data.decks
                                                        .filter { it.name.startsWith("${deck.name}::") }
                                                        .sortedBy { it.name.lowercase() }
                                                    assignmentError = null
                                                    assignmentLoading = true
                                                    scope.launch {
                                                        try {
                                                            parentCards = withContext(Dispatchers.IO) {
                                                                readParentDeckCards(context, deck.id)
                                                            }
                                                        } catch (e: Exception) {
                                                            assignmentError = e.message ?: "Could not read parent-deck cards."
                                                        } finally {
                                                            assignmentLoading = false
                                                        }
                                                    }
                                                }) { Text("Assign to subdecks") }
                                            }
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
                                    Text("${visibleDecks.size} subdeck(s) shown", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            Text("Suspended cards are excluded. The saved snapshot appears immediately; tap Refresh to read the latest counts from AnkiDroid.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text("Deck statistics are shown on the Anki tab. Manage deck selection and mappings here.", style = MaterialTheme.typography.bodySmall)
                                val settingsParents = selectedDecks(current.data, selectedIds).filter { deck ->
                                    current.data.decks.any { it.name.startsWith("${deck.name}::") } &&
                                        deck.totalCards > 0
                                }
                                if (settingsParents.isNotEmpty()) {
                                    SectionHeader("Unassigned parent-deck cards")
                                    Text(
                                        "Choose Assign cards to decide which subject subdeck each parent-level card belongs to.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.muted
                                    )
                                    settingsParents.forEach { parent ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(parent.name, style = MaterialTheme.typography.labelLarge)
                                                Text("${parent.totalCards} unassigned card(s)", style = MaterialTheme.typography.bodySmall)
                                            }
                                            OutlinedButton(onClick = {
                                                assignmentParent = parent
                                                assignmentTargets = current.data.decks
                                                    .filter { it.name.startsWith("${parent.name}::") }
                                                    .sortedBy { it.name.lowercase() }
                                                assignmentError = null
                                                assignmentLoading = true
                                                scope.launch {
                                                    try {
                                                        parentCards = withContext(Dispatchers.IO) {
                                                            readParentDeckCards(context, parent.id)
                                                        }
                                                    } catch (e: Exception) {
                                                        assignmentError = e.message ?: "Could not read parent-deck cards."
                                                    } finally {
                                                        assignmentLoading = false
                                                    }
                                                }
                                            }) { Text("Assign cards") }
                                        }
                                    }
                                }
                            }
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
            item {
                AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader("Timer")
                    Text(
                        "Timer settings are kept here, out of the way of your Anki progress. Start or stop the timer from Today.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.muted
                    )
                    OutlinedButton(onClick = onOpenTimerSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Open timer settings")
                    }
                }
            }
        }
    }

    if (assignmentParent != null) {
        val parent = assignmentParent!!
        AlertDialog(
            onDismissRequest = {
                if (!assignmentLoading) {
                    assignmentParent = null
                    parentCards = emptyList()
                    expandedAssignmentCardId = null
                }
            },
            title = { Text("Assign cards · ${parent.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Choose the correct subdeck for each card. Moving a card changes its deck in AnkiDroid; it does not edit the card or its review history.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (assignmentLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Loading / updating cards…")
                        }
                    }
                    assignmentError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    if (assignmentTargets.isEmpty()) {
                        Text("This parent deck has no subdecks to assign cards to.")
                    } else if (!assignmentLoading && parentCards.isEmpty()) {
                        Text("All cards in this parent deck have been assigned.")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(parentCards, key = { it.cardId }) { card ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(card.questionPreview, style = MaterialTheme.typography.bodySmall)
                                    Box {
                                        OutlinedButton(
                                            enabled = !assignmentLoading,
                                            onClick = { expandedAssignmentCardId = card.cardId }
                                        ) { Text("Choose subdeck") }
                                        DropdownMenu(
                                            expanded = expandedAssignmentCardId == card.cardId,
                                            onDismissRequest = { expandedAssignmentCardId = null }
                                        ) {
                                            assignmentTargets.forEach { target ->
                                                DropdownMenuItem(
                                                    text = { Text(target.name.removePrefix("${parent.name}::")) },
                                                    onClick = {
                                                        expandedAssignmentCardId = null
                                                        assignmentLoading = true
                                                        assignmentError = null
                                                        scope.launch {
                                                            try {
                                                                withContext(Dispatchers.IO) {
                                                                    moveParentCardToSubdeck(context, card, target.id)
                                                                }
                                                                val refreshed = withContext(Dispatchers.IO) { readAnkiData(context) }
                                                                DailyGoalPreferencesStore.saveDeckSnapshot(
                                                                    context,
                                                                    refreshed.decks.map {
                                                                        DeckCardSnapshot(it.id, it.name, it.totalCards, it.studied, it.suspended, it.reviewed)
                                                                    }
                                                                )
                                                                AnkiDataCache.data = refreshed
                                                                availableDecks = refreshed.decks
                                                                state = ScreenState.Ready(refreshed)
                                                                snapshotNote = saveDailySnapshot(prefs, refreshed, selectedIds)
                                                                parentCards = withContext(Dispatchers.IO) {
                                                                    readParentDeckCards(context, parent.id)
                                                                }
                                                                assignmentParent = refreshed.decks.firstOrNull { it.id == parent.id } ?: parent
                                                            } catch (e: Exception) {
                                                                assignmentError = e.message ?: "Could not move this card."
                                                            } finally {
                                                                assignmentLoading = false
                                                            }
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    assignmentParent = null
                    parentCards = emptyList()
                    expandedAssignmentCardId = null
                }) { Text("Done") }
            }
        )
    }

    if (showMappingDialog) {
        val leafDecks = availableDecks.filterNot { deck ->
            availableDecks.any { it.name.startsWith("${deck.name}::") }
        }
        val invalidMappings = leafDecks.mapNotNull { deck ->
            val value = mappingDraft[deck.id].orEmpty().trim()
            if (value.isNotEmpty() &&
                AnkiDeckBookMatcher.resolveBookName(value, availableBookNames, bookAliases) == null
            ) deck to value else null
        }
        val unmatchedDecks = leafDecks.filter { mappingDraft[it.id].isNullOrBlank() }
        AlertDialog(
            onDismissRequest = { showMappingDialog = false },
            title = { Text("Review Anki deck → book mapping") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Round has matched deck names to your configured books automatically where the naming is clear. Check each suggestion. You can leave unrelated decks blank.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (availableBookNames.isEmpty()) {
                        Text(
                            "No configured books were found. Add your books in Settings → Subjects before mapping.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        Text(
                            "${leafDecks.size - unmatchedDecks.size} of ${leafDecks.size} leaf decks mapped · ${unmatchedDecks.size} unmatched",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(leafDecks, key = { it.id }) { deck ->
                            val value = mappingDraft[deck.id].orEmpty()
                            val invalid = value.isNotBlank() &&
                                AnkiDeckBookMatcher.resolveBookName(value, availableBookNames, bookAliases) == null
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(deck.name, style = MaterialTheme.typography.labelMedium)
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = { next ->
                                        mappingDraft = mappingDraft.toMutableMap().apply {
                                            if (next.isBlank()) remove(deck.id) else put(deck.id, next)
                                        }
                                    },
                                    label = { Text("Configured book name") },
                                    singleLine = true,
                                    isError = invalid,
                                    supportingText = if (invalid) {
                                        { Text("No book named “$value” exists in Settings → Subjects.") }
                                    } else {
                                        { Text("Use one of: ${availableBookNames.joinToString(", ")}") }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    if (invalidMappings.isNotEmpty()) {
                        Text(
                            "${invalidMappings.size} invalid mapping(s). Correct or clear them before saving.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = availableBookNames.isNotEmpty() && invalidMappings.isEmpty(),
                    onClick = {
                        val validIds = leafDecks.map { it.id }.toSet()
                        val canonical = mappingDraft.filterKeys { it in validIds }.mapNotNull { (id, value) ->
                            AnkiDeckBookMatcher.resolveBookName(value, availableBookNames, bookAliases)
                                ?.let { id to it }
                        }.toMap()
                        DailyGoalPreferencesStore.saveDeckMappings(context, canonical)
                        mappingDraft = canonical
                        showMappingDialog = false
                    }
                ) { Text("Save verified mappings") }
            },
            dismissButton = {
                TextButton(onClick = { showMappingDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showEasyPreview) {
        AlertDialog(
            onDismissRequest = { showEasyPreview = false },
            title = { Text("Review easy cards") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${easyCards.size} cards match the rule in The Daughter and its subdecks.")
                    Text(
                        "Only checked cards will be considered. Each one will be checked again before suspension.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (easyCards.isEmpty()) {
                        Text("No unsuspended cards currently match: prop:reps=1.")
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(easyCards, key = { it.cardId }) { card ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Checkbox(
                                        checked = card.cardId in selectedEasyCardIds,
                                        onCheckedChange = { checked ->
                                            selectedEasyCardIds = if (checked) {
                                                selectedEasyCardIds + card.cardId
                                            } else {
                                                selectedEasyCardIds - card.cardId
                                            }
                                        }
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(card.deckName, style = MaterialTheme.typography.labelMedium)
                                        Text(card.questionPreview, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    Text("${selectedEasyCardIds.size} selected", style = MaterialTheme.typography.labelMedium)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = selectedEasyCardIds.isNotEmpty(),
                    onClick = {
                        showEasyPreview = false
                        showSuspendConfirm = true
                    }
                ) { Text("Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showEasyPreview = false }) { Text("Cancel") }
            }
        )
    }

    if (showSuspendConfirm) {
        val countToSuspend = selectedEasyCardIds.size
        AlertDialog(
            onDismissRequest = { showSuspendConfirm = false },
            title = { Text("Confirm suspension") },
            text = {
                Text(
                    "Suspend exactly $countToSuspend selected cards? Rounds will re-check that each card still has exactly 1 repetition and is not already suspended. Cards that no longer match will be skipped."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idsToSuspend = selectedEasyCardIds
                        showSuspendConfirm = false
                        easyActionLoading = true
                        easyActionNote = null
                        scope.launch {
                            var result: SuspendResult? = null
                            try {
                                result = withContext(Dispatchers.IO) {
                                    suspendEasyCards(context, idsToSuspend)
                                }
                                val refreshed = withContext(Dispatchers.IO) { readAnkiData(context) }
                                DailyGoalPreferencesStore.saveDeckSnapshot(context, refreshed.decks.map { DeckCardSnapshot(it.id, it.name, it.totalCards, it.studied, it.suspended) })
                                AnkiDataCache.data = refreshed
                                availableDecks = refreshed.decks
                                state = ScreenState.Ready(refreshed)
                                snapshotNote = saveDailySnapshot(prefs, refreshed, selectedIds)
                                easyActionNote =
                                    "Suspended ${result.suspended} card(s); ${result.skipped} skipped or not applied."
                            } catch (e: Exception) {
                                easyActionNote = if (result == null) {
                                    "No suspension was confirmed: ${e.message ?: "AnkiDroid operation failed"}"
                                } else {
                                    "Suspended ${result.suspended} card(s), but the refresh failed. Reopen Anki and refresh to verify the counts."
                                }
                            } finally {
                                easyActionLoading = false
                            }
                        }
                    }
                ) { Text("Suspend $countToSuspend cards") }
            },
            dismissButton = {
                TextButton(onClick = { showSuspendConfirm = false }) { Text("Go back") }
            }
        )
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
