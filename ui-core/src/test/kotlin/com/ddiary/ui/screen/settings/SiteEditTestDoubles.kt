package com.ddiary.ui.screen.settings

import androidx.lifecycle.SavedStateHandle
import com.ddiary.diary.AddCustomSiteUseCase
import com.ddiary.diary.CustomInjectionSite
import com.ddiary.diary.HideCustomSiteUseCase
import com.ddiary.diary.InjectionSiteRepository
import com.ddiary.diary.ObserveInjectionSitesUseCase
import com.ddiary.diary.RenameCustomSiteUseCase
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal class SiteEditFakeRepository(
    initial: List<CustomInjectionSite> = listOf(customSite("site-1", "Lipodystrophy zone")),
) : InjectionSiteRepository {
    val sites = MutableStateFlow(initial)
    val inserted = mutableListOf<CustomInjectionSite>()
    val renamed = mutableListOf<Pair<String, String>>()
    val hiddenChanges = mutableListOf<Pair<String, Boolean>>()
    var writeFailure: Throwable? = null
    private var observationGate: CompletableDeferred<Unit>? = null

    fun delayObservations() {
        observationGate = CompletableDeferred()
    }

    fun releaseObservations() {
        observationGate?.complete(Unit)
    }

    override fun observeSites(): Flow<List<CustomInjectionSite>> {
        val gate = observationGate ?: return sites
        return flow {
            gate.await()
            emitAll(sites)
        }
    }

    override suspend fun insertCustom(site: CustomInjectionSite) {
        writeFailure?.let { throw it }
        inserted += site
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

internal class SiteEditHarness(
    val sites: SiteEditFakeRepository = SiteEditFakeRepository(),
) {
    val clock = FakeClock(1_700_000_000_000L)
    val logger = FakeLogger()
    val idGenerator = FakeIdGenerator()
    val add = AddCustomSiteUseCase(sites, idGenerator, clock, logger)
    val rename = RenameCustomSiteUseCase(sites, clock, logger)
    val hide = HideCustomSiteUseCase(sites, clock, logger)
    val observe = ObserveInjectionSitesUseCase(sites)
    var onViewModelCreated: (SiteEditViewModel) -> Unit = {}

    fun viewModel(handle: SavedStateHandle = SavedStateHandle()): SiteEditViewModel =
        SiteEditViewModel(
            addCustomSite = add,
            renameCustomSite = rename,
            hideCustomSite = hide,
            observeInjectionSites = observe,
            idGenerator = idGenerator,
            savedStateHandle = handle,
        ).also(onViewModelCreated)
}
