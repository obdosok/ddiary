package com.ddiary.common

/**
 * No central enum: new sources and components add codes without editing a shared list
 * (ADR 0008 Decision 6).
 */
data class LogEventCode(val value: String) {
    init {
        require(value.matches(FORMAT)) {
            "Log event code must be lowercase dotted 'component.event' segments"
        }
    }

    private companion object {
        val FORMAT = Regex("[a-z][a-z0-9_]*(?:\\.[a-z][a-z0-9_]*)+")
    }
}
