package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.first

/**
 * Sets or clears the NFC default site: only `null`, a built-in, or a visible custom site is
 * accepted; it applies only to NFC imports (EP04), never manual records (spec 3.1.1).
 */
class SetDefaultInjectionSiteUseCase(
    private val siteRepository: InjectionSiteRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(
        site: InjectionSite?,
        traceId: TraceId,
    ): DefaultInjectionSiteResult {
        if (site != null && site !in BUILT_IN_SITES) {
            val available = persistSetting(traceId, clock, logger) {
                siteRepository.observeSites().first().any { it.id == site.value && !it.isHidden }
            }
            if (!available) return DefaultInjectionSiteResult.Rejected
        }
        persistSetting(traceId, clock, logger) { settingsRepository.setDefaultInjectionSite(site) }
        return DefaultInjectionSiteResult.Saved(site)
    }

    private companion object {
        val BUILT_IN_SITES = setOf(InjectionSite.ABDOMEN, InjectionSite.THIGH, InjectionSite.ARM)
    }
}
