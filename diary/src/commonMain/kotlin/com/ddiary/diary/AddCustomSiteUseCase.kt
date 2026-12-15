package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.first

/** Adds a custom site: trimmed name, 1–40 characters, unique among custom sites case-insensitively (D130). */
class AddCustomSiteUseCase(
    private val repository: InjectionSiteRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(name: String, traceId: TraceId): CustomSiteResult {
        val normalizedName = name.trim()
        val nameProblem = validateCustomSiteName(normalizedName)
        return if (nameProblem != null) {
            nameProblem
        } else {
            val sites = persistInjectionSite(traceId, clock, logger) {
                repository.observeSites().first()
            }
            if (sites.hasSiteNameTaken(normalizedName)) {
                CustomSiteResult.NameTaken
            } else {
                val site = CustomInjectionSite(id = idGenerator.nextId(), name = normalizedName)
                persistInjectionSite(traceId, clock, logger) { repository.insertCustom(site) }
                CustomSiteResult.Saved(site)
            }
        }
    }
}
