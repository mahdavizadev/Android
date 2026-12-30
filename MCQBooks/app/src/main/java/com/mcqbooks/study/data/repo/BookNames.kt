package com.mcqbooks.study.data.repo

import android.content.Context
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.db.BookEntity
import com.mcqbooks.study.data.importer.libraryDir
import java.io.File
import org.json.JSONObject

private const val ORIGINAL_NAME = "original_name.txt"

/** The name a book was imported with, or null. Books renamed before 1.29.0 still have it in book.json. */
fun originalNameIn(bookDir: File): String? =
    runCatching { File(bookDir, ORIGINAL_NAME).readText(Charsets.UTF_8).trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        ?: runCatching { JSONObject(File(bookDir, "book.json").readText(Charsets.UTF_8)).optString("book").trim() }
            .getOrNull()?.takeIf { it.isNotEmpty() }

/** Keeps the first name before a rename. */
fun rememberOriginalName(bookDir: File, current: String) {
    val file = File(bookDir, ORIGINAL_NAME)
    if (!file.exists() && bookDir.isDirectory) file.writeText(originalNameIn(bookDir) ?: current, Charsets.UTF_8)
}

/** The book called [name] now, or else the one that was renamed from [name]. */
suspend fun findBookByImportName(context: Context, database: AppDatabase, name: String): BookEntity? =
    database.bookDao().findByName(name)
        ?: database.bookDao().all().firstOrNull { originalNameIn(File(libraryDir(context), it.dirName)) == name }
