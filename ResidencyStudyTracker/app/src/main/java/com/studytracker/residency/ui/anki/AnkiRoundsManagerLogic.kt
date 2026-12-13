package com.studytracker.residency.ui.anki

/** A single read-only row from AnkiDroid's cards content provider. */
internal data class AnkiRoundCardRow(
    val deckId: Long,
    val queue: Int,
    val type: Int? = null,
    val dueToday: Boolean = false
)

internal data class AnkiRoundDeckCounts(
    val deckId: Long,
    val total: Int = 0,
    val suspended: Int = 0,
    val newCards: Int = 0,
    val learning: Int = 0,
    val review: Int = 0,
    val dueToday: Int = 0
) {
    val suspendedPercent: Double
        get() = if (total == 0) 0.0 else suspended * 100.0 / total
}

/**
 * Pure aggregation over provider rows. Queue is authoritative for the normal states;
 * card type is used as a fallback for provider queue values this version does not recognize.
 */
internal fun countAnkiRoundCards(
    deckIds: Set<Long>,
    rows: Iterable<AnkiRoundCardRow>
): Map<Long, AnkiRoundDeckCounts> {
    val counts = deckIds.associateWith { AnkiRoundDeckCounts(deckId = it) }.toMutableMap()
    rows.forEach { row ->
        val old = counts[row.deckId] ?: return@forEach
        // Queues -1..3 are classified by queue; buried (-2, -3), preview (4) and
        // unknown queues fall back to card type. Suspended (-1) is never counted
        // as new, learning or review.
        val byType = row.queue !in -1..3
        val next = old.copy(
            total = old.total + 1,
            suspended = old.suspended + if (row.queue == -1) 1 else 0,
            newCards = old.newCards + if (row.queue == 0 || (byType && row.type == 0)) 1 else 0,
            learning = old.learning + if (row.queue == 1 || row.queue == 3 ||
                (byType && (row.type == 1 || row.type == 3))) 1 else 0,
            review = old.review + if (row.queue == 2 || (byType && row.type == 2)) 1 else 0,
            dueToday = old.dueToday + if (row.dueToday) 1 else 0
        )
        counts[row.deckId] = next
    }
    return counts
}

internal enum class AnkiRoundGroup { MAJOR, MINOR }

internal fun defaultAnkiRoundGroup(deckName: String): AnkiRoundGroup {
    val leafName = deckName.substringAfterLast("::")
    return if (
        leafName.contains("Pharmacology", ignoreCase = true) ||
        leafName.contains("Radiology", ignoreCase = true)
    ) AnkiRoundGroup.MAJOR else AnkiRoundGroup.MINOR
}

internal fun isAnkiRoundDeckNotReady(deckName: String): Boolean {
    val leafName = deckName.substringAfterLast("::")
    return Regex("Surgery\\s*[23]\\b", RegexOption.IGNORE_CASE).containsMatchIn(leafName)
}

/** Stable SharedPreferences representation for per-deck Major/Minor assignments. */
internal fun encodeAnkiRoundGroups(groups: Map<Long, AnkiRoundGroup>): Set<String> =
    groups.map { (id, group) -> "$id\t${group.name}" }.toSet()

/** Malformed entries are ignored so one bad preference cannot discard valid assignments. */
internal fun decodeAnkiRoundGroups(entries: Set<String>): Map<Long, AnkiRoundGroup> =
    entries.mapNotNull { entry ->
        val parts = entry.split('\t', limit = 2)
        if (parts.size != 2) return@mapNotNull null
        val id = parts[0].toLongOrNull() ?: return@mapNotNull null
        val group = runCatching { AnkiRoundGroup.valueOf(parts[1]) }.getOrNull()
            ?: return@mapNotNull null
        id to group
    }.toMap()

/** "is:due" never matches suspended (queue -1) or new (queue 0) cards. If the provider
 * returns such a card as due, it ignored the search text and every Due-today number is wrong.
 */
internal fun isAnkiDueSearchTrustworthy(rows: Iterable<AnkiRoundCardRow>): Boolean =
    rows.none { it.dueToday && (it.queue == -1 || it.queue == 0) }
