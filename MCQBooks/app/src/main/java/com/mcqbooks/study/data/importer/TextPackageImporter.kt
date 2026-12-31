package com.mcqbooks.study.data.importer

import com.mcqbooks.study.data.repo.findBookByImportName
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.mcqbooks.study.data.db.AppDatabase
import com.chaquo.python.Python
import org.json.JSONArray
import org.json.JSONObject
import com.mcqbooks.study.data.repo.LibraryRepositoryImpl
import com.mcqbooks.study.data.repo.SourceKind
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_PACKAGE_ENTRY_BYTES = 24 * 1024 * 1024

internal class TextPackageImporter(private val context: Context, private val database: AppDatabase) {
    private val library = LibraryRepositoryImpl(context, database)
    private data class Raw(
        val name: String,
        val json: ByteArray?,
        val txt: ByteArray?,
        val report: String?,
        val review: String?,
        val markdown: ByteArray? = null,
    )
    private data class MarkdownOutput(
        val book: TextPackageBook,
        val source: ByteArray,
        val manifest: String,
        val report: String,
        val review: String,
        val questionsJson: String,
    )
    private class Builder(val name: String) {
        var json: ByteArray? = null; var txt: ByteArray? = null
        var report: String? = null; var review: String? = null
        fun build() = Raw(name, json, txt, report, review)
    }

    suspend fun import(uri: Uri, onProgress: (ImportProgress) -> Unit): ImportSummary = withContext(Dispatchers.IO) {
        val display = displayName(uri)
        val packages = readPackages(uri, display)
        if (packages.isEmpty()) return@withContext ImportSummary(0, listOf(
            "No Markdown questions or extractor output were found. Choose a .md book, extractor ZIP, JSON, or Anki TXT file.",
        ))
        var imported = 0
        val messages = ArrayList<String>()
        packages.forEachIndexed { index, raw ->
            val workspace = File(context.cacheDir, "mcq-text-${UUID.randomUUID()}")
            try {
                if (!workspace.mkdirs()) throw IOException("Could not create temporary import folder")
                val markdown = raw.markdown?.let { extractMarkdown(raw.name, it, workspace) }
                val initial = markdown?.book ?: if (raw.json != null) {
                    TextPackageParser.parseJson(raw.json.toString(Charsets.UTF_8), raw.name, raw.report, raw.review)
                } else TextPackageParser.parseAnki(raw.txt?.toString(Charsets.UTF_8).orEmpty(), raw.name)
                val (name, dirName) = chooseTarget(initial.name)
                val sourceJsonText = markdown?.questionsJson ?: raw.json?.toString(Charsets.UTF_8)
                val editsFile = File(File(libraryDir(context), dirName), "local_question_edits.json")
                val effectiveJsonText = if (sourceJsonText != null && editsFile.isFile) {
                    applyLocalTextQuestionEdits(sourceJsonText, editsFile.readText(Charsets.UTF_8))
                } else sourceJsonText
                val parsed = if (effectiveJsonText != null) {
                    TextPackageParser.parseJson(effectiveJsonText, name, markdown?.report ?: raw.report, markdown?.review ?: raw.review)
                } else if (editsFile.isFile) withLocalEdits(initial, editsFile.readText(Charsets.UTF_8))
                else initial
                val book = parsed.copy(name = name)
                val stage = File(workspace, "stage")
                if (!stage.mkdirs()) throw IOException("Could not create staged book folder")
                val paths = ArrayList<String>(book.questions.size)
                onProgress(ImportProgress(name, index + 1, packages.size, 0, book.questions.size))
                val token = UUID.randomUUID().toString().replace("-", "")
                book.questions.forEachIndexed { qIndex, q ->
                    val path = "images/text_${token}_${qIndex + 1}.png"
                    TextPackageImageRenderer.render(q, File(stage, path))
                    val sidecar = JSONObject().apply {
                        put("qid", q.id)
                        put("number", q.number)
                        put("chapter_title", q.chapterTitle)
                        put("question", q.stem)
                        put("source", q.source)
                        put("options", JSONArray().apply {
                            q.options.forEach { (label, text) ->
                                put(JSONObject().put("label", label).put("text", text))
                            }
                        })
                    }
                    File(stage, path.removeSuffix(".png") + ".json").writeText(sidecar.toString(), Charsets.UTF_8)
                    paths += path
                    onProgress(ImportProgress(name, index + 1, packages.size, qIndex + 1, book.questions.size))
                }
                File(stage, "book.json").writeText(TextPackageParser.toBookJson(book, paths), Charsets.UTF_8)
                if (effectiveJsonText != null) File(stage, "questions_answers.json").writeText(effectiveJsonText, Charsets.UTF_8)
                markdown?.let { output ->
                    File(stage, "source.md").writeBytes(output.source)
                    File(stage, "import_manifest.json").writeText(output.manifest, Charsets.UTF_8)
                    File(stage, "validation_report.txt").writeText(output.report, Charsets.UTF_8)
                    File(stage, "needs_review.csv").writeText(output.review, Charsets.UTF_8)
                }
                install(stage, dirName, book)
                imported++
                book.warnings.forEach { messages += "$name: $it" }
            } catch (e: Exception) {
                messages += "${raw.name}: ${e.message ?: e.javaClass.simpleName}"
            } finally {
                workspace.deleteRecursively()
            }
        }
        ImportSummary(imported, messages)
    }

