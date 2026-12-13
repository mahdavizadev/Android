package com.studytracker.residency.ui.anki

import com.studytracker.residency.ui.components.Collapsible

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DeckCardSnapshot
import com.studytracker.residency.domain.AnkiReviewForecast
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.AppTopBar
import com.studytracker.residency.ui.components.ResponsiveContent
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.components.StatChip
import com.studytracker.residency.ui.components.ThinProgressBar
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.pace.AnkiPaceReader
import com.studytracker.residency.ui.today.refreshAnkiSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ANKI_STATS_PREFS = "anki_progress_preferences"
private const val ANKI_SELECTED_DECKS = "selected_deck_ids"

@Composable
fun AnkiDashboardScreen(
    onOpenSettings: () -> Unit,
    onAssignParentCards: () -> Unit
) {
    val context = LocalContext.current
    val snapshots by DailyGoalPreferencesStore.observeDeckSnapshot(context).collectAsStateWithLifecycle()
    val forecast by DailyGoalPreferencesStore.observeAnkiForecast(context).collectAsStateWithLifecycle()
    val prefs = remember { context.getSharedPreferences(ANKI_STATS_PREFS, Context.MODE_PRIVATE) }
    var selectedIds by remember {
        mutableStateOf(prefs.getStringSet(ANKI_SELECTED_DECKS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet())
    }
    var sortMode by remember {
        mutableStateOf(prefs.getString("deck_progress_sort", "NAME") ?: "NAME")
    }
    var sortExpanded by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var refreshMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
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
    val selectedUnsorted = if (selectedRoots.isEmpty()) emptyList() else snapshots.filter { deck ->
        selectedRoots.any { root -> deck.name == root || deck.name.startsWith("$root::") }
    }.filter { deck ->
        val hasSubdecks = snapshots.any { other -> other.name.startsWith("${deck.name}::") }
        !hasSubdecks || deck.total > 0
    }
    val selected = when (sortMode) {
        "PROGRESS_ASC" -> selectedUnsorted.sortedBy { if (it.total > 0) (it.kept + it.suspended).toDouble() / it.total else 0.0 }
        "PROGRESS_DESC" -> selectedUnsorted.sortedByDescending { if (it.total > 0) (it.kept + it.suspended).toDouble() / it.total else 0.0 }
        else -> selectedUnsorted.sortedBy { it.name.lowercase() }
    }

    val colors = LocalAppColors.current
    ResponsiveContent {
        AppTopBar(title = "Anki", onOpenSettings = onOpenSettings)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                            Text("Refresh Anki collection", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Read the latest card counts directly from AnkiDroid.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.muted
                            )
                        }
                        Button(
                            enabled = !refreshing,
                            onClick = {
                                if (!AnkiPaceReader.hasPermission(context)) {
                                    refreshMessage = "Connect AnkiDroid in settings to refresh the collection."
                                    onAssignParentCards()
                                } else {
                                    refreshing = true
                                    refreshMessage = null
                                    scope.launch {
                                        try {
                                            val timestampsAvailable = withContext(Dispatchers.IO) {
                                                refreshAnkiSnapshot(context)
                                            }
                                            refreshMessage = if (timestampsAvailable) {
                                                "Anki collection updated."
                                            } else {
                                                "Card counts updated; AnkiDroid did not expose review timestamps."
                                            }
                                        } catch (e: Exception) {
                                            refreshMessage = "Refresh failed: ${e.message ?: "AnkiDroid could not be read."}"
                                        } finally {
                                            refreshing = false
                                        }
                                    }
                                }
                            }
                        ) {
                            if (refreshing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Text("Refresh")
                        }
                    }
                    refreshMessage?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = colors.muted)
                    }
                }
            }
            item { AnkiForecastCard(forecast) }
            item { Collapsible("rounds manager") { AnkiRoundsManagerSection() } }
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
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box {
                            OutlinedButton(onClick = { sortExpanded = true }) {
                                Text(when (sortMode) {
                                    "PROGRESS_ASC" -> "Progress ↑"
                                    "PROGRESS_DESC" -> "Progress ↓"
                                    else -> "Name A–Z"
                                })
                            }
                            DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                                listOf(
                                    "NAME" to "Name (A–Z)",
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
                }
                val total = selected.sumOf { it.total }
                val kept = selected.sumOf { it.kept }
                val suspended = selected.sumOf { it.suspended }
                val newCards = (total - kept - suspended).coerceAtLeast(0)
                val noLongerNew = (kept + suspended).coerceAtMost(total)
                val keptPercent = if (total > 0) kept * 100.0 / total else 0.0
                item {
                    AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader("Selected collection")
                        Collapsible("card counts") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChip("Total", total.toString(), Modifier.weight(1f))
                                StatChip("New remaining", newCards.toString(), Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StatChip("Kept", kept.toString(), Modifier.weight(1f))
                                StatChip("Kept / total", "${"%.1f".format(java.util.Locale.ROOT, keptPercent)}%", Modifier.weight(1f))
                            }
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
                items(selected, key = { it.id }) { deck ->
                    val isUnassignedParent = snapshots.any { other ->
                        other.name.startsWith("${deck.name}::")
                    }
                    DeckStatsCard(deck, isUnassignedParent, onAssignParentCards)
                }
            }
        }
    }
}


