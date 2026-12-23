package com.mcqbooks.study.data.importer

import android.content.Context
import java.io.File

/** Where imported books live: filesDir/library/<dirName>/... */
fun libraryDir(context: Context): File = File(context.filesDir, "library")

/**
 * Turns a book name (often Persian) into a safe, unused folder name.
 * Android limits a file name to 255 bytes, and Persian letters take 2 bytes each.
 */
fun newDirName(bookName: String, taken: Collection<String>): String {
    val cleaned = bookName
        .map { if (it == '/' || it == '\\' || it.isISOControl()) '_' else it }
        .joinToString("")
        .trim()
        .trimStart('.')
        .take(80)
        .ifEmpty { "book" }
    val used = taken.map { it.lowercase() }.toSet()
    var candidate = cleaned
    var n = 2
    while (candidate.lowercase() in used) {
        candidate = "$cleaned ($n)"
        n++
    }
    return candidate
}