    private fun readPackages(uri: Uri, display: String): List<Raw> {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open selected file")
        val mime = context.contentResolver.getType(uri).orEmpty()
        val buffered = input.buffered()
        buffered.mark(4)
        val sig = ByteArray(4)
        val count = buffered.read(sig)
        buffered.reset()
        val isZip = display.endsWith(".zip", true) || mime.contains("zip", true) ||
            (count >= 2 && sig[0] == 'P'.code.toByte() && sig[1] == 'K'.code.toByte())
        if (!isZip) {
            val bytes = buffered.use { it.readLimited(MAX_PACKAGE_ENTRY_BYTES) }
            val stem = display.substringBeforeLast('.', display)
            val name = stem.takeUnless { it.equals("questions_answers", true) || it.equals("anki_import", true) }
                ?: "Imported MCQ Book"
            return when {
                display.endsWith(".md", true) || display.endsWith(".markdown", true) ->
                    listOf(Raw(name, null, null, null, null, bytes))
                display.endsWith(".txt", true) -> listOf(Raw(name, null, bytes, null, null))
                else -> listOf(Raw(name, bytes, null, null, null))
            }
        }

        val folders = LinkedHashMap<String, Builder>()
        ZipInputStream(buffered).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val path = entry.name.replace('\\', '/')
                if (!entry.isDirectory && path.split('/').none { it == ".." }) {
                    val filename = path.substringAfterLast('/')
                    val folder = path.substringBeforeLast('/', "").ifBlank { display.substringBeforeLast('.', display) }
                    val name = folder.substringAfterLast('/').ifBlank { "Imported MCQ Book" }
                    val b = folders.getOrPut(folder) { Builder(name) }
                    when (filename.lowercase()) {
                        "questions_answers.json" -> b.json = zip.readLimited(MAX_PACKAGE_ENTRY_BYTES)
                        "anki_import.txt" -> b.txt = zip.readLimited(MAX_PACKAGE_ENTRY_BYTES)
                        "validation_report.txt" -> b.report = zip.readLimited(MAX_PACKAGE_ENTRY_BYTES).toString(Charsets.UTF_8)
                        "needs_review.csv" -> b.review = zip.readLimited(MAX_PACKAGE_ENTRY_BYTES).toString(Charsets.UTF_8)
                    }
                }
                zip.closeEntry()
            }
        }
        return folders.values.map { it.build() }.filter { it.json != null || it.txt != null }
    }

    private fun extractMarkdown(name: String, source: ByteArray, workspace: File): MarkdownOutput {
        val sourceFile = File(workspace, "source.md")
        sourceFile.writeBytes(source)
        val outputDir = File(workspace, "extractor")
        if (!outputDir.mkdirs()) throw IOException("Could not create Markdown extractor output folder")
        MarkdownPythonRuntime.ensureStarted(context)
        val prefix = Regex("[^A-Za-z0-9]+")
            .replace(name, "")
            .uppercase()
            .take(8)
            .ifBlank { "Q" }
        val result = Python.getInstance().getModule("bridge")
            .callAttr("run_markdown_import", sourceFile.absolutePath, outputDir.absolutePath, prefix)
            .toString()
        val paths = JSONObject(result)
        fun read(key: String, required: Boolean = true): String {
            val file = File(paths.getString(key))
            if (!file.isFile) {
                if (required) throw IOException("Markdown extractor output is missing ${file.name}")
                return ""
            }
            return file.readText(Charsets.UTF_8)
        }
        val questionsJson = read("questions")
        val report = read("report")
        val review = read("review", required = false)
        val manifest = read("manifest")
        val book = TextPackageParser.parseJson(questionsJson, name, report, review)
        return MarkdownOutput(book, source, manifest, report, review, questionsJson)
    }

    private fun displayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0) return cursor.getString(column).orEmpty()
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Imported MCQ Book"
    }

    private suspend fun chooseTarget(requested: String): Pair<String, String> {
        val base = requested.trim().ifBlank { "Imported MCQ Book" }
        val existing = findBookByImportName(context, database, base)
        if (existing == null) return base to newDirName(base, database.bookDao().dirNames())
        if (existing.sourceKind == SourceKind.NONE.name && existing.style == "text") return base to existing.dirName
        val textName = "$base (text)"
        val textExisting = findBookByImportName(context, database, textName)
        if (textExisting == null) return textName to newDirName(textName, database.bookDao().dirNames())
        if (textExisting.sourceKind == SourceKind.NONE.name && textExisting.style == "text") return textName to textExisting.dirName
        var n = 2
        while (true) {
            val candidate = "$textName $n"
            val match = findBookByImportName(context, database, candidate)
            if (match == null) return candidate to newDirName(candidate, database.bookDao().dirNames())
            if (match.sourceKind == SourceKind.NONE.name && match.style == "text") return candidate to match.dirName
            n++
        }
    }

    private suspend fun install(stage: File, dirName: String, book: TextPackageBook) {
        val target = File(libraryDir(context), dirName)
        if (!target.isDirectory && !target.mkdirs()) throw IOException("Could not create library folder")
        val images = File(target, "images")
        if (!images.isDirectory && !images.mkdirs()) throw IOException("Could not create image folder")
        File(stage, "images").listFiles().orEmpty().forEach { it.copyTo(File(images, it.name), overwrite = false) }
        listOf("source.md", "import_manifest.json", "validation_report.txt", "needs_review.csv", "questions_answers.json")
            .forEach { name ->
                val source = File(stage, name)
                if (source.isFile) source.copyTo(File(target, name), overwrite = true)
            }
        val current = File(target, "book.json")
        val backup = File(target, "book.json.previous")
        if (backup.exists() && !backup.delete()) throw IOException("Could not clear previous import backup")
        if (current.exists() && !current.renameTo(backup)) throw IOException("Could not stage existing book data")
        try {
            val temporary = File(target, "book.json.import")
            File(stage, "book.json").copyTo(temporary, overwrite = true)
            if (!temporary.renameTo(current)) throw IOException("Could not install book data")
            library.registerExtractedBook(dirName, SourceKind.NONE, null)
            backup.delete()
        } catch (e: Exception) {
            current.delete()
            if (backup.exists()) backup.renameTo(current)
            throw e
        }
    }

    private fun InputStream.readLimited(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val n = read(buffer)
            if (n < 0) break
            total += n
            if (total > limit) throw IOException("Selected extractor file is too large")
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }
}
