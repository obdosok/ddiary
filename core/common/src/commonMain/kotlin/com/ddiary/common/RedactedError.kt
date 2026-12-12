package com.ddiary.common

/**
 * Exception data a log record may carry: the fully qualified [typeName] and the pre-redacted
 * [stackTrace] produced by [redactCauseChain] (ADR 0008 Decisions 4 and 5, journal D94). The
 * constructor is private — not even a `data class` `copy()` can forge one — so [from] is the only
 * way to build an instance, and it applies redaction itself: no caller can put a raw message or
 * trace string into a record.
 */
class RedactedError private constructor(
    val typeName: String,
    val stackTrace: String,
) {
    override fun equals(other: Any?): Boolean =
        other is RedactedError && typeName == other.typeName && stackTrace == other.stackTrace

    override fun hashCode(): Int = 31 * typeName.hashCode() + stackTrace.hashCode()

    override fun toString(): String = "RedactedError(typeName=$typeName, stackTrace=$stackTrace)"

    companion object {
        fun from(throwable: Throwable): RedactedError =
            RedactedError(throwable.javaClass.name, redactCauseChain(throwable))
    }
}
