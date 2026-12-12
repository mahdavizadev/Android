package com.studytracker.residency.ui.settings

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.domain.AnkiBookProgress
import com.studytracker.residency.domain.AnkiDay
import com.studytracker.residency.domain.AnkiReviewForecast
import com.studytracker.residency.domain.DailyGoalSettings
import com.studytracker.residency.domain.DailyTask
import com.studytracker.residency.domain.PlanConfig
import com.studytracker.residency.ui.components.AppCard
import com.studytracker.residency.ui.components.SectionHeader
import com.studytracker.residency.ui.theme.AppText
import com.studytracker.residency.ui.theme.LocalAppColors
import com.studytracker.residency.work.StudyPlanSurfaceUpdater
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.ZonedDateTime

data class DailyCompensationAchievement(val date: String, val count: Int)
data class DailyAnkiReviewAchievement(
    val date: String,
    val target: Int = 0,
    val completed: Int = 0,
    val captured: Boolean = false
)

data class DeckCardSnapshot(
    val id: Long,
    val name: String,
    val total: Int,
    val kept: Int,
    val suspended: Int,
    val reviewed: Int = kept
)

/** Saved collection-wide future due counts and the separate overdue backlog. */

/** Small local store: goal choices, deck mapping and last Anki snapshot stay on-device. */
object DailyGoalPreferencesStore {
    private const val PREFS = "daily_goal_preferences"
    private const val ENABLED = "enabled_tasks"
    private const val COMPENSATION = "compensation_subjects"
    private const val DECK_MAPPINGS = "deck_mappings"
    private const val DECK_SNAPSHOT = "deck_snapshot"
    private const val ACHIEVEMENT_DATE = "compensation_achievement_date"
    private const val ACHIEVEMENT_IDS = "compensation_achievement_card_ids"
    private const val COMPENSATION_SUSPENDED_IDS = "compensation_suspended_card_ids"
    private const val ANKI_REVIEW_DATE = "anki_review_goal_date"
    private const val ANKI_REVIEW_IDS = "anki_review_goal_card_ids"
    private const val ANKI_REVIEW_TARGET = "anki_review_goal_target"
    private const val ANKI_REVIEW_COMPLETED = "anki_review_goal_completed"
    private const val ANKI_REVIEW_CAPTURED = "anki_review_goal_captured"
    private const val ANKI_REVIEW_DEFAULT_APPLIED = "anki_review_goal_default_applied"
    private const val ANKI_ROLLOVER_HOUR = "anki_day_rollover_hour"
    private const val ANKI_REVIEW_CAP = "anki_review_daily_cap"
    private const val ANKI_FORECAST = "anki_review_forecast"
    private const val SEP = "\u001F"
    private val deckSnapshotState = MutableStateFlow<List<DeckCardSnapshot>>(emptyList())
    private val ankiForecastState = MutableStateFlow(AnkiReviewForecast("", emptyList(), 0, 0L))
    @Volatile private var ankiForecastInitialized = false
    @Volatile private var deckSnapshotInitialized = false
    private val settingsState = MutableStateFlow(DailyGoalSettings())
    private val ankiState = MutableStateFlow<List<AnkiBookProgress>>(emptyList())
    private val achievementState = MutableStateFlow(DailyCompensationAchievement("", 0))
    private val ankiReviewAchievementState = MutableStateFlow(DailyAnkiReviewAchievement(""))
    @Volatile private var ankiReviewAchievementInitialized = false
    @Volatile private var achievementInitialized = false
    @Volatile private var settingsInitialized = false
    @Volatile private var ankiInitialized = false

    fun observeDeckSnapshot(context: Context): StateFlow<List<DeckCardSnapshot>> {
        if (!deckSnapshotInitialized) synchronized(this) {
            if (!deckSnapshotInitialized) {
                deckSnapshotState.value = loadDeckSnapshot(context)
                deckSnapshotInitialized = true
            }
        }
        return deckSnapshotState
    }

