package com.studytracker.residency.ui.today

import android.content.Context
import android.net.Uri
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DeckCardSnapshot
import com.studytracker.residency.work.StudyPlanSurfaceUpdater
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads the current AnkiDroid collection locally and publishes one consistent snapshot
 * to Today, the widget and the quiet notification. Returns false only when the connected
 * AnkiDroid provider does not expose its per-card last-review timestamp.
 */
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
    val today = LocalDate.now()
    val zone = ZoneId.systemDefault()
    val dayStart = today.atStartOfDay(zone).toEpochSecond()
    val nextDayStart = today.plusDays(1).atStartOfDay(zone).toEpochSecond()
    val selectedSubjects = DailyGoalPreferencesStore.load(context).compensationSubjects
        .map { it.trim().lowercase() }.toSet()
    val subjectByDeck = DailyGoalPreferencesStore.loadDeckMappings(context)
    val excludedSubjects = currentBookSubjects.map { it.trim().lowercase() }.toSet()
    val achievementCardIds = linkedSetOf<Long>()
    val currentlySuspendedCompensationIds = linkedSetOf<Long>()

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

            val subject = subjectByDeck[deckId]?.trim()?.lowercase()
            val belongsToSelectedPool = subject != null && subject in selectedSubjects
            if (belongsToSelectedPool) {
                // Keep the suspension baseline for every selected book, including today's
                // book-linked books, so changing the active book cannot create false credits.
                if (queueValue == -1) currentlySuspendedCompensationIds += id
                if (subject !in excludedSubjects) {
                    if (lastReview >= 0 && !cards.isNull(lastReview)) {
                        val reviewedAt = cards.getLong(lastReview)
                        if (reviewedAt >= dayStart && reviewedAt < nextDayStart) achievementCardIds += id
                    }
                    // Cards suspended by Round's confirmed preview are credited on the day
                    // the suspension is applied, even if their first review was earlier.
                    if (id in additionallySuspendedCardIds && queueValue == -1) achievementCardIds += id
                }
            }
        }
    }

    val snapshot = deckNames.map { (id, name) ->
        val row = counts[id] ?: Counts()
        DeckCardSnapshot(id, name, row.total, row.kept, row.suspended, row.reviewed)
    }
    DailyGoalPreferencesStore.saveDeckSnapshot(context.applicationContext, snapshot)
    DailyGoalPreferencesStore.recordCompensationAchievement(
        context.applicationContext, today, achievementCardIds, currentlySuspendedCompensationIds
    )
    StudyPlanSurfaceUpdater.refreshNow(context.applicationContext)
    return reviewTimestampAvailable
}
