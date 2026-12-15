package com.ddiary.ui.screen.settings

import com.ddiary.diary.CustomInjectionSite
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.ObserveDefaultInjectionSiteUseCase
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.SetDefaultInjectionSiteUseCase
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeInjectionSiteRepository(
    initial: List<CustomInjectionSite> = emptyList(),
) : InjectionSiteRepository {
    val sites = MutableStateFlow(initial)
    val renamed = mutableListOf<Pair<String, String>>()
    val hiddenChanges = mutableListOf<Pair<String, Boolean>>()
    var writeFailure: Throwable? = null

    override fun observeSites(): Flow<List<CustomInjectionSite>> = sites

    override suspend fun insertCustom(site: CustomInjectionSite) {
        writeFailure?.let { throw it }
        sites.value = sites.value + site
    }

    override suspend fun renameCustom(id: String, name: String) {
        writeFailure?.let { throw it }
        renamed += id to name
        sites.value = sites.value.map { if (it.id == id) it.copy(name = name) else it }
    }

    override suspend fun setHidden(id: String, hidden: Boolean) {
        writeFailure?.let { throw it }
        hiddenChanges += id to hidden
        sites.value = sites.value.map { if (it.id == id) it.copy(isHidden = hidden) else it }
    }
}

internal fun customSite(id: String = "site-1", name: String = "Lipodystrophy zone", isHidden: Boolean = false) =
    CustomInjectionSite(id = id, name = name, isHidden = isHidden)

internal class InjectionSitesHarness(
    val sites: FakeInjectionSiteRepository = FakeInjectionSiteRepository(listOf(customSite())),
    val settings: SettingsFakeRepository = SettingsFakeRepository(),
) {
    val clock = FakeClock(1_700_000_000_000L)
    val logger = FakeLogger()
    val idGenerator = FakeIdGenerator()
    val observeSites = ObserveInjectionSitesUseCase(sites)
    val observeDefault = ObserveDefaultInjectionSiteUseCase(settings)
    val setDefault = SetDefaultInjectionSiteUseCase(sites, settings, clock, logger)

    fun viewModel(): InjectionSitesViewModel =
        InjectionSitesViewModel(
            observeInjectionSites = observeSites,
            observeDefaultInjectionSite = observeDefault,
            setDefaultInjectionSite = setDefault,
            idGenerator = idGenerator,
        )
}
