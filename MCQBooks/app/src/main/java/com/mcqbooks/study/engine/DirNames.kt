package com.mcqbooks.study.engine

import java.util.Locale

/** Pure helpers for folder names and picture ordering. No Android classes. */
object DirNames {
    const val MAX_LENGTH = 60
    const val FALLBACK = "Book"

    private val forbidden = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "bmp")

    private fun isBidiControl(ch: Char): Boolean =
        ch == '\u200E' || ch == '\u200F' || ch == '\u061C' ||
            ch in '\u202A'..'\u202E' || ch in '\u2066'..'\u2069'

    /**
     * Makes a text safe as a folder name: no path characters, no control or direction
     * marks, single spaces, no leading or trailing dots, at most [MAX_LENGTH] characters.
     * Persian letters and the zero-width non-joiner are kept.
     */
    fun sanitize(raw: String?, fallback: String = FALLBACK): String {
        if (raw == null) return fallback
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when {
                ch in forbidden -> sb.append(' ')
                ch.isISOControl() -> sb.append(' ')
                isBidiControl(ch) -> Unit
                ch.isWhitespace() -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        var s = sb.toString().replace(Regex(" +"), " ").trim(' ', '.')
        s = truncate(s).trim(' ', '.')
        return if (s.isEmpty()) fallback else s
    }

    private fun truncate(s: String): String {
        if (s.codePointCount(0, s.length) <= MAX_LENGTH) return s
        return s.substring(0, s.offsetByCodePoints(0, MAX_LENGTH))
    }

    /** A folder name from a picked file name: drops a trailing .pdf, then sanitizes. */
    fun fromFileName(fileName: String?, fallback: String = FALLBACK): String {
        val trimmed = fileName?.trim()
        val base = if (trimmed != null && trimmed.endsWith(".pdf", ignoreCase = true)) trimmed.dropLast(4) else trimmed
        return sanitize(base, fallback)
    }

    /** [base] if free, otherwise "base (2)", "base (3)" ... */
    fun unique(base: String, taken: (String) -> Boolean): String {
        if (!taken(base)) return base
        var n = 2
        while (n <= 10_000) {
            val candidate = "$base ($n)"
            if (!taken(candidate)) return candidate
            n++
        }
        return "$base (${System.nanoTime()})"
    }

    /** File extension for a picture (from its name or mime type), or null if it is no picture. */
    fun imageExtension(displayName: String?, mime: String?): String? {
        val ext = displayName?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
        if (!ext.isNullOrEmpty() && ext in imageExtensions) return if (ext == "jpeg") "jpg" else ext
        return when (mime?.lowercase(Locale.ROOT)) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/bmp", "image/x-ms-bmp" -> "bmp"
            else -> null
        }
    }

    /** Name of the n-th copied page picture (0-based index): 0001.jpg, 0002.png ... */
    fun pageFileName(index: Int, extension: String): String =
        String.format(Locale.ROOT, "%04d.%s", index + 1, extension)

    /** Human order: "p2" before "p10", case-insensitive. */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var ei = i
                while (ei < a.length && a[ei].isDigit()) ei++
                var ej = j
                while (ej < b.length && b[ej].isDigit()) ej++
                val na = a.substring(i, ei).trimStart('0')
                val nb = b.substring(j, ej).trimStart('0')
                if (na.length != nb.length) return na.length.compareTo(nb.length)
                val c = na.compareTo(nb)
                if (c != 0) return c
                i = ei
                j = ej
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }
}