@Composable
private fun AnkiForecastCard(forecast: AnkiReviewForecast) {
    val colors = LocalAppColors.current
    AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader("Next 7 days · review load")
        Text(
            "Collection-wide scheduled reviews if you clear each day's due cards. New cards and future answer outcomes are not predicted.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted
        )
        if (forecast.isAvailable) {
            StatChip("Backlog · overdue", forecast.backlog.toString(), Modifier.fillMaxWidth())
            val peak = forecast.dailyCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
            Row(
                modifier = Modifier.fillMaxWidth().height(132.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                forecast.dailyCounts.forEachIndexed { index, count ->
                    androidx.compose.foundation.layout.Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        Text(count.toString(), style = MaterialTheme.typography.labelSmall)
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentAlignment = androidx.compose.ui.Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.58f)
                                    .fillMaxHeight((count.toFloat() / peak).coerceIn(0.04f, 1f))
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp))
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Text("D+${index + 1}", style = MaterialTheme.typography.labelSmall, color = colors.muted)
                    }
                }
            }
            Text(
                "Tomorrow: ${forecast.dailyCounts.firstOrNull() ?: 0} reviews",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            Text(
                forecast.error ?: "Refresh Anki from Today to calculate the forecast.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted
            )
        }
    }
}

@Composable
private fun DeckStatsCard(
    deck: DeckCardSnapshot,
    isUnassignedParent: Boolean,
    onAssignParentCards: () -> Unit
) {
    val colors = LocalAppColors.current
    val newCards = (deck.total - deck.kept - deck.suspended).coerceAtLeast(0)
    val noLongerNew = (deck.kept + deck.suspended).coerceAtMost(deck.total)
    val keptPercent = if (deck.total > 0) deck.kept * 100.0 / deck.total else 0.0
    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (isUnassignedParent) "Unassigned · ${deck.name}" else deck.name,
            style = MaterialTheme.typography.titleSmall
        )
        if (isUnassignedParent) {
            Text(
                "These cards are still stored directly in the parent deck.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted
            )
            OutlinedButton(onClick = onAssignParentCards, modifier = Modifier.fillMaxWidth()) {
                Text("Assign cards to subdecks")
            }
        }
        ThinProgressBar(
            progress = if (deck.total > 0) noLongerNew.toFloat() / deck.total else 0f,
            color = colors.ok,
            height = 9.dp,
            contentDescription = "${deck.name}: $noLongerNew of ${deck.total} cards are no longer new"
        )
        Text("No longer new: $noLongerNew / ${deck.total} · ${if (deck.total > 0) "%.1f".format(java.util.Locale.ROOT, noLongerNew * 100.0 / deck.total) else "0.0"}%",
            style = MaterialTheme.typography.bodySmall, color = colors.muted)
        Collapsible("${deck.name} details") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                StatChip("New", newCards.toString(), Modifier.weight(1f))
                StatChip("Kept", deck.kept.toString(), Modifier.weight(1f))
                StatChip("Kept / total", "${"%.1f".format(java.util.Locale.ROOT, keptPercent)}%", Modifier.weight(1f))
            }
        }
    }
}
