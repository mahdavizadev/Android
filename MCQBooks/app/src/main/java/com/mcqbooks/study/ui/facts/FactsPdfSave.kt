package com.mcqbooks.study.ui.facts

import java.io.File
import java.io.OutputStream

/** The finished PDF of the last page count. A fixed place, so it is still found after a screen rebuild. */
internal fun countedPdf(cacheDir: File) = File(cacheDir, "facts-print.pdf")

/**
 * Writes [ready] to [out]. If it is not there, [rebuild] makes the PDF in a spare file first.
 * Fails instead of leaving an empty file that looks saved.
 */
internal fun savePdf(ready: File, out: OutputStream, rebuild: (File) -> Unit) {
    val source = if (ready.length() > 0) ready else File(ready.path + ".rebuild").also(rebuild)
    check(source.length() > 0) { "The PDF was not saved. Open Print again." }
    source.inputStream().use { it.copyTo(out) }
    out.flush()
    source.delete()
}
