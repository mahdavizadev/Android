package com.mcqbooks.study.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.mcqbooks.study.R
import com.mcqbooks.study.data.db.AppDatabase
import com.mcqbooks.study.data.importer.MarkdownPythonRuntime
import com.mcqbooks.study.data.repo.LibraryRepository
import com.mcqbooks.study.data.repo.NormBox
import com.mcqbooks.study.data.repo.SourceKind
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val TAG = "McqEngine"

/** A failure with a message that is safe to show in the log of a failed job. */
internal class EngineException(message: String, cause: Throwable? = null) : Exception(message, cause)

private class JobCancelled : Exception("cancelled")

/** [emptyReport] is set when an extraction finished with zero questions: that is a failure, never a success. */
private data class JobResult(val bookId: Long, val questions: Int, val emptyReport: String? = null, val chapterMapWarning: String? = null)

/** The scan ran to the end and found no question. Carries the extractor's diagnostic report. */
private class NoQuestionsException(val report: String) : Exception("no questions detected")

/** What bridge.run_book returned: the question count and a short human-readable diagnostic report. */
private data class ExtractOutcome(val questions: Int, val report: String, val chapterMapWarning: String? = null)

/**
 * Cuts books into question cards (Python/OpenCV through Chaquopy), one job at a time.
 *
 * All Python runs on one dedicated thread. Jobs and [cutManual] share one lock. While a
 * job runs, [EngineService] keeps the process alive in the foreground.
 */
