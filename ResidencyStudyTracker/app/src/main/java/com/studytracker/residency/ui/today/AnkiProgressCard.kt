package com.studytracker.residency.ui.today

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ANKI_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
private val ANKI_CARDS_URI: Uri = Uri.parse("content://com.ichi2.anki.flashcards/cards")
private val ANKI_DECKS_URI: Uri = Uri.parse("content://com.ichi2.anki.flashcards/decks")

private data class AnkiDeckCounts(
    val deckId: Long,
    val deckName: String,
    val newCards: Int,
    val studiedAndKept: Int
)

private sealed interface AnkiPanelState {
    data object NotConnected : AnkiPanelState
    data object PermissionDenied : AnkiPanelState
    data class Ready(val decks: List<AnkiDeckCounts>) : AnkiPanelState
    data class Failed(val message: String) : AnkiPanelState
}

private fun readAnkiDeckCounts(context: Context): List<AnkiDeckCounts> {
    // Resolve deck IDs to their full names (including parent::subdeck path).
    val deckNames = mutableMapOf<Long, String>()
    val decksCursor = context.contentResolver.query(
        ANKI_DECKS_URI,
        arrayOf("deck_id", "deck_name"),
        null,
        null,
        null
    ) ?: throw IllegalStateException("AnkiDroid did not return deck data.")

    decksCursor.use { cursor ->
        val idColumn = cursor.getColumnIndexOrThrow("deck_id")
        val nameColumn = cursor.getColumnIndexOrThrow("deck_name")
        while (cursor.moveToNext()) {
            deckNames[cursor.getLong(idColumn)] = cursor.getString(nameColumn)
        }
    }

    val mutableCounts = mutableMapOf<Long, Pair<Int, Int>>()
    val cardsCursor = context.contentResolver.query(
        ANKI_CARDS_URI,
        arrayOf("_id", "deck_id", "reps", "queue"),
        null,
        null,
        null
    ) ?: throw IllegalStateException("AnkiDroid did not return card data.")

    cardsCursor.use { cursor ->
        val deckIdColumn = cursor.getColumnIndexOrThrow("deck_id")
        val repsColumn = cursor.getColumnIndexOrThrow("reps")
        val queueColumn = cursor.getColumnIndexOrThrow("queue")

        while (cursor.moveToNext()) {
            val queue = cursor.getInt(queueColumn)
            if (queue == -1) continue // Suspended cards are excluded.

            val deckId = cursor.getLong(deckIdColumn)
            val reps = cursor.getLong(repsColumn)
            val previous = mutableCounts[deckId] ?: (0 to 0)
            mutableCounts[deckId] = if (reps == 0L) {
                (previous.first + 1) to previous.second
            } else {
                previous.first to (previous.second + 1)
            }
        }
    }

    // Show each child deck separately, including decks whose cards are all suspended.
    // The top-level parent deck is intentionally omitted: this panel is a subdeck breakdown.
    return deckNames
        .filter { (_, name) -> "::" in name }
        .map { (deckId, name) ->
            val counts = mutableCounts[deckId] ?: (0 to 0)
            AnkiDeckCounts(
                deckId = deckId,
                deckName = name.substringAfterLast("::"),
                newCards = counts.first,
                studiedAndKept = counts.second
            )
        }
        .sortedBy { it.deckName.lowercase() }
}

@Composable
internal fun AnkiProgressCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var panelState by remember { mutableStateOf<AnkiPanelState>(AnkiPanelState.NotConnected) }
    var loading by remember { mutableStateOf(false) }

    val refresh: () -> Unit = {
        if (context.checkSelfPermission(ANKI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            panelState = AnkiPanelState.NotConnected
        } else {
            loading = true
            scope.launch {
                panelState = try {
                    val decks = withContext(Dispatchers.IO) { readAnkiDeckCounts(context) }
                    AnkiPanelState.Ready(decks)
                } catch (e: SecurityException) {
                    AnkiPanelState.PermissionDenied
                } catch (e: Exception) {
                    AnkiPanelState.Failed(
                        "Could not read AnkiDroid. Check that AnkiDroid is installed, its API is enabled, and it supports card queries."
                    )
                } finally {
                    loading = false
                }
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) refresh() else panelState = AnkiPanelState.PermissionDenied
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                context.checkSelfPermission(ANKI_PERMISSION) == PackageManager.PERMISSION_GRANTED
            ) {
                refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Anki progress by subdeck")
        when (val state = panelState) {
            is AnkiPanelState.Ready -> {
                if (state.decks.isEmpty()) {
                    Text("No cards found in your Anki decks.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    state.decks.forEach { deck ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(deck.deckName, style = MaterialTheme.typography.titleSmall)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatChip("New", deck.newCards.toString(), Modifier.weight(1f))
                                StatChip("Studied & kept", deck.studiedAndKept.toString(), Modifier.weight(1f))
                            }
                        }
                    }
                    Text(
                        "Suspended cards are excluded. Counts refresh when you return to this screen.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            AnkiPanelState.NotConnected -> Text(
                "Connect to your local AnkiDroid collection to show counts for each subdeck.",
                style = MaterialTheme.typography.bodyMedium
            )
            AnkiPanelState.PermissionDenied -> Text(
                "Anki access was not granted. Allow the AnkiDroid database permission to read these counts.",
                style = MaterialTheme.typography.bodyMedium
            )
            is AnkiPanelState.Failed -> Text(state.message, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = {
                if (context.checkSelfPermission(ANKI_PERMISSION) == PackageManager.PERMISSION_GRANTED) {
                    refresh()
                } else {
                    permissionLauncher.launch(ANKI_PERMISSION)
                }
            },
            enabled = !loading
        ) {
            if (loading) {
                CircularProgressIndicator()
            } else {
                Text(if (panelState is AnkiPanelState.Ready) "Refresh from Anki" else "Connect AnkiDroid")
            }
        }
    }
}
