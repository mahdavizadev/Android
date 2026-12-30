package com.mcqbooks.study

import com.mcqbooks.study.data.repo.LibraryBook
import com.mcqbooks.study.data.repo.SourceKind
import com.mcqbooks.study.ui.library.BookFilter
import com.mcqbooks.study.ui.library.BookSort
import com.mcqbooks.study.ui.library.LibraryListState
import com.mcqbooks.study.ui.library.continueBookOf
import com.mcqbooks.study.ui.library.visibleBooks
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryListTest {
    private fun book(id: Long, name: String, total: Int, seen: Int, starred: Int = 0) =
        LibraryBook(id, name, name, total, starred, seen, 1, 0, SourceKind.NONE)

    private val books = listOf(
        book(1, "beta", 10, 5),
        book(2, "Alpha", 40, 40, starred = 2),
        book(3, "gamma", 20, 0),
    )

    private fun ids(state: LibraryListState) = visibleBooks(books, state).map { it.id }

    @Test
    fun searchFilterAndSort() {
        assertEquals(listOf(2L, 1L, 3L), ids(LibraryListState()))
        assertEquals(listOf(3L, 1L, 2L), ids(LibraryListState(sort = BookSort.NAME_DESC)))
        assertEquals(listOf(2L, 3L, 1L), ids(LibraryListState(sort = BookSort.QUESTIONS)))
        assertEquals(listOf(3L, 1L, 2L), ids(LibraryListState(sort = BookSort.LEAST_PROGRESS)))
        assertEquals(listOf(1L), ids(LibraryListState(filter = BookFilter.IN_PROGRESS)))
        assertEquals(listOf(2L), ids(LibraryListState(filter = BookFilter.COMPLETED)))
        assertEquals(listOf(2L), ids(LibraryListState(filter = BookFilter.STARRED)))
        assertEquals(listOf(3L), ids(LibraryListState(query = " GAM ")))
    }

    @Test
    fun continueBookSkipsFinishedBooks() {
        assertEquals(1L, continueBookOf(books, lastId = 2)?.id)
        assertEquals(3L, continueBookOf(books, lastId = 3)?.id)
    }
}
