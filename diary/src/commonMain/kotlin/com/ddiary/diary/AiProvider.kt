package com.ddiary.diary

/** Provider presets with their OpenAI-compatible base URLs (ADR 0006); [CUSTOM] takes the user's `https://` URL. */
enum class AiProvider(val code: String, val label: String?, val baseUrl: String?) {
    OPENAI("openai", "OpenAI", "https://api.openai.com/v1"),
    ANTHROPIC("anthropic", "Anthropic", "https://api.anthropic.com/v1"),
    GEMINI("gemini", "Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai"),
    CUSTOM("custom", null, null),
    ;

    /** The name shown in dialogs; a custom provider is named by its host. */
    fun displayName(host: String): String = label ?: host

    companion object {
        fun fromCode(code: String?): AiProvider? = entries.firstOrNull { it.code == code }
    }
}

private const val HTTPS_PREFIX = "https://"
private const val AUTHORITY_END = "/?#"

/**
 * The lower-case host of an `https://` base URL, or null for anything else: plain http, whitespace, user info
 * (`@`), a non-numeric port, or a host outside `[a-z0-9.-]`. The port and path are dropped.
 */
fun aiHostOf(baseUrl: String?): String? {
    val text = baseUrl?.trim().orEmpty()
    val authority = text.substring(minOf(HTTPS_PREFIX.length, text.length)).takeWhile { it !in AUTHORITY_END }
    val port = authority.substringAfter(':', missingDelimiterValue = "")
    val host = authority.substringBefore(':').lowercase()
    val wellFormed = text.startsWith(HTTPS_PREFIX, ignoreCase = true) &&
        text.none { it.isWhitespace() } &&
        '@' !in authority &&
        port.all { it in '0'..'9' } &&
        host.isNotEmpty() && host.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }
    return host.takeIf { wellFormed }
}