    fun observeAnkiForecast(context: Context): StateFlow<AnkiReviewForecast> {
        if (!ankiForecastInitialized) synchronized(this) {
            if (!ankiForecastInitialized) {
                ankiForecastState.value = loadAnkiForecast(context)
                ankiForecastInitialized = true
            }
        }
        return ankiForecastState
    }

    private fun loadAnkiForecast(context: Context): AnkiReviewForecast {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(ANKI_FORECAST, null) ?: return AnkiReviewForecast("", emptyList(), 0, 0L)
        return runCatching {
            val json = JSONObject(raw)
            val counts = json.optJSONArray("dailyCounts") ?: JSONArray()
            AnkiReviewForecast(
                date = json.optString("date"),
                dailyCounts = (0 until counts.length()).map { counts.optInt(it).coerceAtLeast(0) },
                backlog = json.optInt("backlog").coerceAtLeast(0),
                refreshedAtMillis = json.optLong("refreshedAtMillis"),
                error = json.optString("error").takeIf { it.isNotBlank() }
            )
        }.getOrDefault(AnkiReviewForecast("", emptyList(), 0, 0L, "Saved forecast could not be read."))
    }

    fun saveAnkiForecast(context: Context, forecast: AnkiReviewForecast) {
        val counts = JSONArray().apply { forecast.dailyCounts.forEach { put(it) } }
        val json = JSONObject()
            .put("date", forecast.date)
            .put("dailyCounts", counts)
            .put("backlog", forecast.backlog)
            .put("refreshedAtMillis", forecast.refreshedAtMillis)
            .put("error", forecast.error.orEmpty())
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(ANKI_FORECAST, json.toString()).apply()
        ankiForecastState.value = forecast
        ankiForecastInitialized = true
    }

