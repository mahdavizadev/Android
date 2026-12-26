package com.mcqbooks.study.engine

import android.graphics.Bitmap

/** The pages of a stored book source, for the page viewer and the manual cutter. */
interface BookPages : java.io.Closeable {
    val count: Int

    /** Renders page [page] (0-based) at [widthPx] pixels wide, white background. Thread-safe. */
    fun render(page: Int, widthPx: Int): Bitmap
}
