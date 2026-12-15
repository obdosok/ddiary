package com.ddiary.diary

/**
 * Outcome of the custom injection site write use cases: the saved or hidden site, or a validation
 * rejection shown inline by the site form (UI spec 0005; D130).
 */
sealed interface CustomSiteResult {
    data class Saved(val site: CustomInjectionSite) : CustomSiteResult

    data class Hidden(val site: CustomInjectionSite) : CustomSiteResult

    data object NameRequired : CustomSiteResult

    data object NameTooLong : CustomSiteResult

    data object NameTaken : CustomSiteResult

    data object NotCustom : CustomSiteResult
}
