package com.studytracker.residency.ui.today

import android.content.Context
import android.net.Uri
import com.studytracker.residency.domain.AnkiDay
import com.studytracker.residency.domain.AnkiReviewForecast
import com.studytracker.residency.domain.CompensationCredit
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DeckCardSnapshot
import com.studytracker.residency.work.StudyPlanSurfaceUpdater
import java.time.ZoneId

/**
 * Capture Anki's green review workload, not its red learning queue. Anki's is:due search
 * includes both review and learning cards, so exclude is:learn. For late-open recovery,
 * rated:1 is:review includes answered review cards (including reviews that lapsed into
 * relearning) but excludes first-time learning cards. All provider queries are read-only.
 */
private const val DAILY_ANKI_REVIEW_FILTER_VERSION = 3

internal fun refreshDailyAnkiReviewGoal(context: Context) {
    val resolver = context.contentResolver
    val cardsUri = Uri.parse("content://com.ichi2.anki.flashcards/cards")
    val today = DailyGoalPreferencesStore.ankiToday(context)
    val prefs = context.getSharedPreferences("daily_goal_preferences", Context.MODE_PRIVATE)

    // Version 3: the baseline is no longer grown after capture, excludes cards first learned
    // today, and follows Anki's day rollover. Rebuild today's baseline once under those rules.
    if (prefs.getInt("anki_review_goal_filter_version", 0) != DAILY_ANKI_REVIEW_FILTER_VERSION) {
        prefs.edit()
            .remove("anki_review_goal_date")
            .remove("anki_review_goal_card_ids")
            .putBoolean("anki_review_goal_captured", false)
            .putInt("anki_review_goal_filter_version", DAILY_ANKI_REVIEW_FILTER_VERSION)
            .apply()
    }

    val existingBaseline = DailyGoalPreferencesStore.loadAnkiReviewBaseline(context, today)
    val dueNow = queryCardIds(resolver, cardsUri, "is:due -is:learn")
    val reviewedToday = queryCardIds(resolver, cardsUri, "rated:1 is:review")
    // Cards first answered today can graduate to review type within the day, but they were
    // never part of this morning's due reviews. Null when this AnkiDroid cannot run the search.
    val introducedToday = runCatching { queryCardIds(resolver, cardsUri, "introduced:1") }.getOrNull()

    // If Round was first opened after studying, recover from the green reviews still due
    // plus distinct review-type cards answered today. The search excludes first-time learning
    // cards, so studying new cards cannot inflate this daily review objective.
    val baseline = com.studytracker.residency.domain.DailyGoalEngine.recoverDailyReviewBaseline(
        existingBaseline, dueNow, reviewedToday, introducedToday
    )
    DailyGoalPreferencesStore.saveAnkiReviewProgress(context, today, baseline, reviewedToday)
}

private fun queryCardIds(
    resolver: android.content.ContentResolver,
    cardsUri: Uri,
    ankiSearch: String
): Set<Long> {
    val ids = linkedSetOf<Long>()
    resolver.query(cardsUri, arrayOf("_id"), ankiSearch, null, null)
        ?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow("_id")
            while (cursor.moveToNext()) ids += cursor.getLong(idColumn)
        } ?: throw IllegalStateException("AnkiDroid did not return card data for $ankiSearch.")
    return ids
}

/** Count the scheduled due cards for each future Anki day without reading card rows into memory. */
private fun queryCardCount(
    resolver: android.content.ContentResolver,
    cardsUri: Uri,
    ankiSearch: String
): Int = resolver.query(cardsUri, arrayOf("_id"), ankiSearch, null, null)
    ?.use { it.count }
    ?: throw IllegalStateException("AnkiDroid did not return card data for $ankiSearch.")

