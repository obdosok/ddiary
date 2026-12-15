package com.ddiary.diary

import com.ddiary.common.TraceId
import com.ddiary.domain.insulin.InjectionSite
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal class FakeInjectionSiteRepository(
    initial: List<CustomInjectionSite>,
) : InjectionSiteRepository {
    val sites = MutableStateFlow(initial)
    val inserted = mutableListOf<CustomInjectionSite>()
    val renamed = mutableListOf<Pair<String, String>>()
    val hiddenChanges = mutableListOf<Pair<String, Boolean>>()
    var readFailure: Throwable? = null
    var writeFailure: Throwable? = null

    override fun observeSites(): Flow<List<CustomInjectionSite>> = flow {
        readFailure?.let { throw it }
        emitAll(sites)
    }

    override suspend fun insertCustom(site: CustomInjectionSite) {
        writeFailure?.let { throw it }
        inserted += site
        sites.value = sites.value + site
    }

    override suspend fun renameCustom(id: String, name: String) {
        writeFailure?.let { throw it }
        renamed += id to name
        sites.value = sites.value.map { existing ->
            if (existing.id == id) existing.copy(name = name) else existing
        }
    }

    override suspend fun setHidden(id: String, hidden: Boolean) {
        writeFailure?.let { throw it }
        hiddenChanges += id to hidden
        sites.value = sites.value.map { existing ->
            if (existing.id == id) existing.copy(isHidden = hidden) else existing
        }
    }
}

internal class InjectionSiteTestHarness(
    sites: List<CustomInjectionSite> = listOf(
        CustomInjectionSite("custom-1", "Abdomen, lipodystrophy zone"),
        CustomInjectionSite("custom-2", "Left arm", isHidden = true),
    ),
    initialDefaultSite: InjectionSite? = null,
) {
    val clock = FakeClock(epochMs = 1_700_000_000_000L)
    val logger = FakeLogger()
    val idGenerator = SequentialIdGenerator()
    val siteRepository = FakeInjectionSiteRepository(sites)
    val settingsRepository = FakeSettingsRepository(initialSite = initialDefaultSite)
    val traceId = TraceId("trace-1")
    val observeSites = ObserveInjectionSitesUseCase(siteRepository)
    val add = AddCustomSiteUseCase(siteRepository, idGenerator, clock, logger)
    val rename = RenameCustomSiteUseCase(siteRepository, clock, logger)
    val hide = HideCustomSiteUseCase(siteRepository, clock, logger)
    val observeDefault = ObserveDefaultInjectionSiteUseCase(settingsRepository)
    val setDefault = SetDefaultInjectionSiteUseCase(siteRepository, settingsRepository, clock, logger)

    companion object {
        fun option(
            site: InjectionSite,
            name: String? = null,
            isBuiltIn: Boolean = false,
            isHidden: Boolean = false,
        ) = InjectionSiteOption(
            site = site,
            name = name,
            isBuiltIn = isBuiltIn,
            isHidden = isHidden,
        )
    }
}
