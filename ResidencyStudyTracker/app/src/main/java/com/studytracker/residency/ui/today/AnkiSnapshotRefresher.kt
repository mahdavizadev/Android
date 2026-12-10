package com.studytracker.residency.ui.today

import android.content.Context
import android.net.Uri
import com.studytracker.residency.ui.settings.DailyGoalPreferencesStore
import com.studytracker.residency.ui.settings.DeckCardSnapshot
import com.studytracker.residency.work.StudyPlanSurfaceUpdater

/**
 * Reads the current AnkiDroid collection locally and publishes one consistent snapshot
 * to Today, the widget and the quiet notification.
 */
internal suspend fun refreshAnkiSnapshot(context: Context) {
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
    resolver.query(cardsUri, arrayOf("deck_id", "reps", "queue"), null, null, null)
        ?.use { cursor ->
            val deck = cursor.getColumnIndexOrThrow("deck_id")
            val reps = cursor.getColumnIndexOrThrow("reps")
            val queue = cursor.getColumnIndexOrThrow("queue")
            while (cursor.moveToNext()) {
                val id = cursor.getLong(deck)
                val row = counts.getOrPut(id) { Counts() }
                row.total++
                val hasBeenReviewed = cursor.getLong(reps) > 0L
                if (hasBeenReviewed) row.reviewed++
                when {
                    cursor.getInt(queue) == -1 -> row.suspended++
                    cursor.getLong(reps) > 0L -> row.kept++
                }
            }
        } ?: throw IllegalStateException("AnkiDroid did not return card data.")

    val snapshot = deckNames.map { (id, name) ->
        val row = counts[id] ?: Counts()
        DeckCardSnapshot(id, name, row.total, row.kept, row.suspended, row.reviewed)
    }
    DailyGoalPreferencesStore.saveDeckSnapshot(context.applicationContext, snapshot)
    StudyPlanSurfaceUpdater.refreshNow(context.applicationContext)
}
