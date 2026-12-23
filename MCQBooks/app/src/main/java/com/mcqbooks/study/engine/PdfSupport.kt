package com.mcqbooks.study.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * One open PDF. PdfRenderer allows only one open page at a time, so every call that
 * opens a page runs under one lock: the class is thread-safe.
 */
internal class PdfDoc(file: File) : Closeable {
    private val lock = Any()
    private val fd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer: PdfRenderer = try {
        PdfRenderer(fd)
    } catch (e: Exception) {
        try {
            fd.close()
        } catch (ignored: IOException) {
        }
        throw e
    }

    val pageCount: Int
        get() = synchronized(lock) { renderer.pageCount }

    fun renderAtDpi(index: Int, dpi: Int, mode: Int): Bitmap =
        renderPage(index, mode) { w, h -> PageMath.sizeAtDpi(w, h, dpi) }

    fun renderAtWidth(index: Int, widthPx: Int, mode: Int): Bitmap =
        renderPage(index, mode) { w, h -> PageMath.sizeAtWidth(w, h, widthPx) }

    private fun renderPage(index: Int, mode: Int, size: (Int, Int) -> Pair<Int, Int>): Bitmap =
        synchronized(lock) {
            val page = renderer.openPage(index)
            try {
                val (w, h) = size(page.width, page.height)
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, mode)
                } catch (e: Throwable) {
                    bitmap.recycle()
                    throw e
                }
                bitmap
            } finally {
                page.close()
            }
        }

    override fun close() {
        synchronized(lock) {
            try {
                renderer.close()
            } finally {
                try {
                    fd.close()
                } catch (ignored: IOException) {
                }
            }
        }
    }
}

/** Gives the Python extractor lossless PNG pages at 200 dpi, white background. */
class PdfPageProvider(file: File) : PageProvider, Closeable {
    private val doc = PdfDoc(file)
    private val total: Int = doc.pageCount

    override fun count(): Int = total

    override fun name(i: Int): String = String.format(Locale.ROOT, "p%04d", i + 1)

    override fun renderPng(i: Int, dpi: Int): ByteArray {
        val bitmap = doc.renderAtDpi(i, dpi, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
        try {
            val out = ByteArrayOutputStream(1 shl 20)
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                throw IOException("PNG encoding failed for page $i")
            }
            return out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    override fun close() {
        doc.close()
    }
}

internal class PdfBookPages(file: File) : BookPages {
    private val doc = PdfDoc(file)
    override val count: Int = doc.pageCount

    override fun render(page: Int, widthPx: Int): Bitmap =
        doc.renderAtWidth(page, widthPx, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

    override fun close() {
        doc.close()
    }
}

/** Pages that are plain picture files, already in reading order. */
internal class ImageFolderPages(private val files: List<File>) : BookPages {
    override val count: Int = files.size

    override fun render(page: Int, widthPx: Int): Bitmap {
        val file = files[page]
        val target = widthPx.coerceAtLeast(1)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Cannot read picture ${file.name}")
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap = BitmapFactory.decodeFile(file.path, options)
            ?: throw IOException("Cannot decode picture ${file.name}")
        if (bitmap.hasAlpha()) {
            val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(flat)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(bitmap, 0f, 0f, null)
            bitmap.recycle()
            bitmap = flat
        }
        if (bitmap.width == target) return bitmap
        val height = (bitmap.height.toLong() * target / bitmap.width).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, target, height, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    override fun close() {
        // Nothing stays open.
    }
}