internal fun refreshAnkiReviewForecast(context: Context) {
    val date = DailyGoalPreferencesStore.ankiToday(context)
    try {
        val resolver = context.contentResolver
        val cardsUri = Uri.parse("content://com.ichi2.anki.flashcards/cards")
        // prop:due=N is Anki's own relative scheduler-day search. It includes review
        // cards and interday learning/relearning cards, but not new cards or intraday steps.
        // Suspended and buried cards are explicitly excluded. Negative due days are backlog.
        val counts = (1..AnkiReviewForecast.FORECAST_DAYS).associateWith { day ->
            queryCardCount(resolver, cardsUri, "prop:due=$day -is:suspended -is:buried")
        }
        val backlog = queryCardCount(
            resolver, cardsUri, "prop:due<=-1 -is:suspended -is:buried"
        )
        DailyGoalPreferencesStore.saveAnkiForecast(
            context,
            AnkiReviewForecast.fromCounts(date, counts, backlog, System.currentTimeMillis())
        )
    } catch (e: Exception) {
        // Keep the rest of the Anki snapshot usable if an older provider lacks this search.
        DailyGoalPreferencesStore.saveAnkiForecast(
            context,
            AnkiReviewForecast(
                date = date.toString(),
                dailyCounts = emptyList(),
                backlog = 0,
                refreshedAtMillis = 0L,
                error = e.message ?: "AnkiDroid could not calculate the review forecast."
            )
        )
        android.util.Log.w("AnkiSnapshot", "Future review forecast refresh failed", e)
    }
}

/**
 * Reads the current AnkiDroid collection locally and publishes one consistent snapshot
 * to Today, the widget and the quiet notification. Returns false only when the connected
 * AnkiDroid provider does not expose its per-card last-review timestamp.
 */
/** Bump to discard compensation credit that was recorded under an older counting rule. */
private const val COMPENSATION_ACHIEVEMENT_RULES_VERSION = 2

private fun resetCompensationAchievementIfRulesChanged(context: Context) {
    val prefs = context.getSharedPreferences("daily_goal_preferences", Context.MODE_PRIVATE)
    if (prefs.getInt("compensation_achievement_rules_version", 0) != COMPENSATION_ACHIEVEMENT_RULES_VERSION) {
        // Today's stored IDs were recorded with the old rule and include due reviews.
        prefs.edit()
            .remove("compensation_achievement_date")
            .remove("compensation_achievement_card_ids")
            .putInt("compensation_achievement_rules_version", COMPENSATION_ACHIEVEMENT_RULES_VERSION)
            .apply()
    }
}

