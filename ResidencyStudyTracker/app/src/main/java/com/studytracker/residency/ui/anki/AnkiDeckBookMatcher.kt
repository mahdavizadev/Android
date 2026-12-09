package com.studytracker.residency.ui.anki

import java.util.Locale

/**
 * Conservative name-based matching for Anki decks. A match is accepted only when one configured
 * book has a uniquely strongest name/alias match; ambiguous decks are left for the user.
 */
internal object AnkiDeckBookMatcher {
    fun inferBook(
        deckName: String,
        bookNames: List<String>,
        aliases: Map<String, String> = emptyMap()
    ): String? {
        val segments = deckName.split("::").map(::normalize).filter { it.isNotBlank() }
        val wholeDeck = normalize(deckName)
        if (wholeDeck.isBlank()) return null

        val scored = bookNames.distinctBy { it.lowercase(Locale.ROOT) }.mapNotNull { book ->
            val variants = buildList {
                add(book)
                aliases.forEach { (alias, canonical) ->
                    if (canonical.equals(book, ignoreCase = true)) add(alias)
                }
            }.map(::normalize).filter { it.isNotBlank() }.distinct()
            val score = variants.maxOfOrNull { variant ->
                val padded = " $variant "
                when {
                    segments.any { it == variant } -> 1_000 + variant.length
                    segments.any { " $it ".contains(padded) } -> 700 + variant.length
                    " $wholeDeck ".contains(padded) -> 500 + variant.length
                    else -> 0
                }
            } ?: 0
            if (score > 0) book to score else null
        }
        val best = scored.maxOfOrNull { it.second } ?: return null
        val winners = scored.filter { it.second == best }
        return winners.singleOrNull()?.first
    }

    fun resolveBookName(value: String, bookNames: List<String>, aliases: Map<String, String> = emptyMap()): String? {
        val normalized = normalize(value)
        if (normalized.isBlank()) return null
        bookNames.firstOrNull { normalize(it) == normalized }?.let { return it }
        val canonical = aliases.entries.firstOrNull { normalize(it.key) == normalized }?.value
        return canonical?.let { target -> bookNames.firstOrNull { it.equals(target, ignoreCase = true) } }
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
            .replace(Regex("\\s+"), " ")
}
