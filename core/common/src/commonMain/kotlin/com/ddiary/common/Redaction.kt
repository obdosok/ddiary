package com.ddiary.common

/**
 * Renders [throwable]'s cause chain as exception type names + stack frames only, replacing every
 * cause message with the fixed `[redacted]` token (ADR 0008 Decision 5, journal D93). Lines that
 * are neither an exception header nor a stack frame are dropped, so a multi-line message can never
 * leak through a continuation line; adapters only ever receive this pre-redacted string.
 */
fun redactCauseChain(throwable: Throwable): String =
    throwable.stackTraceToString()
        .lineSequence()
        .mapNotNull(::redactLine)
        .joinToString("\n")

// Frame: "at pkg.Class.method(File.kt:12)" — the dotted method part keeps message lines
// that merely start with "at " out of the output (ADR 0008 Decision 5).
private val framePattern = Regex("""^\s*at\s+[^\s(]+\.[^\s(]+\(.*\)$""")

// Header: an exception class line, optionally preceded by "Caused by:"/"Suppressed:", with an
// optional message that is replaced by the redaction token; any other line is dropped because
// it can only be message continuation text (ADR 0008 Decision 5).
private val headerPattern = Regex(
    """^(\s*(?:Caused by|Suppressed):\s*)?([A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*)+)((?::\s.*)?)$""",
)

private fun redactLine(line: String): String? = when {
    framePattern.matches(line) -> line
    else -> headerPattern.matchEntire(line)?.let { match ->
        val (prefix, typeName, message) = match.destructured
        prefix + typeName + if (message.isEmpty()) "" else ": [redacted]"
    }
}
