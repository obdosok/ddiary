package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite

/**
 * One site offered by forms: a built-in or a custom site whose [site] value is its id. [name] is
 * set only for custom sites; built-in labels are localized in the UI.
 */
data class InjectionSiteOption(
    val site: InjectionSite,
    val name: String?,
    val isBuiltIn: Boolean,
    val isHidden: Boolean,
)
