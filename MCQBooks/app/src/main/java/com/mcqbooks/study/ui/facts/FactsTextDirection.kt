package com.mcqbooks.study.ui.facts

/** True when any Persian/Arabic-script letter occurs, regardless of its position. */
internal fun containsPersianArabic(text: String): Boolean = text.any { ch ->
    ch.isLetter() && (ch in '\u0600'..'\u06FF' ||
        ch in '\u0750'..'\u077F' ||
        ch in '\u08A0'..'\u08FF' ||
        ch in '\uFB50'..'\uFDFF' ||
        ch in '\uFE70'..'\uFEFF')
}
