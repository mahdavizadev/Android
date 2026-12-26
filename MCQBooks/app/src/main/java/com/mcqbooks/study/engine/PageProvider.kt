package com.mcqbooks.study.engine

import java.util.concurrent.atomic.AtomicBoolean

/**
 * What the Python extractor calls to get pages of a PDF. Called from Python (Chaquopy),
 * so the method names must not change.
 */
interface PageProvider {
    fun count(): Int
    fun name(i: Int): String
    fun renderPng(i: Int, dpi: Int): ByteArray
}

/** Python calls onProgress(page, total, questions). */
class ProgressSink(private val sink: (page: Int, total: Int, questions: Int) -> Unit) {
    fun onProgress(page: Int, total: Int, questions: Int) {
        try {
            sink(page, total, questions)
        } catch (e: Exception) {
            // Progress is cosmetic: never let it break the extraction.
        }
    }
}

/** Python polls isCancelled(). */
class CancelFlag {
    private val flag = AtomicBoolean(false)
    fun cancel() {
        flag.set(true)
    }

    fun isCancelled(): Boolean = flag.get()
}
