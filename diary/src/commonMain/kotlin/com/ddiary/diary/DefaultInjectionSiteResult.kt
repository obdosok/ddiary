package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite

/** Outcome of setting the NFC default site; rejects a site that is not built-in or visible custom. */
sealed interface DefaultInjectionSiteResult {
    data class Saved(val site: InjectionSite?) : DefaultInjectionSiteResult

    data object Rejected : DefaultInjectionSiteResult
}
