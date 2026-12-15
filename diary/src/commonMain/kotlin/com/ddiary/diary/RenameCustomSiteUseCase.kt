package com.ddiary.diary

import com.ddiary.common.Clock
import com.ddiary.common.Logger
import com.ddiary.common.TraceId
import kotlinx.coroutines.flow.first

/**
 * Renames a custom injection site with the same name rules as adding one, excluding itself;
 * built-ins and unknown ids are refused (UI spec 0005; D130).
 */
class RenameCustomSiteUseCase(
    private val repository: InjectionSiteRepository,
    private val clock: Clock,
    private val logger: Logger,
) {
    suspend operator fun invoke(id: String, name: String, traceId: TraceId): CustomSiteResult {
        val normalizedName = name.trim()
        val nameProblem = validateCustomSiteName(normalizedName)
        if (nameProblem != null) return nameProblem
        val sites = persistInjectionSite(traceId, clock, logger) { repository.observeSites().first() }
        val existing = sites.firstOrNull { it.id == id }
        return when {
            existing == null -> CustomSiteResult.NotCustom
            sites.hasSiteNameTaken(normalizedName, excludingId = id) -> CustomSiteResult.NameTaken
            else -> {
                persistInjectionSite(traceId, clock, logger) {
                    repository.renameCustom(id, normalizedName)
                }
                CustomSiteResult.Saved(existing.copy(name = normalizedName))
            }
        }
    }
}
