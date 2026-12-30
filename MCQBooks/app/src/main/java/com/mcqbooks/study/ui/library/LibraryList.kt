package com.mcqbooks.study.ui.library

import com.mcqbooks.study.data.repo.LibraryBook

enum class BookFilter(val label: String) {
    ALL("All"),
    IN_PROGRESS("In progress"),
    COMPLETED("Completed"),
    STARRED("Starred"),
}

enum class BookSort(val label: String) {
    NAME_ASC("Name A→Z"),
    NAME_DESC("Name Z→A"),
    QUESTIONS("Most questions"),
    MOST_PROGRESS("Most progress"),
    LEAST_PROGRESS("Least progress"),
}

data class LibraryListState(
    val query: String = "",
    val filter: BookFilter = BookFilter.ALL,
    val sort: BookSort = BookSort.NAME_ASC,
)

private fun LibraryBook.share(): Double = if (total == 0) 0.0 else seen.toDouble() / total

/** The books of the Books tab, after search, filter and sort. */
fun visibleBooks(books: List<LibraryBook>, state: LibraryListState): List<LibraryBook> {
    val query = state.query.trim().lowercase()
    val filtered = books
        .filter { query.isEmpty() || it.name.lowercase().contains(query) }
        .filter {
            when (state.filter) {
                BookFilter.ALL -> true
                BookFilter.IN_PROGRESS -> it.total > 0 && it.seen > 0 && it.seen < it.total
                BookFilter.COMPLETED -> it.total > 0 && it.seen >= it.total
                BookFilter.STARRED -> it.starred > 0
            }
        }
    val byName = compareBy<LibraryBook> { it.name.lowercase() }
    return filtered.sortedWith(
        when (state.sort) {
            BookSort.NAME_ASC -> byName
            BookSort.NAME_DESC -> byName.reversed()
            BookSort.QUESTIONS -> compareByDescending<LibraryBook> { it.total }.then(byName)
            BookSort.MOST_PROGRESS -> compareByDescending<LibraryBook> { it.share() }.then(byName)
            BookSort.LEAST_PROGRESS -> compareBy<LibraryBook> { it.share() }.then(byName)
        },
    )
}

/** The last opened unfinished book, else the unfinished book with the most answered. */
fun continueBookOf(books: List<LibraryBook>, lastId: Long): LibraryBook? =
    books.firstOrNull { it.id == lastId && it.total > 0 && it.seen < it.total }
        ?: books.filter { it.total > 0 && it.seen > 0 && it.seen < it.total }.maxByOrNull { it.seen }
