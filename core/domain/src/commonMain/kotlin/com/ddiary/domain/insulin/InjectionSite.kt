package com.ddiary.domain.insulin

/**
 * Where an injection was given; [value] is persisted (see docs/spec.md#311-record-fields-level-a).
 * Extensible like `SourceId` so custom sites and lipodystrophy zones need no code change.
 */
data class InjectionSite(val value: String) {
    init {
        require(value.isNotBlank() && value == value.trim()) {
            "Injection site must be non-blank and trimmed"
        }
    }

    companion object {
        val ABDOMEN = InjectionSite("abdomen")
        val ARM = InjectionSite("arm")
        val THIGH = InjectionSite("thigh")
    }
}
