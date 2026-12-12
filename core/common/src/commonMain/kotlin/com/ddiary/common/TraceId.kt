package com.ddiary.common

/**
 * Correlation id for one operation, created once per entry point via [IdGenerator] and carried
 * through every layer of that operation (ADR 0008 Decision 2). Documented format: lowercase
 * alphanumeric segments joined by single hyphens (e.g. `id-1`, a lowercase UUID), so
 * [IdGenerator.nextId] implementations must produce ids of this shape.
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
