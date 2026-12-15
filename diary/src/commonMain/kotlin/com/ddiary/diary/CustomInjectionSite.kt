package com.ddiary.diary

/**
 * A user-defined injection site persisted in `injection_site` (docs/specs/0003-core-data.md;
 * D130). [id] is stored on records as the site's `InjectionSite.value`, never its [name], so a
 * rename never changes existing records.
 */
data class CustomInjectionSite(
    val id: String,
    val name: String,
    val isHidden: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "Injection site id must be non-blank" }
        require(name.isNotBlank()) { "Injection site name must be non-blank" }
    }
}
