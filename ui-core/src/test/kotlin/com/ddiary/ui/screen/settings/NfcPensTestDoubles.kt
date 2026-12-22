package com.ddiary.ui.screen.settings

import com.ddiary.diary.ChangePenInsulinUseCase
import com.ddiary.diary.ForgetPenUseCase
import com.ddiary.diary.ObserveAirShotWindowUseCase
import com.ddiary.diary.ObserveInsulinCatalogUseCase
import com.ddiary.diary.ObservePensUseCase
import com.ddiary.diary.PenRegistry
import com.ddiary.diary.RememberedPen
import com.ddiary.diary.SetAirShotWindowUseCase
import com.ddiary.ui.screen.manualglucose.FakeClock
import com.ddiary.ui.screen.manualglucose.FakeIdGenerator
import com.ddiary.ui.screen.manualglucose.FakeLogger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeNfcPenRegistry(initial: List<RememberedPen> = emptyList()) : PenRegistry {
    val pens = MutableStateFlow(initial)
    val insulinChanges = mutableListOf<Pair<String, String>>()
    val forgotten = mutableListOf<String>()
    var failure: Throwable? = null

    override fun observePens(): Flow<List<RememberedPen>> = pens

    override suspend fun find(serial: String): RememberedPen? = pens.value.firstOrNull { it.serial == serial }

    override suspend fun remember(pen: RememberedPen) {
        pens.value = pens.value.filterNot { it.serial == pen.serial } + pen
    }

    override suspend fun changeInsulin(serial: String, insulinId: String) {
        failure?.let { throw it }
        insulinChanges += serial to insulinId
        pens.value = pens.value.map { if (it.serial == serial) it.copy(insulinId = insulinId) else it }
    }

    override suspend fun forget(serial: String) {
        failure?.let { throw it }
        forgotten += serial
        pens.value = pens.value.filterNot { it.serial == serial }
    }

    override suspend fun markRead(serial: String, utcMs: Long) = Unit

    override suspend fun newestStoredCounters(): Map<String, Long> = emptyMap()
}

internal class FakeNfcSystem(var state: NfcState = NfcState.ON) : NfcSystem {
    override fun read(): NfcState = state

    override fun openNfcSettings() = Unit
}

internal fun rememberedPen(
    serial: String = "SERIAL-1234",
    insulinId: String = "fiasp",
    lastReadUtcMs: Long = 1_700_000_000_000L,
) = RememberedPen(serial = serial, model = "NovoPen 6", insulinId = insulinId, lastReadUtcMs = lastReadUtcMs)

internal class NfcPensHarness(
    pens: List<RememberedPen> = listOf(rememberedPen()),
    nfc: NfcState = NfcState.ON,
) {
    val registry = FakeNfcPenRegistry(pens)
    val catalog = CatalogFakeRepository()
    val settings = SettingsFakeRepository()
    val system = FakeNfcSystem(nfc)
    val clock = FakeClock(1_700_000_300_000L)
    val logger = FakeLogger()

    fun viewModel() = NfcPensViewModel(
        NfcPensDependencies(
            observePens = ObservePensUseCase(registry),
            observeInsulinCatalog = ObserveInsulinCatalogUseCase(catalog),
            changePenInsulin = ChangePenInsulinUseCase(registry, catalog, clock, logger),
            forgetPen = ForgetPenUseCase(registry, clock, logger),
            observeAirShotWindow = ObserveAirShotWindowUseCase(settings),
            setAirShotWindow = SetAirShotWindowUseCase(settings, clock, logger),
            nfcSystem = system,
            clock = clock,
            idGenerator = FakeIdGenerator(),
        ),
    )
}