    private fun loadDeckSnapshot(context: Context): List<DeckCardSnapshot> {
        val json = runCatching {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(DECK_SNAPSHOT, "[]").orEmpty())
        }.getOrNull() ?: return emptyList()
        return (0 until json.length()).mapNotNull { index ->
            val item = json.optJSONObject(index) ?: return@mapNotNull null
            val total = item.optInt("total").coerceAtLeast(0)
            val kept = item.optInt("kept").coerceAtLeast(0)
            val suspended = item.optInt("suspended").coerceAtLeast(0)
            DeckCardSnapshot(
                id = item.optLong("id"), name = item.optString("name"), total = total,
                kept = kept, suspended = suspended, reviewed = item.optInt("reviewed", kept)
            )
        }.filter { it.name.isNotBlank() }
    }

    fun observeSettings(context: Context): StateFlow<DailyGoalSettings> {
        if (!settingsInitialized) synchronized(this) {
            if (!settingsInitialized) { settingsState.value = load(context); settingsInitialized = true }
        }
        return settingsState
    }

    fun observeAnkiProgress(context: Context): StateFlow<List<AnkiBookProgress>> {
        if (!ankiInitialized) synchronized(this) {
            if (!ankiInitialized) { ankiState.value = loadMappedAnkiProgress(context); ankiInitialized = true }
        }
        return ankiState
    }

    /** Hour at which Anki starts a new study day (Anki's "next day starts at", default 4). */
    fun loadAnkiRolloverHour(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(ANKI_ROLLOVER_HOUR, AnkiDay.DEFAULT_ROLLOVER_HOUR).coerceIn(0, 23)

    fun saveAnkiRolloverHour(context: Context, hour: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(ANKI_ROLLOVER_HOUR, hour.coerceIn(0, 23)).apply()
    }

    /** Anki's "maximum reviews/day"; 0 means no cap. */
    fun loadAnkiReviewCap(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(ANKI_REVIEW_CAP, 0).coerceAtLeast(0)

    fun saveAnkiReviewCap(context: Context, cap: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(ANKI_REVIEW_CAP, cap.coerceAtLeast(0)).apply()
    }

    /** The current Anki study day, which can lag the calendar date until the rollover hour. */
    fun ankiToday(context: Context): LocalDate =
        AnkiDay.today(ZonedDateTime.now(), loadAnkiRolloverHour(context))

    /** Compensation cards already credited in the current Anki day (0 after the rollover). */
    fun compensationCreditedToday(context: Context): Int =
        loadCompensationAchievement(context, ankiToday(context)).count

    fun observeCompensationAchievement(context: Context): StateFlow<DailyCompensationAchievement> {
        if (!achievementInitialized) synchronized(this) {
            if (!achievementInitialized) {
                achievementState.value = loadCompensationAchievement(context, ankiToday(context))
                achievementInitialized = true
            }
        }
        return achievementState
    }

    fun observeAnkiReviewAchievement(context: Context): StateFlow<DailyAnkiReviewAchievement> {
        if (!ankiReviewAchievementInitialized) synchronized(this) {
            if (!ankiReviewAchievementInitialized) {
                ankiReviewAchievementState.value = loadAnkiReviewAchievement(context, ankiToday(context))
                ankiReviewAchievementInitialized = true
            }
        }
        return ankiReviewAchievementState
    }

    private fun loadAnkiReviewAchievement(context: Context, date: LocalDate): DailyAnkiReviewAchievement {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = date.toString()
        val captured = prefs.getString(ANKI_REVIEW_DATE, null) == key &&
            prefs.getBoolean(ANKI_REVIEW_CAPTURED, false)
        return if (captured) DailyAnkiReviewAchievement(
            key,
            prefs.getInt(ANKI_REVIEW_TARGET, 0).coerceAtLeast(0),
            prefs.getInt(ANKI_REVIEW_COMPLETED, 0).coerceAtLeast(0),
            true
        ) else DailyAnkiReviewAchievement(key)
    }

    /** Null means no baseline has been captured for this date; an empty set is a valid zero-card baseline. */
    fun loadAnkiReviewBaseline(context: Context, date: LocalDate): Set<Long>? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(ANKI_REVIEW_DATE, null) != date.toString() ||
            !prefs.getBoolean(ANKI_REVIEW_CAPTURED, false)) return null
        return prefs.getStringSet(ANKI_REVIEW_IDS, emptySet()).orEmpty()
            .mapNotNull { it.toLongOrNull() }.toSet()
    }

    /** The due-card IDs are written only on the first capture of the local calendar day. */
    fun saveAnkiReviewProgress(
        context: Context,
        date: LocalDate,
        baseline: Set<Long>,
        reviewedToday: Set<Long>
    ): DailyAnkiReviewAchievement {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dateKey = date.toString()
        val existing = loadAnkiReviewBaseline(context, date)
        val fixedBaseline = existing ?: baseline.filter { it > 0L }.toSet()
        val rawCompleted = com.studytracker.residency.domain.DailyGoalEngine
            .reviewedDueCardCount(fixedBaseline, reviewedToday)
        // Anki serves at most "maximum reviews/day" cards; without this the target could be
        // larger than anything Anki will ever show. The stored ID set itself stays uncapped.
        val (target, completed) = com.studytracker.residency.domain.DailyGoalEngine
            .applyReviewCap(fixedBaseline.size, rawCompleted, loadAnkiReviewCap(context))
        prefs.edit()
            .putString(ANKI_REVIEW_DATE, dateKey)
            .putStringSet(ANKI_REVIEW_IDS, fixedBaseline.map(Long::toString).toSet())
            .putInt(ANKI_REVIEW_TARGET, target)
            .putInt(ANKI_REVIEW_COMPLETED, completed)
            .putBoolean(ANKI_REVIEW_CAPTURED, true)
            .apply()
        val result = DailyAnkiReviewAchievement(dateKey, target, completed, true)
        ankiReviewAchievementState.value = result
        ankiReviewAchievementInitialized = true
        return result
    }

    private fun loadCompensationAchievement(context: Context, date: LocalDate): DailyCompensationAchievement {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dateKey = date.toString()
        val ids = if (prefs.getString(ACHIEVEMENT_DATE, null) == dateKey) {
            prefs.getStringSet(ACHIEVEMENT_IDS, emptySet()).orEmpty()
        } else emptySet()
        return DailyCompensationAchievement(dateKey, ids.size)
    }

    /**
     * Store distinct card IDs, not refresh counts. Repeated refreshes therefore cannot
     * award the same reviewed/suspended card twice in one local calendar day.
     */
    fun recordCompensationAchievement(
        context: Context,
        date: LocalDate,
        cardIds: Set<Long>,
        currentlySuspendedCardIds: Set<Long>,
        eligibleSuspendedCardIds: Set<Long>
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val dateKey = date.toString()
        val ids = if (prefs.getString(ACHIEVEMENT_DATE, null) == dateKey) {
            prefs.getStringSet(ACHIEVEMENT_IDS, emptySet()).orEmpty().toMutableSet()
        } else mutableSetOf()
        ids.addAll(cardIds.filter { it > 0L }.map(Long::toString))
        val currentSuspended = currentlySuspendedCardIds.map { it.toString() }.toSet()
        val eligibleSuspended = eligibleSuspendedCardIds.map { it.toString() }.toSet()
        val previousSuspended = prefs.getStringSet(COMPENSATION_SUSPENDED_IDS, null)
        if (previousSuspended != null) {
            val newlySuspended = currentSuspended.filter { it !in previousSuspended && it in eligibleSuspended }
            ids.addAll(newlySuspended)
        }
        prefs.edit()
            .putString(ACHIEVEMENT_DATE, dateKey)
            .putStringSet(ACHIEVEMENT_IDS, ids)
            .putStringSet(COMPENSATION_SUSPENDED_IDS, currentSuspended)
            .apply()
        achievementState.value = DailyCompensationAchievement(dateKey, ids.size)
        achievementInitialized = true
    }

    fun load(context: Context): DailyGoalSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(ENABLED, null)
        val enabled = stored?.split(",")
            ?.mapNotNull { runCatching { DailyTask.valueOf(it) }.getOrNull() }
            ?.toMutableSet() ?: mutableSetOf(DailyTask.MAIN_BOOK, DailyTask.ANKI)
        if (!prefs.getBoolean(ANKI_REVIEW_DEFAULT_APPLIED, false)) {
            enabled += DailyTask.ANKI_REVIEWS
            prefs.edit()
                .putString(ENABLED, enabled.joinToString(",") { it.name })
                .putBoolean(ANKI_REVIEW_DEFAULT_APPLIED, true)
                .apply()
        }
        val compensation = prefs.getString(COMPENSATION, "").orEmpty()
            .split(SEP).filter { it.isNotBlank() }
        return DailyGoalSettings(enabled, compensation)
    }

    fun save(context: Context, settings: DailyGoalSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(ENABLED, settings.enabled.joinToString(",") { it.name })
            .putString(COMPENSATION, settings.compensationSubjects.joinToString(SEP))
            .apply()
        settingsState.value = settings
        settingsInitialized = true
        StudyPlanSurfaceUpdater.refresh(context)
    }

    fun loadDeckMappings(context: Context): Map<Long, String> {
        val entries = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(DECK_MAPPINGS, mutableSetOf<String>()).orEmpty()
        return entries.mapNotNull { item ->
            val split = item.split("\t", limit = 2)
            val id = split.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null
            val subject = split.getOrNull(1)?.trim().orEmpty()
            if (subject.isBlank()) null else id to subject
        }.toMap()
    }

    fun saveDeckMappings(context: Context, mappings: Map<Long, String>) {
        val encoded = mappings.mapNotNull { (id, subject) ->
            subject.trim().takeIf { it.isNotBlank() }?.let { "$id\t$it" }
        }.toSet()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(DECK_MAPPINGS, encoded).apply()
        ankiState.value = loadMappedAnkiProgress(context)
        ankiInitialized = true
        StudyPlanSurfaceUpdater.refresh(context)
    }

    fun saveDeckSnapshot(context: Context, decks: List<DeckCardSnapshot>) {
        val json = JSONArray()
        decks.forEach { deck ->
            json.put(JSONObject().put("id", deck.id).put("name", deck.name)
                .put("total", deck.total).put("kept", deck.kept).put("suspended", deck.suspended).put("reviewed", deck.reviewed))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(DECK_SNAPSHOT, json.toString()).apply()
        deckSnapshotState.value = decks
        deckSnapshotInitialized = true
        ankiState.value = loadMappedAnkiProgress(context)
        ankiInitialized = true
        StudyPlanSurfaceUpdater.refresh(context)
    }

    fun loadMappedAnkiProgress(context: Context): List<AnkiBookProgress> {
        val mappings = loadDeckMappings(context)
        if (mappings.isEmpty()) return emptyList()
        val json = runCatching {
            JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(DECK_SNAPSHOT, "[]").orEmpty())
        }.getOrNull() ?: return emptyList()
        data class Counts(var total: Int = 0, var kept: Int = 0, var suspended: Int = 0, var reviewed: Int = 0)
        val counts = linkedMapOf<String, Counts>()
        for (i in 0 until json.length()) {
            val item = json.optJSONObject(i) ?: continue
            val id = item.optLong("id", -1L)
            val subject = mappings[id]?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val row = counts.getOrPut(subject.lowercase()) { Counts() }
            row.total += item.optInt("total").coerceAtLeast(0)
            row.kept += item.optInt("kept").coerceAtLeast(0)
            row.suspended += item.optInt("suspended").coerceAtLeast(0)
            row.reviewed += item.optInt("reviewed", item.optInt("kept")).coerceAtLeast(0)
        }
        return counts.map { (key, value) ->
            val name = mappings.values.firstOrNull { it.equals(key, ignoreCase = true) } ?: key
            AnkiBookProgress(name, value.total, value.kept, value.suspended, value.reviewed)
        }
    }
}

