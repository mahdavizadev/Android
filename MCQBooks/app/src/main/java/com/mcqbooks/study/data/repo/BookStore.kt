package com.mcqbooks.study.data.repo

import androidx.room.withTransaction
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.BookEntity
import com.mcqbooks.study.data.db.ChapterMetaEntity
import com.mcqbooks.study.data.merge.mergeBook
import com.mcqbooks.study.data.parse.ParsedBook

/** The one code path that writes a parsed book: extractor results and PC-folder imports. */
internal class BookStore(private val database: AppDatabase) {

    suspend fun save(book: ParsedBook, dirName: String, sourceKind: SourceKind, sourcePath: String?): Long =
        database.withTransaction {
            val bookDao = database.bookDao()
            val now = System.currentTimeMillis()
            // The folder identifies the book, so cutting a renamed book again updates it.
            val existing = bookDao.all().firstOrNull { it.dirName == dirName } ?: bookDao.findByName(book.name)
            val hasPages = book.format >= 2
            val pagesJson = if (hasPages) pagesToJson(book.pages) else null

            val manualExpected = if (existing?.style == "text") manualExpectedCountsFromMetadata(existing.pagesJson) else emptyMap()
            val bookId = if (existing == null) {
                bookDao.insert(
                    BookEntity(
                        name = book.name,
                        style = book.style,
                        dirName = dirName,
                        importedAt = now,
                        sourceKind = sourceKind.name,
                        sourcePath = sourcePath,
                        pageCount = if (hasPages) book.pages.size else 0,
                        pagesJson = pagesJson ?: "[]",
                    ),
                )
            } else {
                val keepSource = sourceKind == SourceKind.NONE
                bookDao.update(
                    existing.copy(
                        style = book.style,
                        dirName = dirName,
                        importedAt = now,
                        sourceKind = if (keepSource) existing.sourceKind else sourceKind.name,
                        sourcePath = if (keepSource) existing.sourcePath else sourcePath,
                        pageCount = if (hasPages) book.pages.size else existing.pageCount,
                        pagesJson = pagesJson ?: existing.pagesJson,
                    ),
                )
                existing.id
            }

            val questionDao = database.questionDao()
            val merged = mergeBook(
                bookId = bookId,
                existing = questionDao.allForBook(bookId),
                incoming = book.questions,
                legacyFormat = !hasPages,
            )
            merged.deleteIds.chunked(500).forEach { questionDao.deleteIds(bookId, it) }
            questionDao.upsert(merged.upserts)
            merged.renames.forEach { (oldId, newId) ->
                database.studyRoundDao().renameVisits(bookId, oldId, newId)
                database.studyRoundDao().renameStarEvents(bookId, oldId, newId)
                database.questionStatDao().rename(bookId, oldId, newId)
            }

            if (hasPages || book.expectedCounts.isNotEmpty() || manualExpected.isNotEmpty()) saveChapterMeta(bookId, book, manualExpected)
            renumberBook(database, bookId)
            bookId
        }

    /** Fills preview and first page. actualCount and forcedVerified are never touched. */
    private suspend fun saveChapterMeta(bookId: Long, book: ParsedBook, manualExpected: Map<Int, Int?>) {
        val metaDao = database.chapterMetaDao()
        val old = metaDao.forBook(bookId).associateBy { it.chapter }
        val firstPage = HashMap<Int, Int>()
        book.pages.forEachIndexed { index, page -> firstPage.putIfAbsent(page.chapter, index) }
        val infos = book.chapters.associateBy { it.chapter }
        val changed = ArrayList<ChapterMetaEntity>()
        for (chapter in (infos.keys + firstPage.keys + book.expectedCounts.keys)) {
            val previous = old[chapter]
            val info = infos[chapter]
            val updated = (previous ?: ChapterMetaEntity(bookId, chapter)).copy(
                actualCount = when {
                    manualExpected.containsKey(chapter) -> manualExpected[chapter]
                    book.expectedCounts.containsKey(chapter) -> book.expectedCounts[chapter]
                    else -> previous?.actualCount
                },
                previewPath = info?.preview ?: previous?.previewPath,
                firstPage = info?.page ?: firstPage[chapter] ?: previous?.firstPage,
            )
            if (updated != previous) changed.add(updated)
        }
        if (changed.isNotEmpty()) metaDao.upsertAll(changed)
    }
}
