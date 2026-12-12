package com.studytracker.residency.pace

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import com.studytracker.residency.domain.DeckFocus
import com.studytracker.residency.domain.DeckSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One reading. [snapshot] is null while we are still waiting to see which sub-deck you study. */
class Reading(val snapshot: DeckSnapshot?, val addedBaseline: DeckSnapshot?)

/**
 * Reads live card counters from AnkiDroid. With a big collection (50k cards, many sub-decks) it does
 * not read everything each time: a full scan every few seconds finds the sub-deck(s) you are answering
 * in, and the reads in between only fetch those decks.
 */
class AnkiPaceReader(private val context: Context) {
    companion object {
        const val ANKI_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"
        private val CARDS_URI: Uri = Uri.parse("content://com.ichi2.anki.flashcards/cards")
        private val DECKS_URI: Uri = Uri.parse("content://com.ichi2.anki.flashcards/decks")
        // Same preference file and key as the Anki tab uses for "Choose decks".
        private const val ANKI_PREFS = "anki_progress_preferences"
        private const val KEY_SELECTED = "selected_deck_ids"
        /** How often the whole collection is re-read to notice a switch to another sub-deck. */
        private const val FULL_SCAN_MS = 10_000L

        private val _status = MutableStateFlow("")
        /** Plain-language description of what is being read, shown on the Anki tab while running. */
        val status: StateFlow<String> = _status

        fun hasPermission(context: Context): Boolean =
            context.checkSelfPermission(ANKI_PERMISSION) == PackageManager.PERMISSION_GRANTED

        fun selectedDeckCount(context: Context): Int =
            context.getSharedPreferences(ANKI_PREFS, Context.MODE_PRIVATE)
                .getStringSet(KEY_SELECTED, emptySet())?.size ?: 0

        private val _readMs = MutableStateFlow(0L)
        /** How long the last read of AnkiDroid took, in milliseconds (0 = nothing read yet). */
        val readMs: StateFlow<Long> = _readMs

        fun clearStatus() { _status.value = ""; _readMs.value = 0 }
    }

    private class Scan(val decks: Map<Long, DeckSnapshot>, val sawOutsideSelection: Boolean)

    private var hasType: Boolean? = null
    private var selectedIds: Set<Long> = emptySet()
    private var names: Map<Long, String> = emptyMap()
    private val focus = DeckFocus()
    private var lastFullScanAt = Long.MIN_VALUE / 2
    /** Column name the provider accepts in a WHERE clause, "" = none works (read everything instead). */
    private var selectionColumn: String? = null

