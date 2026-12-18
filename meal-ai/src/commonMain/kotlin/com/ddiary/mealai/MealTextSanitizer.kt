package com.ddiary.mealai

/**
 * Plain-text rules for model-written names and notes (OWASP LLM05, docs/specs/0002-meal-ai.md).
 * Linear scans only; no backtracking patterns.
 */
internal object MealTextSanitizer {
    private const val SPACE_CODE = 0x20
    private const val DEL_CODE = 0x7F
    private const val LAST_C1_CODE = 0x9F
    private val urlMarkers = listOf("http://", "https://", "www.")
    private val markdownMarkers = listOf("](", "```", "~~~")

    private fun Char.isIsoControl(): Boolean = code < SPACE_CODE || code in DEL_CODE..LAST_C1_CODE

    private fun Char.isBidiOrInvisible(): Boolean =
        this in '\u200B'..'\u200F' || this in '\u202A'..'\u202E' || this in '\u2066'..'\u2069' ||
            this == '\u061C' || this == '\u2060' || this == '\uFEFF'

    /** Drops control and bidirectional-override characters (tab and line breaks become a space), then trims. */
    fun clean(text: String): String = buildString(text.length) {
        for (c in text) {
            when {
                c == '\t' || c == '\n' || c == '\r' -> append(' ')
                c.isIsoControl() || c.isBidiOrInvisible() -> Unit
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
