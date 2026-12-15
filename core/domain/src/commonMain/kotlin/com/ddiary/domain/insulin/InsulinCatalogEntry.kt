package com.ddiary.domain.insulin

/**
 * One insulin in the catalog with the category and timings stated in docs/spec.md section 5.2.
 * Timing fields keep the spec wording verbatim (for example "30–90 min"); `null` means the spec
 * states no value for that field.
 */
data class InsulinCatalogEntry(
    val id: String,
    val name: String,
    val category: InsulinCategory,
    val onset: String?,
    val peak: String?,
    val totalDuration: String?,
    val isBuiltIn: Boolean,
    val isHidden: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "Catalog entry id must be non-blank" }
        require(name.isNotBlank()) { "Catalog entry name must be non-blank" }
    }
}