internal suspend fun refreshAnkiSnapshot(
    context: Context,
    currentBookSubjects: Set<String> = emptySet(),
    additionallySuspendedCardIds: Set<Long> = emptySet()
): Boolean {
    val resolver = context.contentResolver
    val deckNames = linkedMapOf<Long, String>()
    val decksUri = Uri.parse("content://com.ichi2.anki.flashcards/decks")
    resolver.query(decksUri, arrayOf("deck_id", "deck_name"), null, null, null)
        ?.use { cursor ->
            val id = cursor.getColumnIndexOrThrow("deck_id")
            val name = cursor.getColumnIndexOrThrow("deck_name")
            while (cursor.moveToNext()) deckNames[cursor.getLong(id)] = cursor.getString(name)
        } ?: throw IllegalStateException("AnkiDroid did not return deck data.")

    data class Counts(var total: Int = 0, var kept: Int = 0, var suspended: Int = 0, var reviewed: Int = 0)
    val counts = mutableMapOf<Long, Counts>()
    val cardsUri = Uri.parse("content://com.ichi2.anki.flashcards/cards")
    // Anki's day, not the calendar day: it rolls over at the configured hour (4 AM by default),
    // matching what introduced:1 / rated:1 / is:due use.
    val rolloverHour = DailyGoalPreferencesStore.loadAnkiRolloverHour(context)
    val today = DailyGoalPreferencesStore.ankiToday(context)
    val zone = ZoneId.systemDefault()
    val dayStart = AnkiDay.startEpochSecond(today, zone, rolloverHour)
    val nextDayStart = AnkiDay.endEpochSecond(today, zone, rolloverHour)
    val selectedSubjects = DailyGoalPreferencesStore.load(context).compensationSubjects
        .map { it.trim().lowercase() }.toSet()
    val subjectByDeck = DailyGoalPreferencesStore.loadDeckMappings(context)
    val excludedSubjects = currentBookSubjects.map { it.trim().lowercase() }.toSet()
    val achievementCardIds = linkedSetOf<Long>()
    val currentlySuspendedCardIds = linkedSetOf<Long>()
    val eligibleSuspendedCompensationIds = linkedSetOf<Long>()
    val reviewedTodayPoolIds = linkedSetOf<Long>()
    resetCompensationAchievementIfRulesChanged(context.applicationContext)

    val reviewColumns = arrayOf("_id", "deck_id", "reps", "queue", "last_review_time_secs")
    var reviewTimestampAvailable = true
    val cursor = try {
        resolver.query(cardsUri, reviewColumns, null, null, null)
    } catch (_: IllegalArgumentException) {
        reviewTimestampAvailable = false
        resolver.query(cardsUri, reviewColumns.dropLast(1).toTypedArray(), null, null, null)
    } catch (_: Exception) {
        reviewTimestampAvailable = false
        resolver.query(cardsUri, reviewColumns.dropLast(1).toTypedArray(), null, null, null)
    } ?: throw IllegalStateException("AnkiDroid did not return card data.")

    cursor.use { cards ->
        val cardId = cards.getColumnIndexOrThrow("_id")
        val deck = cards.getColumnIndexOrThrow("deck_id")
        val reps = cards.getColumnIndexOrThrow("reps")
        val queue = cards.getColumnIndexOrThrow("queue")
        val lastReview = cards.getColumnIndex("last_review_time_secs")
        if (lastReview < 0) reviewTimestampAvailable = false
        while (cards.moveToNext()) {
            val id = cards.getLong(cardId)
            val deckId = cards.getLong(deck)
            val repetitionCount = cards.getLong(reps)
            val queueValue = cards.getInt(queue)
            val row = counts.getOrPut(deckId) { Counts() }
            row.total++
            val hasBeenReviewed = repetitionCount > 0L
            if (hasBeenReviewed) row.reviewed++
            when {
                queueValue == -1 -> row.suspended++
                hasBeenReviewed -> row.kept++
            }

            if (queueValue == -1) currentlySuspendedCardIds += id
            val subject = subjectByDeck[deckId]?.trim()?.lowercase()
            if (subject != null && subject in selectedSubjects && subject !in excludedSubjects) {
                if (queueValue == -1) eligibleSuspendedCompensationIds += id
                if (lastReview >= 0 && !cards.isNull(lastReview)) {
                    val reviewedAt = cards.getLong(lastReview)
                    if (reviewedAt >= dayStart && reviewedAt < nextDayStart) reviewedTodayPoolIds += id
                }
                // Cards suspended by Round's confirmed preview are credited on the day
                // the suspension is applied, even if their first review was earlier.
                if (id in additionallySuspendedCardIds && queueValue == -1) achievementCardIds += id
            }
        }
    }

    // Compensation credit is for first-time study only. Anki's introduced:1 search returns cards
    // answered for the first time today; due reviews of already-studied cards are excluded. If
    // this AnkiDroid cannot run that search, fall back to excluding today's due-review list.
    val introducedToday = runCatching { queryCardIds(resolver, cardsUri, "introduced:1") }.getOrNull()
    val dueReviewBaseline = DailyGoalPreferencesStore
        .loadAnkiReviewBaseline(context.applicationContext, today).orEmpty()
    achievementCardIds += CompensationCredit.firstStudyIds(
        reviewedToday = reviewedTodayPoolIds,
        introducedToday = introducedToday,
        dueReviewBaseline = dueReviewBaseline
    )

    val snapshot = deckNames.map { (id, name) ->
        val row = counts[id] ?: Counts()
        DeckCardSnapshot(id, name, row.total, row.kept, row.suspended, row.reviewed)
    }
    DailyGoalPreferencesStore.saveDeckSnapshot(context.applicationContext, snapshot)
    DailyGoalPreferencesStore.recordCompensationAchievement(
        context.applicationContext, today, achievementCardIds,
        currentlySuspendedCardIds, eligibleSuspendedCompensationIds
    )
    StudyPlanSurfaceUpdater.refreshNow(context.applicationContext)
    // Keep this separate from the collection snapshot: it captures green reviews only,
    // while completion intersects the baseline with today's answered review-type cards.
    runCatching { refreshDailyAnkiReviewGoal(context.applicationContext) }
        .onFailure { android.util.Log.w("AnkiSnapshot", "Daily review goal refresh failed", it) }
    refreshAnkiReviewForecast(context.applicationContext)
    return reviewTimestampAvailable
}
