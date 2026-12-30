package com.mcqbooks.study.data.importer

import com.mcqbooks.study.data.repo.findBookByImportName
import android.content.Context
import android.net.Uri
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.parse.BookParser
import com.mcqbooks.study.data.parse.ParseResult
import com.mcqbooks.study.data.parse.ParsedBook
import com.mcqbooks.study.data.repo.LibraryRepositoryImpl
import com.mcqbooks.study.data.repo.SourceKind
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

private const val BOOK_JSON = "book.json"

/** Progress of a running import. */
data class ImportProgress(
    val bookName: String,
    val bookIndex: Int,
    val bookCount: Int,
    val filesDone: Int,
    val filesTotal: Int,
)

data class ImportSummary(val imported: Int, val messages: List<String>)

/** Copies books from the picked folder into app storage. Call from a background thread. */
class BookImporter(private val context: Context, private val database: AppDatabase) {
    /** Same code path as a book cut inside the app. */
    private val library = LibraryRepositoryImpl(context, database)

    suspend fun import(treeUri: Uri, onProgress: (ImportProgress) -> Unit): ImportSummary {
        val tree = SafTree(context.contentResolver, treeUri)
        val books = findBooks(tree)
        if (books.isEmpty()) {
            return ImportSummary(0, listOf(context.getString(R.string.msg_no_books)))
        }

        var imported = 0
        val messages = ArrayList<String>()
        books.forEachIndexed { index, folder ->
            coroutineContext.ensureActive()
            try {
                val done = importBook(tree, folder, messages) { name, filesDone, filesTotal ->
                    onProgress(ImportProgress(name, index + 1, books.size, filesDone, filesTotal))
                }
                if (done) imported++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // One broken book must not stop the others.
                val reason = e.message ?: e.javaClass.simpleName
                messages.add(context.getString(R.string.msg_book_failed, folder.directory.name, reason))
            }
        }
        return ImportSummary(imported, messages)
    }

    private class BookFolder(val directory: SafEntry, val children: List<SafEntry>)

    /** The picked folder is either one book or a library of book folders. */
    private fun findBooks(tree: SafTree): List<BookFolder> {
        val root = tree.root()
        val children = tree.children(root)
        if (children.any { it.isBookJson() }) return listOf(BookFolder(root, children))
        return children
            .filter { it.isDirectory }
            .sortedBy { it.name.lowercase() }
            .mapNotNull { directory ->
                val inside = runCatching { tree.children(directory) }.getOrDefault(emptyList())
                if (inside.any { it.isBookJson() }) BookFolder(directory, inside) else null
            }
    }

    private fun SafEntry.isBookJson() = !isDirectory && name == BOOK_JSON

    private suspend fun importBook(
        tree: SafTree,
        folder: BookFolder,
        messages: MutableList<String>,
        onProgress: (name: String, done: Int, total: Int) -> Unit,
    ): Boolean {
        val folderName = folder.directory.name
        val jsonFile = folder.children.first { it.isBookJson() }
        val text = tree.open(jsonFile).use { it.readBytes().toString(Charsets.UTF_8) }

        val book = when (val result = BookParser.parse(text, folderName)) {
            is ParseResult.Success -> result.book
            is ParseResult.UnsupportedFormat -> {
                messages.add(context.getString(R.string.data_msg_bad_format, folderName, result.found))
                return false
            }
            is ParseResult.Invalid -> {
                messages.add(context.getString(R.string.msg_invalid_json, folderName, result.reason))
                return false
            }
        }

        val dirName = findBookByImportName(context, database, book.name)?.dirName
            ?: newDirName(book.name, database.bookDao().dirNames())
        val target = File(libraryDir(context), dirName)
        ensureDirectory(target)

        val missing = copyImages(tree, folder, book, target, onProgress)
        copyFile(tree, jsonFile, File(target, BOOK_JSON))
        // The database is written last, so a book only changes once its files are in place.
        library.registerExtractedBook(dirName, SourceKind.NONE, null)

        if (missing > 0) {
            messages.add(context.getString(R.string.msg_missing_images, book.name, missing))
        }
        if (book.skipped > 0) {
            messages.add(context.getString(R.string.msg_skipped_entries, book.name, book.skipped))
        }
        return true
    }

    /** Returns the number of referenced images that could not be found. */
    private suspend fun copyImages(
        tree: SafTree,
        folder: BookFolder,
        book: ParsedBook,
        target: File,
        onProgress: (name: String, done: Int, total: Int) -> Unit,
    ): Int {
        val paths = (
            book.questions.flatMap { listOfNotNull(it.image, it.answerImage) } +
                book.chapters.mapNotNull { it.preview }
            ).distinct()
        // Each source folder is listed only once.
        val listings = HashMap<String, Map<String, SafEntry>>()
        listings[""] = folder.children.associateBy { it.name }

        fun listing(path: String): Map<String, SafEntry> = listings.getOrPut(path) {
            val parentPath = path.substringBeforeLast('/', "")
            val directory = listing(parentPath)[path.substringAfterLast('/')]
            if (directory == null || !directory.isDirectory) {
                emptyMap()
            } else {
                tree.children(directory).associateBy { it.name }
            }
        }

        var missing = 0
        onProgress(book.name, 0, paths.size)
        paths.forEachIndexed { index, path ->
            coroutineContext.ensureActive()
            val source = listing(path.substringBeforeLast('/', ""))[path.substringAfterLast('/')]
            val destination = File(target, path)
            if (source == null || source.isDirectory) {
                if (!destination.isFile) missing++
            } else if (!isUpToDate(destination, source)) {
                copyFile(tree, source, destination)
            }
            if (index % 10 == 9 || index == paths.lastIndex) {
                onProgress(book.name, index + 1, paths.size)
            }
        }
        return missing
    }

    /** Lets an interrupted import resume without copying finished files again. */
    private fun isUpToDate(destination: File, source: SafEntry): Boolean {
        if (!destination.isFile || destination.length() != source.size) return false
        return source.lastModified == 0L ||
            destination.lastModified() / 1000 == source.lastModified / 1000
    }

    /** Copies through a temporary file so a half-written image is never left behind. */
    private fun copyFile(tree: SafTree, source: SafEntry, destination: File) {
        val parent = destination.parentFile ?: throw IOException("bad path")
        ensureDirectory(parent)
        val temporary = File(parent, "import.part")
        tree.open(source).use { input ->
            temporary.outputStream().use { output -> input.copyTo(output) }
        }
        if (source.lastModified > 0) temporary.setLastModified(source.lastModified)
        if (!temporary.renameTo(destination)) {
            temporary.delete()
            throw IOException("cannot write ${destination.name}")
        }
    }

    private fun ensureDirectory(directory: File) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("cannot create folder ${directory.name}")
        }
    }
}
