package com.ddiary.app.store

import com.ddiary.common.Clock
import com.ddiary.common.IdGenerator
import com.ddiary.common.Logger
import com.ddiary.diary.ChangePenInsulinUseCase
import com.ddiary.diary.ForgetPenUseCase
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.ObserveAirShotWindowUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ObservePensUseCase
import com.ddiary.diary.PenRegistry
import com.ddiary.diary.RememberedPen
import com.ddiary.diary.SetAirShotWindowUseCase
import com.ddiary.diary.SettingsRepository
import com.ddiary.ui.screen.settings.NfcPensDependencies
import com.ddiary.ui.screen.settings.NfcPensViewModel
import com.ddiary.ui.screen.settings.NfcState
import com.ddiary.ui.screen.settings.NfcSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** An NFC pens state holder over no remembered pens, for shell tests that never open the section. */
internal fun emptyNfcPensViewModel(
    catalog: InsulinCatalogRepository,
    settings: SettingsRepository,
    idGenerator: IdGenerator,
    clock: Clock,
    logger: Logger,
): NfcPensViewModel = NfcPensViewModel(
    NfcPensDependencies(
        observePens = ObservePensUseCase(NoPens),
        observeInsulinCatalog = ObserveInsulinCatalogUseCase(catalog),
        changePenInsulin = ChangePenInsulinUseCase(NoPens, catalog, clock, logger),
        forgetPen = ForgetPenUseCase(NoPens, clock, logger),
        observeAirShotWindow = ObserveAirShotWindowUseCase(settings),
        setAirShotWindow = SetAirShotWindowUseCase(settings, clock, logger),
        nfcSystem = NoNfc,
        clock = clock,
        idGenerator = idGenerator,
    ),
)

private object NoNfc : NfcSystem {
    override fun read(): NfcState = NfcState.MISSING

    override fun openNfcSettings() = Unit
}

private object NoPens : PenRegistry {
    override fun observePens(): Flow<List<RememberedPen>> = flowOf(emptyList())

    override suspend fun find(serial: String): RememberedPen? = null

    override suspend fun remember(pen: RememberedPen) = Unit

    override suspend fun changeInsulin(serial: String, insulinId: String) = Unit

    override suspend fun forget(serial: String) = Unit

    override suspend fun markRead(serial: String, utcMs: Long) = Unit

    override suspend fun newestStoredCounters(): Map<String, Long> = emptyMap()
}
