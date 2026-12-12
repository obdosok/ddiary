package com.ddiary.common

/**
 * Extensible lowercase dotted `component.event` code — the `SourceId` pattern with no central
 * enum, so new sources and components add codes without editing a shared list
 * (ADR 0008 Decision 6). At least one dot; segments are lowercase letters, digits, and
 * underscores starting with a letter — e.g. `ble.connection_lost`, `llm.timeout`.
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
