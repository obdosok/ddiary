package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.first

/**
 * Hides a custom injection site from pickers while keeping its row for existing records; custom
 * sites are never deleted, built-ins cannot be hidden, and the repository clears the NFC default
 * when it equals this site in the same transaction (UI spec 0005; D130).
 */
class HideCustomSiteUseCase(
    private val repository: InjectionSiteRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(id: String, traceId: TraceId): CustomSiteResult {
        val sites = persistInjectionSite(traceId, clock, logger) { repository.observeSites().first() }
        val existing = sites.firstOrNull { it.id == id } ?: return CustomSiteResult.NotCustom
        val hidden = existing.copy(isHidden = true)
        persistInjectionSite(traceId, clock, logger) { repository.setHidden(id, true) }
        return CustomSiteResult.Hidden(hidden)
    }
}
