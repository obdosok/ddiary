package com.ddiary.platform.logging

import com.ddiary.common.LogRecord

internal object LogLineFormat {
    const val TRUNCATED_MARKER = "[truncated]"

    fun format(record: LogRecord, maxTraceChars: Int): String = listOf(
        VERSION,
        record.traceId.value,
        record.utcEpochMs.toString(),
        record.severity.name,
        record.eventCode.value,
        record.repeatCount.toString(),
        escape(record.error?.typeName ?: NULL_FIELD),
        traceField(record.error?.stackTrace, maxTraceChars),
    ).joinToString(SEPARATOR)

    private fun traceField(stackTrace: String?, maxTraceChars: Int): String {
        if (stackTrace == null) return NULL_FIELD
        val escaped = escape(stackTrace)
        return if (escaped.length <= maxTraceChars) escaped else truncated(escaped, maxTraceChars)
    }

    // A cut must stay one decodable escape sequence stream: a split escape or surrogate pair would
    // corrupt the field, so back off to the nearest safe boundary (T06.10, D105, spec 0005 section 7).
    internal fun truncated(escaped: String, maxTraceChars: Int): String {
        var end = maxTraceChars
        while (end > 0 && escaped[end - 1] == '\\') end--
        if (end > 0 && escaped[end - 1].isHighSurrogate()) end--
        return escaped.take(end) + TRUNCATED_MARKER
    }

    private fun escape(value: String): String = value
        .replace(BACKSLASH, ESCAPED_BACKSLASH)
        .replace(TAB, ESCAPED_TAB)
        .replace(LINE_FEED, ESCAPED_LINE_FEED)
        .replace(CARRIAGE_RETURN, ESCAPED_CARRIAGE_RETURN)

    private const val VERSION = "v1"
    private const val NULL_FIELD = "-"
    private const val SEPARATOR = "\t"
    private const val BACKSLASH = "\\"
    private const val ESCAPED_BACKSLASH = "\\\\"
    private const val TAB = "\t"
    private const val ESCAPED_TAB = "\\t"
    private const val LINE_FEED = "\n"
    private const val ESCAPED_LINE_FEED = "\\n"
    private const val CARRIAGE_RETURN = "\r"
    private const val ESCAPED_CARRIAGE_RETURN = "\\r"
}
