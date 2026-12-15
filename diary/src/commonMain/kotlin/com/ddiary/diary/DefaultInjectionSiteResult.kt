package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite

/**
 * Outcome of setting the NFC default injection site: the stored value (or `null` for Not set), or
 * a rejection when the site is neither a built-in nor a visible custom site (UI spec 0005).
 */
sealed interface DefaultInjectionSiteResult {
    data class Saved(val site: InjectionSite?) : DefaultInjectionSiteResult

    data object Rejected : DefaultInjectionSiteResult
}