@Composable
fun DailyGoalsSection(config: PlanConfig, container: AppContainer) {
    val colors = LocalAppColors.current
    var settings by remember { mutableStateOf(DailyGoalPreferencesStore.load(container.appContext)) }
    fun update(next: DailyGoalSettings) {
        settings = next
        DailyGoalPreferencesStore.save(container.appContext, next)
    }

    AppCard(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader("Active daily goals")
        Text(
            "Changes apply from today onward. Existing study logs are not rewritten.",
            style = AppText.caption, color = colors.muted
        )
        GoalToggle(
            title = "Main book reading",
            description = "Uses the live page target from your current round.",
            checked = DailyTask.MAIN_BOOK in settings.enabled,
            onCheckedChange = { update(settings.copy(enabled = settings.enabled.toggle(DailyTask.MAIN_BOOK, it))) }
        )
        GoalToggle(
            title = "Anki",
            description = "Combines page-linked cards for the current book with compensation from previously studied books.",
            checked = DailyTask.ANKI in settings.enabled,
            onCheckedChange = { update(settings.copy(enabled = settings.enabled.toggle(DailyTask.ANKI, it))) }
        )
        GoalToggle(
            title = "Anki reviews due today",
            description = "Tracks Anki's green review cards due today. The list is fixed once per Anki day; new cards you learn today never count toward it.",
            checked = DailyTask.ANKI_REVIEWS in settings.enabled,
            onCheckedChange = { update(settings.copy(enabled = settings.enabled.toggle(DailyTask.ANKI_REVIEWS, it))) }
        )
        val futureRound = config.settings.paceRoundId > 1
        GoalToggle(
            title = "Rapid Review",
            description = if (futureRound) "Reserved for a later review round." else "Available after the current first round.",
            checked = DailyTask.RAPID_REVIEW in settings.enabled, enabled = futureRound,
            onCheckedChange = { update(settings.copy(enabled = settings.enabled.toggle(DailyTask.RAPID_REVIEW, it))) }
        )
        GoalToggle(
            title = "Tests",
            description = if (futureRound) "Question-practice target for a later round." else "Available after the current first round.",
            checked = DailyTask.TEST in settings.enabled, enabled = futureRound,
            onCheckedChange = { update(settings.copy(enabled = settings.enabled.toggle(DailyTask.TEST, it))) }
        )
    }

    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Anki day and review limit")
        Text(
            "Anki's day rolls over at its \"next day starts at\" hour (4 by default), not at midnight. " +
                "Set the same hour here so studying after midnight counts for the right day. " +
                "If Anki limits reviews per day, enter that limit so the goal never exceeds it (0 = no limit).",
            style = AppText.caption, color = colors.muted
        )
        var rolloverHour by remember { mutableStateOf(DailyGoalPreferencesStore.loadAnkiRolloverHour(container.appContext)) }
        var reviewCap by remember { mutableStateOf(DailyGoalPreferencesStore.loadAnkiReviewCap(container.appContext)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CommitField("Day starts at (0-23)", rolloverHour.toString(), Modifier.weight(1f)) { text ->
                val v = parseInt(text)
                if (v == null || v !in 0..23) false else {
                    rolloverHour = v
                    DailyGoalPreferencesStore.saveAnkiRolloverHour(container.appContext, v)
                    true
                }
            }
            CommitField("Max reviews/day (0 = none)", reviewCap.toString(), Modifier.weight(1f)) { text ->
                val v = parseInt(text)
                if (v == null || v < 0) false else {
                    reviewCap = v
                    DailyGoalPreferencesStore.saveAnkiReviewCap(container.appContext, v)
                    true
                }
            }
        }
    }

    AppCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader("Anki compensation subjects")
        Text(
            "Select every book whose Anki cards belong to the compensation pool. All cards in these books are counted; kept and suspended cards both count as completed. The current reading book is excluded automatically because its cards are tracked separately.",
            style = MaterialTheme.typography.bodySmall, color = colors.muted
        )
        config.subjects.forEach { subject ->
            val selected = settings.compensationSubjects.any { it.equals(subject.name, ignoreCase = true) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = selected, onCheckedChange = { checked ->
                    val next = if (checked) settings.compensationSubjects + subject.name
                    else settings.compensationSubjects.filterNot { it.equals(subject.name, ignoreCase = true) }
                    update(settings.copy(compensationSubjects = next))
                })
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(subject.name, style = MaterialTheme.typography.bodyMedium)
                    Text("Group ${subject.group.name}", style = AppText.caption, color = colors.muted)
                }
                if (selected) {
                    val position = settings.compensationSubjects.indexOfFirst { it.equals(subject.name, ignoreCase = true) }
                    TextButton(
                        enabled = position > 0,
                        onClick = {
                            val order = settings.compensationSubjects.toMutableList()
                            val value = order.removeAt(position)
                            order.add(position - 1, value)
                            update(settings.copy(compensationSubjects = order))
                        }
                    ) { Text("↑") }
                    TextButton(
                        enabled = position >= 0 && position < settings.compensationSubjects.lastIndex,
                        onClick = {
                            val order = settings.compensationSubjects.toMutableList()
                            val value = order.removeAt(position)
                            order.add(position + 1, value)
                            update(settings.copy(compensationSubjects = order))
                        }
                    ) { Text("↓") }
                }
            }
        }
    }

    val mappings = DailyGoalPreferencesStore.loadDeckMappings(container.appContext)
    val mappedCount = mappings.size
    AppCard {
        SectionHeader("Anki subdeck mapping")
        Text(
            "$mappedCount subdeck(s) mapped. Open the Anki tab → Map subdecks to books to assign each subdeck once.",
            style = AppText.caption, color = colors.muted
        )
    }
}

@Composable
private fun GoalToggle(
    title: String, description: String, checked: Boolean, enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalAppColors.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
        Column(Modifier.weight(1f).padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(description, style = AppText.caption, color = colors.muted)
        }
    }
}

private fun Set<DailyTask>.toggle(task: DailyTask, enabled: Boolean): Set<DailyTask> =
    if (enabled) this + task else this - task
