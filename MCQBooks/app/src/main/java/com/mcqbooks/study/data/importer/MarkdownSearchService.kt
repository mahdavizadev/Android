package com.mcqbooks.study.data.importer

import android.content.Context
import com.mcqbooks.study.data.db.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class MarkdownSearchService(context: Context, private val database: AppDatabase) {
    private val root = libraryDir(context.applicationContext)

    suspend fun search(query: String): List<QuestionSearchResult> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        database.bookDao().all().flatMap { book ->
            val folder = java.io.File(root, book.dirName)
            val source = java.io.File(folder, "source.md")
            val manifest = java.io.File(folder, "import_manifest.json")
            if (!source.isFile || !manifest.isFile) return@flatMap emptyList()
            runCatching {
                MarkdownSearchIndex.search(
                    query = query,
                    sourceText = source.readText(Charsets.UTF_8),
                    manifestText = manifest.readText(Charsets.UTF_8),
                    bookId = book.id,
                    bookName = book.name,
                )
            }.getOrDefault(emptyList())
        }.take(100)
    }
}
