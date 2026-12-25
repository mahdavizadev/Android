package com.mcqbooks.study.ui.facts

// Keep this as one shared Android-compatible pattern. The backslashes must not be removed:
// Android's regex engine requires literal opening AND closing braces to be escaped.
private val HIDDEN_FACT_PATTERN = Regex("""\{\{(.*?)\}\}""", RegexOption.DOT_MATCHES_ALL)

fun readerFactText(raw: String, hide: Boolean): String {
    if (!hide) return raw.replace("{{", "").replace("}}", "")
    if (HIDDEN_FACT_PATTERN.containsMatchIn(raw)) {
        return HIDDEN_FACT_PATTERN.replace(raw) { " ".repeat(it.value.length) }
    }
    val blank = " ".repeat(raw.length)
    return if (raw.contains("⚠")) "⚠ $blank" else blank
}

/** Remove only the delimiters. Answer text remains visible for printing. */
fun stripHiddenFactMarkup(value: String): String =
    value.replace("{{", "").replace("}}", "").trim()
