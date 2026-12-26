package com.mcqbooks.study.ui.facts

/** True when any Persian/Arabic-script letter occurs, regardless of its position. */
internal fun containsPersianArabic(text: String): Boolean = text.any { ch ->
    ch.isLetter() && (ch in '\u0600'..'\u06FF' ||
        ch in '\u0750'..'\u077F' ||
        ch in '\u08A0'..'\u08FF' ||
        ch in '\uFB50'..'\uFDFF' ||
        ch in '\uFE70'..'\uFEFF')
}

private const val LRI = '\u2066'
private const val RLI = '\u2067'
private const val PDI = '\u2069'
private const val SUFFIXES = "+-%°′²³⁺⁻₀₁₂₃₄"
private const val SIGNS = "+-−±~≈<>≤≥↑↓"

internal fun isolateLtr(text: String): String = "$LRI$text$PDI"

/** Isolates each whole English phrase (never word by word) inside right-to-left text. */
internal fun readerBidiText(text: String, rtl: Boolean): String {
    if (!rtl) return text
    return buildString {
        var from = 0
        for (i in 0..text.length) {
            if (i < text.length && !isBoundary(text[i])) continue
            if (i > from) {
                val lineStart = from == 0 || text[from - 1] == '\n'
                append(isolateSegment(text.substring(from, i), lineStart))
            }
            if (i < text.length) append(text[i])
            from = i + 1
        }
    }
}

/** For Persian text placed inside an English label such as "Ch 1: …". */
internal fun embeddedBidiText(text: String): String =
    if (containsPersianArabic(text)) "$RLI${readerBidiText(text, true)}$PDI" else text

/** Persian/Arabic characters, new lines and direction marks end an English phrase. */
private fun isBoundary(c: Char): Boolean =
    c in '\u0590'..'\u08FF' || c in '\uFB1D'..'\uFDFF' || c in '\uFE70'..'\uFEFE' || c == '\n' ||
        c == '\u200E' || c == '\u200F' || c in '\u202A'..'\u202E' || c in '\u2066'..'\u2069'

private fun isLatin(c: Char): Boolean =
    c.isLetter() && (c <= '\u024F' || c in '\u0370'..'\u03FF' || c in '\u1E00'..'\u1EFF')

private fun isAsciiDigit(c: Char): Boolean = c in '0'..'9'

private fun signStart(s: String, start: Int, lineStart: Boolean): Int {
    if (start == 0 || s[start - 1] !in SIGNS) return start
    val detached = if (start >= 2) s[start - 2].isWhitespace() || s[start - 2] == '(' else lineStart
    return if (detached) start - 1 else start
}

private fun isolateNumbers(s: String, lineStart: Boolean): String = buildString {
    var copied = 0
    var i = 0
    while (i < s.length) {
        if (!isAsciiDigit(s[i])) { i++; continue }
        var end = i + 1
        while (end < s.length && (isAsciiDigit(s[end]) ||
                (s[end] in ".,:/-–" && end + 1 < s.length && isAsciiDigit(s[end + 1])))) end++
        while (end < s.length && s[end] in "%+") end++
        val start = maxOf(signStart(s, i, lineStart), copied)
        appendRange(s, copied, start)
        append(isolateLtr(s.substring(start, end)))
        copied = end
        i = end
    }
    appendRange(s, copied, s.length)
}

private fun isolateSegment(s: String, lineStart: Boolean): String {
    if (s.none(::isLatin)) return isolateNumbers(s, lineStart)
    var start = s.indexOfFirst { isLatin(it) || isAsciiDigit(it) }
    var end = s.indexOfLast { isLatin(it) || isAsciiDigit(it) } + 1
    val partners = bracketPartners(s)
    var i = start
    while (i < end) {
        if (s[i] in "()[]{}") {
            val partner = partners[i]
            // No partner here: the bracket belongs to the Persian sentence, or is "1)".
            if (partner == null) {
                return isolateSegment(s.substring(0, i), lineStart) + s[i] +
                    isolateSegment(s.substring(i + 1), false)
            }
            // A bracket opened before the first Latin character belongs to the RTL sentence.
            if (partner >= end) end = partner + 1
        }
        i++
    }
    while (end < s.length && s[end] in SUFFIXES) end++
    start = signStart(s, start, lineStart)
    return s.substring(0, start) + isolateLtr(s.substring(start, end)) + s.substring(end)
}

private fun bracketPartners(s: String): Map<Int, Int> {
    val partners = HashMap<Int, Int>()
    val openers = ArrayList<Int>()
    s.forEachIndexed { i, c ->
        val opener: Char? = when (c) { ')' -> '('; ']' -> '['; '}' -> '{'; else -> null }
        if (c == '(' || c == '[' || c == '{') openers.add(i)
        else if (opener != null && openers.isNotEmpty() && s[openers.last()] == opener) {
            val j = openers.removeAt(openers.lastIndex)
            partners[i] = j
            partners[j] = i
        }
    }
    return partners
}

private fun StringBuilder.appendRange(s: String, start: Int, end: Int) {
    if (end > start) append(s, start, end)
}
