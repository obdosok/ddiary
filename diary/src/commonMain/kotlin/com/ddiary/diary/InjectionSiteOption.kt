package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite

/**
 * One injection site offered by forms and Settings (UI spec 0005): a built-in code constant or a
 * custom site whose [site] value is its stored id. [name] is set only for custom sites; built-in
 * labels are localized in the UI.
 */
data class InjectionSiteOption(
    val site: InjectionSite,
    val name: String?,
    val isBuiltIn: Boolean,
    val isHidden: Boolean,
)
