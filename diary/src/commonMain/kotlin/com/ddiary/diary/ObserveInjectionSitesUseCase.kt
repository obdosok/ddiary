package com.ddiary.diary

import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Built-ins in fixed order (Abdomen, Thigh, Arm) then custom sites; [includeHidden] keeps hidden
 * custom sites for History and editor labels (UI spec 0005; D130).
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
            InjectionSiteOption(InjectionSite.ABDOMEN, null, isBuiltIn = true, isHidden = false),
            InjectionSiteOption(InjectionSite.THIGH, null, isBuiltIn = true, isHidden = false),
            InjectionSiteOption(InjectionSite.ARM, null, isBuiltIn = true, isHidden = false),
        )
    }
}