class ExtractionEngine(
    context: Context,
    @Suppress("UNUSED_PARAMETER") database: AppDatabase,
    private val library: LibraryRepository,
) {
    private val appContext: Context = context.applicationContext
    private val libraryRoot = File(appContext.filesDir, "library")
    private val sourcesRoot = File(appContext.filesDir, "sources")
    private val stagingRoot = File(appContext.filesDir, "staging")

    private val mutableState = MutableStateFlow<EngineState>(EngineState.Idle)
    val state: StateFlow<EngineState> = mutableState.asStateFlow()

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        // A big stack: OpenCV and numpy recurse deeper than the default 1 MB allows.
        Thread(null, runnable, "mcq-python", 32L * 1024 * 1024).apply { isDaemon = true }
    }
    private val pythonDispatcher = executor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + pythonDispatcher)
    private val lock = Mutex()

    @Volatile
    private var currentJob: JobScope? = null

    init {
        // First thing on the Python thread: repair what a crash may have left behind.
        scope.launch { lock.withLock { recoverAndClean() } }
    }

    // ---------------------------------------------------------------- public API

    /** Copies the PDF into sources, cuts it in a foreground service and registers the book. */
    fun addPdf(uri: Uri, chapterMapJson: String? = null) {
        val placeholder = guessName(uri)
        launchJob(placeholder) { job ->
            holdPermission(job, uri)
            val display = queryDisplayName(uri) ?: placeholder
            val base = DirNames.fromFileName(display, defaultBookName())
            val dirName = DirNames.unique(base) { exists(it) }
            job.setName(dirName)

            val sourceDir = File(sourcesRoot, dirName)
            job.undo { sourceDir.deleteRecursively() }
            if (!sourceDir.mkdirs()) throw IOException("Cannot create $sourceDir")
            val pdf = File(sourceDir, "source.pdf")
            job.note("Copying PDF")
            copyUri(uri, pdf, job)
            if (!chapterMapJson.isNullOrBlank()) {
                File(sourceDir, "chapter-map.json").writeText(chapterMapJson, Charsets.UTF_8)
            }

            val staged = job.newStagingRoot()
            val outcome = openProvider(pdf).use { provider ->
                runPython(job, pdf.path, staged, dirName, provider, chapterMapJson)
            }
            // Even with zero questions the book is installed: the source and the page list must stay
            // so the user can re-cut or cut by hand. It is reported as a failure, not as finished.
            val id = install(job, staged, dirName, SourceKind.PDF, pdf.path, replace = false)
            JobResult(id, outcome.questions, outcome.report.takeIf { outcome.questions == 0 }, outcome.chapterMapWarning)
        }
    }

    fun addPictureFolder(treeUri: Uri) {
        val placeholder = guessName(treeUri)
        launchJob(placeholder) { job ->
            holdPermission(job, treeUri)
            val display = queryTreeName(treeUri) ?: placeholder
            val base = DirNames.sanitize(display, defaultBookName())
            val dirName = DirNames.unique(base) { exists(it) }
            job.setName(dirName)

            val images = listTreeImages(treeUri)
            if (images.isEmpty()) throw EngineException(appContext.getString(R.string.engine_err_no_pictures))

            val sourceDir = File(sourcesRoot, dirName)
            job.undo { sourceDir.deleteRecursively() }
            val pagesDir = File(sourceDir, "pages")
            if (!pagesDir.mkdirs()) throw IOException("Cannot create $pagesDir")
            job.note("Copying ${images.size} pictures")
            images.forEachIndexed { index, image ->
                copyUri(image.uri, File(pagesDir, DirNames.pageFileName(index, image.extension)), job)
                job.progress(index + 1, images.size, 0)
            }

            val staged = job.newStagingRoot()
            val outcome = runPython(job, pagesDir.path, staged, dirName, null)
            val id = install(job, staged, dirName, SourceKind.IMAGES, pagesDir.path, replace = false)
            JobResult(id, outcome.questions, outcome.report.takeIf { outcome.questions == 0 })
        }
    }

    /** Re-runs the extractor on the stored source. The merge (stars, edits) is done by the library. */
    fun recut(bookId: Long) {
        launchJob("") { job ->
            val info = library.bookInfo(bookId)
                ?: throw EngineException(appContext.getString(R.string.engine_err_book_missing))
            job.setName(info.name)
            val dirName = info.dirName
            val sourceDir = File(sourcesRoot, dirName)
            val pdf = File(sourceDir, "source.pdf")
            val pagesDir = File(sourceDir, "pages")
            val chapterMapFile = File(sourceDir, "chapter-map.json")
            val chapterMapJson = chapterMapFile.takeIf { it.isFile }?.readText(Charsets.UTF_8)
            val staged = job.newStagingRoot()

            if (pdf.isFile) {
                val outcome = openProvider(pdf).use { provider ->
                    runPython(job, pdf.path, staged, dirName, provider, chapterMapJson)
                }
                // A re-cut that finds nothing must never replace a working book (install would swap the folder).
                if (outcome.questions == 0) throw NoQuestionsException(outcome.report)
                JobResult(install(job, staged, dirName, SourceKind.PDF, pdf.path, replace = true), outcome.questions)
            } else if (pagesDir.isDirectory && !pagesDir.list().isNullOrEmpty()) {
                val outcome = runPython(job, pagesDir.path, staged, dirName, null)
                if (outcome.questions == 0) throw NoQuestionsException(outcome.report)
                JobResult(install(job, staged, dirName, SourceKind.IMAGES, pagesDir.path, replace = true), outcome.questions)
            } else {
                throw EngineException(appContext.getString(R.string.engine_err_no_source))
            }
        }
    }

    /** Gives a book imported from a PC folder its pages: stores the PDF, no re-cut. */
    fun attachPdf(bookId: Long, uri: Uri) {
        launchJob("") { job ->
            holdPermission(job, uri)
            val info = library.bookInfo(bookId)
                ?: throw EngineException(appContext.getString(R.string.engine_err_book_missing))
            job.setName(info.name)

            val sourceDir = File(sourcesRoot, info.dirName)
            val sourceDirExisted = sourceDir.exists()
            val part = File(sourceDir, "source.pdf.part")
            job.undo {
                part.delete()
                if (!sourceDirExisted) sourceDir.deleteRecursively()
            }
            if (!sourceDir.exists() && !sourceDir.mkdirs()) throw IOException("Cannot create $sourceDir")
            job.note("Copying PDF")
            copyUri(uri, part, job)

            val pdfPages = openProvider(part).use { it.count() }
            if (info.pages.isNotEmpty() && pdfPages != info.pages.size) {
                throw EngineException(
                    appContext.getString(R.string.engine_err_page_mismatch, pdfPages, info.pages.size),
                )
            }
            job.checkCancelled()
            val pdf = File(sourceDir, "source.pdf")
            if (pdf.exists() && !pdf.delete()) throw IOException("Cannot replace $pdf")
            if (!part.renameTo(pdf)) throw IOException("Cannot store $pdf")
            library.registerExtractedBook(info.dirName, SourceKind.PDF, pdf.path)

            val total = runCatching { library.books().first().firstOrNull { it.id == bookId }?.total }
                .getOrNull() ?: 0
            JobResult(bookId, total)
        }
    }

    /** Asks the running job to stop. Its half-written output is deleted. */
    fun cancel() {
        currentJob?.cancelFlag?.cancel()
    }

    /** Back to Idle (closes the result card). A running job cannot be dismissed. */
    fun dismiss() {
        mutableState.update { EngineTransitions.dismiss(it) }
    }

    /**
     * Cuts one question by hand on the Python thread. Waits while a book is being
     * extracted (same lock). The caller stores the result with library.addManualQuestion.
     */
    suspend fun cutManual(bookId: Long, page: Int, box: NormBox, answerBox: NormBox?): ManualCut =
        lock.withLock {
            withContext(pythonDispatcher) {
                val info = library.bookInfo(bookId)
                    ?: throw EngineException(appContext.getString(R.string.engine_err_book_missing))
                val sourceDir = File(sourcesRoot, info.dirName)
                val pdf = File(sourceDir, "source.pdf")
                val pagesDir = File(sourceDir, "pages")
                var provider: PdfPageProvider? = null
                val input: String = when {
                    pdf.isFile -> {
                        provider = openProvider(pdf)
                        pdf.path
                    }
                    pagesDir.isDirectory -> pagesDir.path
                    else -> throw EngineException(appContext.getString(R.string.engine_err_no_source))
                }
                try {
                    ensurePython()
                    val bridge = Python.getInstance().getModule("bridge")
                    val answerList: Any? = answerBox?.let { pyBox(it) }
                    val raw = bridge.callAttr(
                        "cut_manual",
                        input,
                        File(libraryRoot, info.dirName).path,
                        page,
                        pyBox(box),
                        answerList,
                        provider,
                    ).toString()
                    val json = JSONObject(raw)
                    ManualCut(
                        id = json.getString("id"),
                        imagePath = json.getString("image"),
                        answerLabel = json.stringOrNull("answer"),
                        answerImagePath = json.stringOrNull("answer_image"),
                    )
                } finally {
                    provider?.close()
                }
            }
        }

    /** Opens the stored source of a book for viewing; null when the book has no source. */
    suspend fun openPages(bookId: Long): BookPages? = withContext(Dispatchers.IO) {
        val info = library.bookInfo(bookId) ?: return@withContext null
        val sourceDir = File(sourcesRoot, info.dirName)
        val pdf = File(sourceDir, "source.pdf")
        val pagesDir = File(sourceDir, "pages")
        try {
            if (pdf.isFile) {
                PdfBookPages(pdf)
            } else if (pagesDir.isDirectory) {
                val files = (pagesDir.listFiles() ?: emptyArray<File>())
                    .filter { it.isFile && DirNames.imageExtension(it.name, null) != null }
                    .sortedWith { a, b -> DirNames.naturalCompare(a.name, b.name) }
                if (files.isEmpty()) null else ImageFolderPages(files)
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "Cannot open the source of book $bookId", e)
            null
        }
    }

    // ---------------------------------------------------------------- job plumbing

    /** Everything one running job needs: cancel flag, log, and clean-up actions. */
    private inner class JobScope {
        val cancelFlag = CancelFlag()
        private val log = StringBuilder()
        private val undoActions = mutableListOf<() -> Unit>()
        private val alwaysActions = mutableListOf<() -> Unit>()

        fun note(line: String) {
            synchronized(log) { log.append(line).append('\n') }
            Log.i(TAG, line)
        }

        fun logText(): String = synchronized(log) { log.toString() }

        /** Runs only if the job fails or is cancelled (last registered runs first). */
        fun undo(action: () -> Unit) {
            undoActions.add(0, action)
        }

        /** Runs always, after the job (success, failure or cancel). */
        fun always(action: () -> Unit) {
            alwaysActions.add(0, action)
        }

        fun runUndo() = runAll(undoActions)

        fun runAlways() = runAll(alwaysActions)

        private fun runAll(actions: MutableList<() -> Unit>) {
            val copy = actions.toList()
            actions.clear()
            for (action in copy) {
                try {
                    action()
                } catch (e: Exception) {
                    Log.w(TAG, "Clean-up step failed", e)
                }
            }
        }

        fun checkCancelled() {
            if (cancelFlag.isCancelled()) throw JobCancelled()
        }

        fun setName(name: String) {
            mutableState.update { EngineTransitions.rename(it, name) }
        }

        fun progress(page: Int, total: Int, questions: Int) {
            mutableState.update { EngineTransitions.progress(it, page, total, questions) }
        }

        /** A private folder on the same disk as the library; deleted when the job ends. */
        fun newStagingRoot(): File {
            val dir = File(stagingRoot, "job-" + System.nanoTime())
            dir.mkdirs()
            always { dir.deleteRecursively() }
            return dir
        }
    }

    private fun launchJob(placeholder: String, body: suspend (JobScope) -> JobResult) {
        if (!tryStart(placeholder)) return
        val job = JobScope()
        currentJob = job
        startService()
        scope.launch {
            lock.withLock {
                try {
                    val result = body(job)
                    job.runAlways()
                    val emptyReport = result.emptyReport
                    mutableState.update {
                        if (emptyReport != null) {
                            EngineTransitions.fail(it, emptyReport, FailReason.NoQuestionsKept)
                        } else {
                            EngineTransitions.finish(it, result.bookId, result.questions, result.chapterMapWarning)
                        }
                    }
                } catch (e: CancellationException) {
                    job.runUndo()
                    job.runAlways()
                    throw e
                } catch (t: Throwable) {
                    val cancelled = t is JobCancelled || job.cancelFlag.isCancelled()
                    val empty = t as? NoQuestionsException
                    if (!cancelled && empty == null) job.note(Log.getStackTraceString(t))
                    job.runUndo()
                    job.runAlways()
                    if (cancelled) {
                        mutableState.update { EngineTransitions.cancelled(it) }
                    } else if (empty != null) {
                        mutableState.update { EngineTransitions.fail(it, empty.report, FailReason.NoQuestionsUnchanged) }
                    } else {
                        mutableState.update { EngineTransitions.fail(it, job.logText()) }
                    }
                } finally {
                    currentJob = null
                }
            }
        }
    }

    private fun tryStart(bookName: String): Boolean {
        while (true) {
            val current = mutableState.value
            val next = EngineTransitions.start(current, bookName) ?: return false
            if (mutableState.compareAndSet(current, next)) return true
        }
    }

    private fun startService() {
        try {
            appContext.startForegroundService(EngineService.startIntent(appContext))
        } catch (e: RuntimeException) {
            // For example the app is in the background: the job still runs, just without
            // the foreground protection.
            Log.w(TAG, "Foreground service could not start", e)
        }
    }

    // ---------------------------------------------------------------- Python

    private fun ensurePython() {
        MarkdownPythonRuntime.ensureStarted(appContext)
    }

    private fun pyBox(box: NormBox): PyObject =
        Python.getInstance().builtins.callAttr(
            "list",
            doubleArrayOf(box.x0.toDouble(), box.y0.toDouble(), box.x1.toDouble(), box.y1.toDouble()),
        )

    /** Runs bridge.run_book into [stagedRoot]/[dirName]. Returns the question count and the diagnostic report. */
    private fun runPython(
        job: JobScope,
        input: String,
        stagedRoot: File,
        dirName: String,
        provider: PageProvider?,
        chapterMapJson: String? = null,
    ): ExtractOutcome {
        job.checkCancelled()
        job.note("Starting Python")
        ensurePython()
        val bridge = Python.getInstance().getModule("bridge")
        val progress = ProgressSink { page, total, questions -> job.progress(page, total, questions) }
        val raw = bridge.callAttr("run_book", input, stagedRoot.path, dirName, provider, progress, job.cancelFlag, chapterMapJson)
            .toString()
        val result = JSONObject(raw)
        val report = result.optString("report", "")
        job.note("Extractor result: " + JSONObject(raw).apply { remove("report") })
        job.checkCancelled()
        if (!File(stagedRoot, "$dirName/book.json").isFile) {
            throw EngineException(appContext.getString(R.string.engine_err_output_missing))
        }
        val questions = result.optInt("questions", 0)
        if (questions <= 0) keepDiagnostics(stagedRoot, dirName, report)
        val mapWarning = result.optString("chapter_map_warning", "").takeIf { it.isNotBlank() }
        return ExtractOutcome(questions, report.ifBlank { "No questions were detected." }, mapWarning)
    }

    /** Keeps the full diagnostics of a zero-question scan (the staging folder is deleted after the job). */
    private fun keepDiagnostics(stagedRoot: File, dirName: String, report: String) {
        try {
            val dir = File(appContext.filesDir, "diagnostics").apply { mkdirs() }
            val target = File(dir, "$dirName-last-scan.txt")
            val full = File(stagedRoot, "$dirName/diagnostics.txt")
            if (full.isFile) full.copyTo(target, overwrite = true) else target.writeText(report)
        } catch (e: Exception) {
            Log.w(TAG, "Could not keep the diagnostics", e)
        }
    }

    private fun openProvider(pdf: File): PdfPageProvider =
        try {
            PdfPageProvider(pdf)
        } catch (e: Exception) {
            throw EngineException(appContext.getString(R.string.engine_err_pdf_open), e)
        }

    // ---------------------------------------------------------------- library folder

    /**
     * Moves the finished book from staging into filesDir/library and registers it. For a
     * re-cut the old folder is kept aside until registration works, and the images of
     * hand-cut questions are carried over into the new folder.
     */
    private suspend fun install(
        job: JobScope,
        stagedRoot: File,
        dirName: String,
        kind: SourceKind,
        sourcePath: String?,
        replace: Boolean,
    ): Long {
        job.checkCancelled()
        val staged = File(stagedRoot, dirName)
        libraryRoot.mkdirs()
        val finalDir = File(libraryRoot, dirName)
        var backup: File? = null
        if (finalDir.exists()) {
            if (!replace) throw EngineException(appContext.getString(R.string.engine_err_install))
            val backupRoot = File(stagedRoot, ".old")
            backupRoot.mkdirs()
            val moved = File(backupRoot, dirName)
            if (!finalDir.renameTo(moved)) throw EngineException(appContext.getString(R.string.engine_err_install))
            backup = moved
        }
        if (!staged.renameTo(finalDir)) {
            backup?.renameTo(finalDir)
            throw EngineException(appContext.getString(R.string.engine_err_install))
        }
        if (backup != null) copyManualImages(backup, finalDir)
        job.note("Registering $dirName")
        try {
            return library.registerExtractedBook(dirName, kind, sourcePath)
        } catch (t: Throwable) {
            finalDir.deleteRecursively()
            backup?.renameTo(finalDir)
            throw t
        }
    }

    private fun copyManualImages(oldBook: File, newBook: File) {
        val newImages = File(newBook, "images")
        newImages.mkdirs()
        File(oldBook, "images").listFiles()?.forEach { file ->
            val name = file.name
            if (file.isFile && name.length > 1 && name[0] == 'm' && name[1].isDigit()) {
                val target = File(newImages, name)
                if (!target.exists()) runCatching { file.copyTo(target) }
            }
        }
    }

    /** After a crash: put an aside-kept old book back if needed, then empty staging. */
    private fun recoverAndClean() {
        try {
            stagingRoot.listFiles()?.forEach { jobDir ->
                File(jobDir, ".old").listFiles()?.forEach { old ->
                    val target = File(libraryRoot, old.name)
                    if (!target.exists()) {
                        libraryRoot.mkdirs()
                        old.renameTo(target)
                    }
                }
            }
            stagingRoot.deleteRecursively()
            sourcesRoot.listFiles()?.forEach { dir ->
                if (dir.isDirectory && !File(libraryRoot, dir.name).exists()) dir.deleteRecursively()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Start-up clean-up failed", e)
        }
    }

    private fun exists(dirName: String): Boolean =
        File(libraryRoot, dirName).exists() || File(sourcesRoot, dirName).exists()

    private fun defaultBookName(): String = appContext.getString(R.string.engine_default_book_name)

    // ---------------------------------------------------------------- picking and copying

    private fun holdPermission(job: JobScope, uri: Uri) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        job.always {
            runCatching {
                appContext.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    private fun guessName(uri: Uri): String =
        uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':').orEmpty()

    private fun queryDisplayName(uri: Uri): String? =
        try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (e: Exception) {
            null
        }

    private fun queryTreeName(treeUri: Uri): String? =
        try {
            val documentUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
            appContext.contentResolver.query(
                documentUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        } catch (e: Exception) {
            null
        }

    private class TreeImage(val uri: Uri, val name: String, val extension: String)

    private fun listTreeImages(treeUri: Uri): List<TreeImage> {
        val treeId = DocumentsContract.getTreeDocumentId(treeUri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
        val found = mutableListOf<TreeImage>()
        appContext.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
            ),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2)
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val extension = DirNames.imageExtension(name, mime) ?: continue
                found.add(TreeImage(DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId), name, extension))
            }
        }
        found.sortWith { a, b -> DirNames.naturalCompare(a.name, b.name) }
        return found
    }

    private fun copyUri(uri: Uri, destination: File, job: JobScope) {
        val input = appContext.contentResolver.openInputStream(uri)
            ?: throw EngineException(appContext.getString(R.string.engine_err_copy))
        input.use { source ->
            destination.parentFile?.mkdirs()
            destination.outputStream().use { out ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    job.checkCancelled()
                    val n = source.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            }
        }
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key)
}
