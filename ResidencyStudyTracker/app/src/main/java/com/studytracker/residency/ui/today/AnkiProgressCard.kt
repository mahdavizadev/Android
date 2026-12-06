package com.studytracker.residency.ui.today

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.weight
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

private data class AnkiCounts(
    val newCards: Int,
    val studiedAndKept: Int
)

private sealed interface AnkiPanelState {
    data object NotConnected : AnkiPanelState
    data object PermissionDenied : AnkiPanelState
    data class Ready(val counts: AnkiCounts) : AnkiPanelState
    data class Failed(val message: String) : AnkiPanelState
}

private fun readAnkiCounts(context: Context): AnkiCounts {
    val projection = arrayOf("_id", "reps", "queue")
    val cursor = context.contentResolver.query(
        ANKI_CARDS_URI,
        projection,
        null,
        null,
        null
    ) ?: throw IllegalStateException("AnkiDroid did not return card data.")

    cursor.use {
        val repsColumn = it.getColumnIndexOrThrow("reps")
        val queueColumn = it.getColumnIndexOrThrow("queue")
        var newCards = 0
        var studiedAndKept = 0

        while (it.moveToNext()) {
            val queue = it.getInt(queueColumn)
            if (queue == -1) continue // Suspended cards are excluded from both figures.

            val reps = it.getLong(repsColumn)
            if (reps <= 0L) {
                newCards++
            } else {
                studiedAndKept++
            }
        }
        return AnkiCounts(newCards, studiedAndKept)
    }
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
                    val counts = withContext(Dispatchers.IO) { readAnkiCounts(context) }
                    AnkiPanelState.Ready(counts)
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

    AppCard(verticalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.dp(8))) {
        SectionHeader("Anki progress")
        when (val state = panelState) {
            is AnkiPanelState.Ready -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.dp(8))
                ) {
                    StatChip("New cards", state.counts.newCards.toString(), Modifier.weight(1f))
                    StatChip("Studied & kept", state.counts.studiedAndKept.toString(), Modifier.weight(1f))
                }
                Text(
                    "Suspended cards are excluded. Counts refresh when you return to this screen.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            AnkiPanelState.NotConnected -> Text(
                "Connect to your local AnkiDroid collection to show new cards and studied cards you've kept.",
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
