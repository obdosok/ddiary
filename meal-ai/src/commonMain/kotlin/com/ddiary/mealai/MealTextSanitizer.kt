package com.ddiary.mealai

/**
 * Plain-text rules for model-written names and notes (OWASP LLM05, docs/specs/0002-meal-ai.md).
 * Linear scans only; no backtracking patterns.
 */
internal object MealTextSanitizer {
    private val bidiAndInvisible: Set<Char> = setOf(
        '\u061C', '\u200B', '\u200C', '\u200D', '\u200E', '\u200F',
        '\u202A', '\u202B', '\u202C', '\u202D', '\u202E',
        '\u2060', '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF',
    )
    private val urlMarkers = listOf("http://", "https://", "www.")
    private val markdownMarkers = listOf("](", "```", "~~~")

    /** Drops control and bidirectional-override characters (tab and line breaks become a space), then trims. */
    fun clean(text: String): String = buildString(text.length) {
        for (c in text) {
            when {
                c == '\t' || c == '\n' || c == '\r' -> append(' ')
                c.code < 0x20 || c.code in 0x7F..0x9F || c in bidiAndInvisible -> Unit
                else -> append(c)
            }
        }
    }.trim()

    /** A short reason when [text] is not plain text (URL, e-mail, markup, Markdown link, code fence), else null. */
    fun nonPlainReason(text: String): String? {
        val lower = text.lowercase()
        return when {
            urlMarkers.any { lower.contains(it) } -> "contains a URL"
            hasEmail(text) -> "contains an e-mail address"
            hasMarkup(text) -> "contains markup"
            markdownMarkers.any { text.contains(it) } -> "contains a Markdown link or code fence"
            else -> null
        }
    }

    private fun hasMarkup(text: String): Boolean = text.indices.any { i ->
        text[i] == '<' && text.getOrNull(i + 1)?.let { it.isLetter() || it == '/' || it == '!' || it == '?' } == true
    }

    private fun hasEmail(text: String): Boolean = text.split(' ').any { token ->
        val at = token.indexOf('@')
        at > 0 && token.indexOf('.', at + 2) in (at + 2) until token.length - 1
    }
}
