package com.studytracker.residency.ui.anki

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DeckCardSnapshot
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import com.studytracker.residency.ui.components.ThinProgressBar
import com.studytracker.residency.ui.theme.LocalAppColors

private const val ANKI_STATS_PREFS = "anki_progress_preferences"
private const val ANKI_SELECTED_DECKS = "selected_deck_ids"

@Composable
fun AnkiDashboardScreen(onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val snapshots by DailyGoalPreferencesStore.observeDeckSnapshot(context).collectAsStateWithLifecycle()
    val prefs = remember { context.getSharedPreferences(ANKI_STATS_PREFS, Context.MODE_PRIVATE) }
    var selectedIds by remember {
        mutableStateOf(prefs.getStringSet(ANKI_SELECTED_DECKS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet())
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, prefs) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                selectedIds = prefs.getStringSet(ANKI_SELECTED_DECKS, emptySet())
                    .orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val selectedRoots = snapshots.filter { it.id in selectedIds }.map { it.name }.filter { root ->
        selectedIds.none { id ->
            snapshots.firstOrNull { it.id == id }?.name?.let { other ->
                other != root && root.startsWith("$other::")
            } == true
        }
    }
    val selected = if (selectedRoots.isEmpty()) emptyList() else snapshots.filter { deck ->
        selectedRoots.any { root -> deck.name == root || deck.name.startsWith("$root::") }
    }.filter { deck ->
        !snapshots.any { other -> other.name.startsWith("${deck.name}::") }
    }.sortedBy { it.name.lowercase() }

    val colors = LocalAppColors.current
    ResponsiveContent {
        AppTopBar(title = "Anki", onOpenSettings = onOpenSettings)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selected.isEmpty()) {
                item {
                    AppCard {
                        SectionHeader("Deck statistics")
                        Text(
                            if (snapshots.isEmpty()) "No Anki snapshot yet. Open Settings → Anki to connect AnkiDroid and choose your decks."
                            else "Choose the decks you want to track in Settings → Anki. Your saved snapshot is ready.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.muted
                        )
                    }
                }
            } else {
                val total = selected.sumOf { it.total }
                val kept = selected.sumOf { it.kept }
                val suspended = selected.sumOf { it.suspended }
                val newCards = (total - kept - suspended).coerceAtLeast(0)
                val noLongerNew = (kept + suspended).coerceAtMost(total)
                val keptPercent = if (total > 0) kept * 100.0 / total else 0.0
                item {
                    AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader("Selected collection")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StatChip("Total", total.toString(), Modifier.weight(1f))
                            StatChip("New remaining", newCards.toString(), Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StatChip("Kept", kept.toString(), Modifier.weight(1f))
                            StatChip("Kept / total", "${"%.1f".format(java.util.Locale.ROOT, keptPercent)}%", Modifier.weight(1f))
                        }
                        ThinProgressBar(
                            progress = if (total > 0) noLongerNew.toFloat() / total else 0f,
                            color = colors.ok,
                            height = 10.dp,
                            contentDescription = "Collection progress: $noLongerNew of $total cards are no longer new"
                        )
                        Text("No longer new: $noLongerNew / $total · studied and suspended",
                            style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
                items(selected, key = { it.id }) { deck -> DeckStatsCard(deck) }
            }
        }
    }
}

@Composable
private fun DeckStatsCard(deck: DeckCardSnapshot) {
    val colors = LocalAppColors.current
    val newCards = (deck.total - deck.kept - deck.suspended).coerceAtLeast(0)
    val noLongerNew = (deck.kept + deck.suspended).coerceAtMost(deck.total)
    val keptPercent = if (deck.total > 0) deck.kept * 100.0 / deck.total else 0.0
    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(deck.name, style = MaterialTheme.typography.titleSmall)
        ThinProgressBar(
            progress = if (deck.total > 0) noLongerNew.toFloat() / deck.total else 0f,
            color = colors.ok,
            height = 9.dp,
            contentDescription = "${deck.name}: $noLongerNew of ${deck.total} cards are no longer new"
        )
        Text("No longer new: $noLongerNew / ${deck.total} · ${if (deck.total > 0) "%.1f".format(java.util.Locale.ROOT, noLongerNew * 100.0 / deck.total) else "0.0"}%",
            style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatChip("New", newCards.toString(), Modifier.weight(1f))
            StatChip("Kept", deck.kept.toString(), Modifier.weight(1f))
            StatChip("Kept / total", "${"%.1f".format(java.util.Locale.ROOT, keptPercent)}%", Modifier.weight(1f))
        }
    }
}
