package com.ddiary.common

/**
 * Buildable only from a `Throwable` via [from], which redacts on construction, so no caller can
 * put a raw message or trace string into a record (ADR 0008 Decision 5, journal D94).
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
        /** Rebuilds an error read back from the app's own log, whose trace was already redacted when it was written. */
        fun fromLogged(typeName: String, stackTrace: String): RedactedError = RedactedError(typeName, stackTrace)

        fun from(throwable: Throwable): RedactedError =
            RedactedError(
                throwable::class.qualifiedName ?: throwable::class.simpleName ?: "Throwable",
                redactCauseChain(throwable),
            )
    }
}
