package com.ddiary.diary

/**
 * A custom injection site; [id] is stored as `InjectionSite.value`, never [name], so renaming
 * leaves existing records unchanged (D130).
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
