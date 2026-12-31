package com.mcqbooks.study.ui.facts

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The running page count. */
internal class FactsPrintJob {
    var job: Job? = null
}

/**
 * Counts pages by making the PDF once in the cache. Only one count runs: a new one stops the old one.
 */
internal fun FactsFrame.countPdf() {
    val previous = ui.printJob.job
    previous?.cancel()
    ui.printCounted = false
    val size = ui.pdfTextSize
    val selection = ui.printSelection
    val join = ui.joinBooks
    val face = ui.pdfFace
    val algorithms = ui.algorithmsAtEnd
    val hard = currentHard
    ui.printJob.job = scope.launch {
        previous?.join()
        try {
            val source = ui.pdfFacts
                ?: withContext(Dispatchers.IO) { repo.allFactsForPdf().filterNot { it.deleted } }
            ui.pdfFacts = source
            val ready = countedPdf(context.cacheDir)
            val part = File(ready.path + ".part")
            val summary = withContext(Dispatchers.IO) {
                // An older count must never be saved for the new options.
                ready.delete()
                // Only facts that have a picture are read again from the database.
                val pictures = repo.imageIds()
                val store = com.mcqbooks.study.data.repo.StarredStore(context)
                val picked = store.picked()
                val starred = store.load().filter { it.key in picked }
                    .sortedWith(compareBy({ it.book }, { it.q.chapter }, { it.q.number }))
                    .map { s ->
                        StarredPrint(
                            s.book, "${s.book} · ch ${s.q.chapter} · Q ${s.q.number}",
                            s.q.imagePath?.let { File(s.dir, it) }, s.q.answerLabel, s.q.answerImagePath?.let { File(s.dir, it) },
                        )
                    }
                val renderer = FactsPrintPdfRenderer(
                    size, selection,
                    imageLoader = { id -> if (id in pictures) repo.imageForPdf(id) else null },
                    joinBooks = join, face = face,
                    checkCancelled = { ensureActive() },
                    starred = starred,
                    algorithmsAtEnd = algorithms,
                )
                val result = part.outputStream().use { renderer.write(source, hard, it) }
                // Only a complete file gets the name that Save reads.
                if (result.totalPages > 0) check(part.renameTo(ready)) { "Could not keep the PDF. Free some space." }
                result
            }
            ui.printSummary = summary
            ui.printCounted = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            ui.pdfFacts = null
            message = error.message ?: "Pages could not be counted. Close this window and open Print again."
        }
    }
}