    /** Includes sub-decks of every chosen deck, exactly like the Anki tab does. */
    private fun refreshDecks(): Boolean {
        val chosen = context.getSharedPreferences(ANKI_PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_SELECTED, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        if (chosen.isEmpty()) return false
        val all = linkedMapOf<Long, String>()
        context.contentResolver.query(DECKS_URI, arrayOf("deck_id", "deck_name"), null, null, null)?.use { c ->
            val id = c.getColumnIndexOrThrow("deck_id")
            val name = c.getColumnIndexOrThrow("deck_name")
            while (c.moveToNext()) all[c.getLong(id)] = c.getString(name)
        } ?: return false
        val roots = chosen.mapNotNull { all[it] }
        selectedIds = all.filter { (_, n) -> roots.any { r -> n == r || n.startsWith("$r::") } }.keys
        names = all
        return selectedIds.isNotEmpty()
    }

    /** One reading, or null if AnkiDroid could not be read (the caller just tries again). */
    fun read(): Reading? {
        if (selectedIds.isEmpty() && !runCatching { refreshDecks() }.getOrDefault(false)) return null
        return try {
            val now = SystemClock.elapsedRealtime()
            val needFull = focus.focus.isEmpty() || selectionColumn == "" || now - lastFullScanAt >= FULL_SCAN_MS
            val r = if (needFull) fullRead(now) else focusedRead()
            // Only the quick reads count: that is the delay you feel between answers.
            if (!needFull) _readMs.value = SystemClock.elapsedRealtime() - now
            r
        } catch (e: Exception) {
            null
        }
    }

    private fun fullRead(now: Long): Reading {
        val scan = scanCards(null, null).decks
        lastFullScanAt = now
        if (selectionColumn == "") {
            val r = focus.useAll(scan)
            _status.value = "Reading all ${selectedIds.size} chosen deck(s) each time (this AnkiDroid cannot filter by deck)"
            return Reading(r.snapshot, r.addedBaseline)
        }
        val r = focus.onFullScan(scan)
        updateStatus()
        return Reading(r.snapshot, r.addedBaseline)
    }

    private fun focusedRead(): Reading {
        val ids = focus.focus
        val columns = if (selectionColumn == null) listOf("deck_id", "did") else listOf(selectionColumn!!)
        for (col in columns) {
            val scan = try { scanCards(col, ids) } catch (e: Exception) { continue }
            if (scan.sawOutsideSelection) continue // the provider ignored our WHERE clause
            selectionColumn = col
            updateStatus()
            return Reading(DeckFocus.sum(scan.decks, ids), null)
        }
        // No way to ask for just some decks: keep working, but read everything each time.
        selectionColumn = ""
        return fullRead(SystemClock.elapsedRealtime())
    }

    private fun updateStatus() {
        val ids = focus.focus
        _status.value = if (ids.isEmpty()) "Answer a card in AnkiDroid so I can find your sub-deck…"
        else {
            val shown = ids.mapNotNull { names[it] }.sorted()
            val label = if (shown.size <= 2) shown.joinToString(" + ") { it.substringAfterLast("::") } else "${shown.size} sub-decks"
            "Fast mode: reading only $label"
        }
    }

    /** Reads card rows. With [column] and [ids], asks AnkiDroid for just those decks. */
    private fun scanCards(column: String?, ids: Set<Long>?): Scan {
        fun query(withType: Boolean): Scan {
            val projection = if (withType) arrayOf("_id", "deck_id", "reps", "queue", "type")
            else arrayOf("deck_id", "reps", "queue")
            val selection = if (column != null && ids != null)
                "$column IN (${ids.joinToString(",") { "?" }})" else null
            val args = if (selection != null) ids!!.map { it.toString() }.toTypedArray() else null
            val reps = HashMap<Long, Long>()
            val fresh = HashMap<Long, Int>()
            val learning = HashMap<Long, Int>()
            val learningIds = HashMap<Long, MutableSet<Long>>()
            var outside = false
            context.contentResolver.query(CARDS_URI, projection, selection, args, null)?.use { c ->
                val cardId = if (withType) c.getColumnIndexOrThrow("_id") else -1
                val deck = c.getColumnIndexOrThrow("deck_id")
                val rep = c.getColumnIndexOrThrow("reps")
                val queue = c.getColumnIndexOrThrow("queue")
                val type = if (withType) c.getColumnIndexOrThrow("type") else -1
                while (c.moveToNext()) {
                    val d = c.getLong(deck)
                    if (d !in selectedIds) continue
                    if (ids != null && d !in ids) outside = true
                    reps[d] = (reps[d] ?: 0L) + c.getLong(rep)
                    when (c.getInt(queue)) {
                        0 -> fresh[d] = (fresh[d] ?: 0) + 1
                        // Queue 1 = learning. With "type" we skip lapsed review cards (relearning, type 3).
                        1 -> if (!withType || c.getInt(type) == 1) {
                            learning[d] = (learning[d] ?: 0) + 1
                            if (withType) learningIds.getOrPut(d) { linkedSetOf() }.add(c.getLong(cardId))
                        }
                    }
                }
            } ?: throw IllegalStateException("AnkiDroid returned no card data")
            val snapshots = selectedIds.associateWith { id ->
                DeckSnapshot(
                    totalReps = reps[id] ?: 0L,
                    newCount = fresh[id] ?: 0,
                    learningCount = learning[id] ?: 0,
                    learningCardIds = learningIds[id].orEmpty(),
                    learningIdentityAvailable = withType
                )
            }
            return Scan(snapshots, outside)
        }
        return when (hasType) {
            false -> query(false)
            else -> try {
                query(true).also { hasType = true }
            } catch (e: Exception) {
                if (hasType == true) throw e
                hasType = false
                query(false)
            }
        }
    }
}
