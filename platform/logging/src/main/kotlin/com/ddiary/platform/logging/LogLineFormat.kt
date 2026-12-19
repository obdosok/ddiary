package com.ddiary.platform.logging

import com.ddiary.common.LogEventCode
import com.ddiary.common.LogRecord
import com.ddiary.common.Severity
import com.ddiary.common.TraceId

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

    // Only `v1` lines are read; any other version is skipped like a malformed line.
    /** Reverses [format]; `null` for a line that is not a well-formed `v1` record (T11.26). */
    fun parse(line: String): LoggedRecord? {
        val fields = line.split(SEPARATOR)
        if (fields.size != FIELD_COUNT || fields[VERSION_INDEX] != VERSION) return null
        return try {
            val hasError = fields[TYPE_INDEX] != NULL_FIELD
            LoggedRecord(
                traceId = TraceId(fields[TRACE_ID_INDEX]).value,
                utcEpochMs = fields[EPOCH_INDEX].toLong(),
                severity = Severity.valueOf(fields[SEVERITY_INDEX]),
                eventCode = LogEventCode(fields[EVENT_CODE_INDEX]).value,
                repeatCount = fields[REPEAT_INDEX].toInt().also { require(it >= 1) },
                errorType = if (hasError) unescape(fields[TYPE_INDEX]) else null,
                stackTrace = if (hasError) unescape(fields[TRACE_INDEX]) else null,
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun unescape(value: String): String {
        val out = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index++]
            if (char != '\\') {
                out.append(char)
                continue
            }
            out.append(
                when (value.getOrNull(index++)) {
                    '\\' -> '\\'
                    't' -> '\t'
                    'n' -> '\n'
                    'r' -> '\r'
                    else -> throw IllegalArgumentException("Unknown escape in a log field")
                },
            )
        }
        return out.toString()
    }

    private fun escape(value: String): String = value
        .replace(BACKSLASH, ESCAPED_BACKSLASH)
        .replace(TAB, ESCAPED_TAB)
        .replace(LINE_FEED, ESCAPED_LINE_FEED)
        .replace(CARRIAGE_RETURN, ESCAPED_CARRIAGE_RETURN)

    private const val FIELD_COUNT = 8
    private const val VERSION_INDEX = 0
    private const val TRACE_ID_INDEX = 1
    private const val EPOCH_INDEX = 2
    private const val SEVERITY_INDEX = 3
    private const val EVENT_CODE_INDEX = 4
    private const val REPEAT_INDEX = 5
    private const val TYPE_INDEX = 6
    private const val TRACE_INDEX = 7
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
