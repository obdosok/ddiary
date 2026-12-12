package com.ddiary.common

/**
 * Redacts instead of stripping: frames and exception types stay debuggable, while dropping
 * header-shaped continuation lines keeps a multi-line message (e.g. a JWT-shaped token) from
 * leaking as a header line (ADR 0008 Decision 5, journal D93).
 */
fun redactCauseChain(throwable: Throwable): String =
    throwable.stackTraceToString()
        .lineSequence()
        .mapIndexedNotNull { index, line -> redactLine(line, isFirstLine = index == 0) }
        .joinToString("\n")

// Frame: "at pkg.Class.method(File.kt:12)" — the dotted method part keeps message lines
// that merely start with "at " out of the output (ADR 0008 Decision 5).
private val framePattern = Regex("""^\s*at\s+[^\s(]+\.[^\s(]+\(.*\)$""")

private val headerPattern = Regex(
    """^(\s*(?:Caused by|Suppressed):\s*)?([A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*)+)((?::\s.*)?)$""",
)

private fun redactLine(line: String, isFirstLine: Boolean): String? = when {
    framePattern.matches(line) -> line
    else -> acceptedHeader(line, isFirstLine)
}

private fun acceptedHeader(line: String, isFirstLine: Boolean): String? {
    val match = headerPattern.matchEntire(line) ?: return null
    val (prefix, typeName, message) = match.destructured
    return if (isFirstLine || prefix.isNotEmpty()) prefix + typeName + redactedSuffix(message) else null
}

private fun redactedSuffix(message: String): String = if (message.isEmpty()) "" else ": [redacted]"
