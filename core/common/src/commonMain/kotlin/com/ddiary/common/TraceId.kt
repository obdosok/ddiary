package com.ddiary.common

/**
 * Created once per entry point via [IdGenerator] and carried through every layer of that
 * operation, so one id reconstructs an operation's full stack trace (ADR 0008 Decision 2).
 */
data class TraceId(val value: String) {
    init {
        require(value.matches(FORMAT)) {
            "Trace id must be lowercase alphanumeric segments separated by single hyphens"
        }
    }

    private companion object {
        val FORMAT = Regex("[a-z0-9]+(?:-[a-z0-9]+)*")
    }
}
