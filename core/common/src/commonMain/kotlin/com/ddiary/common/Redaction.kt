package com.ddiary.common

/**
 * Renders [throwable]'s cause chain as exception type names + stack frames only, replacing every
 * cause message with the fixed `[redacted]` token (ADR 0008 Decision 5, journal D93). A line is
 * kept as an exception header only when it is the first line of the trace or carries a
 * `Caused by:`/`Suppressed:` prefix; every other non-frame line is dropped, so a multi-line
 * message continuation can never pass through as a header-shaped line; adapters only ever
 * receive this pre-redacted string.
 */
fun redactCauseChain(throwable: Throwable): String =
    throwable.stackTraceToString()
        .lineSequence()
        .mapIndexedNotNull { index, line -> redactLine(line, isFirstLine = index == 0) }
        .joinToString("\n")

// Frame: "at pkg.Class.method(File.kt:12)" — the dotted method part keeps message lines
// that merely start with "at " out of the output (ADR 0008 Decision 5).
private val framePattern = Regex("""^\s*at\s+[^\s(]+\.[^\s(]+\(.*\)$""")

// Header: an exception class line, optionally preceded by "Caused by:"/"Suppressed:", with an
// optional message that is replaced by the redaction token (ADR 0008 Decision 5).
private val headerPattern = Regex(
    """^(\s*(?:Caused by|Suppressed):\s*)?([A-Za-z_$][A-Za-z0-9_$]*(?:\.[A-Za-z_$][A-Za-z0-9_$]*)+)((?::\s.*)?)$""",
)

// Only the first trace line or a "Caused by:"/"Suppressed:"-prefixed line may be accepted as a
// header: any other header-shaped line is message continuation text (e.g. a JWT-shaped token)
// and would leak verbatim, so it is dropped (ADR 0008 Decision 5, journal D93).
private fun redactLine(line: String, isFirstLine: Boolean): String? = when {
    framePattern.matches(line) -> line
    else -> headerPattern.matchEntire(line)?.let { match ->
        val (prefix, typeName, message) = match.destructured
        if (isFirstLine || prefix.isNotEmpty()) {
            prefix + typeName + if (message.isEmpty()) "" else ": [redacted]"
        } else {
            null
        }
    }
}
