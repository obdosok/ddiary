package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Read entry point for injection sites: built-ins in fixed order (Abdomen, Thigh, Arm), then
 * custom sites in stored order. Hidden custom sites stay out of pickers unless [includeHidden] is
 * true, which History and the editor use to resolve labels (UI spec 0005; D130).
 */
class ObserveInjectionSitesUseCase(private val repository: InjectionSiteRepository) {
    operator fun invoke(includeHidden: Boolean = false): Flow<List<InjectionSiteOption>> =
        repository.observeSites().map { customSites ->
            BUILT_IN_OPTIONS + customSites
                .filter { includeHidden || !it.isHidden }
                .map { custom ->
                    InjectionSiteOption(
                        site = InjectionSite(custom.id),
                        name = custom.name,
                        isBuiltIn = false,
                        isHidden = custom.isHidden,
                    )
                }
        }

    private companion object {
        val BUILT_IN_OPTIONS = listOf(
            InjectionSiteOption(
                site = InjectionSite.ABDOMEN,
                name = null,
                isBuiltIn = true,
                isHidden = false,
            ),
            InjectionSiteOption(
                site = InjectionSite.THIGH,
                name = null,
                isBuiltIn = true,
                isHidden = false,
            ),
            InjectionSiteOption(
                site = InjectionSite.ARM,
                name = null,
                isBuiltIn = true,
                isHidden = false,
            ),
        )
    }
}
