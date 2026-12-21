package com.ddiary.app.full

import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfile
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.InsulinCatalogRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.domain.insulin.InsulinCatalogEntry
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.model.ModelSnapshotService
import com.ddiary.ui.full.model.CoefficientRow
import com.ddiary.ui.full.model.ModelOrigin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

private class FakeModelProfile : ModelProfileRepository {
    val profile = MutableStateFlow(ModelProfile(null, null, null, null))
    val timings = MutableStateFlow<List<ManualInsulinTiming>>(emptyList())

    override fun observe(): Flow<ModelProfile> = profile

    override suspend fun setBodyWeight(kg: Double?) {
        profile.value = profile.value.copy(bodyWeightKg = kg)
    }

    override suspend fun setManualIsf(mgDlPerU: Double?) {
        profile.value = profile.value.copy(manualIsfMgDlPerU = mgDlPerU)
    }

    override suspend fun setManualCarbFactor(mgDlPerG: Double?) {
        profile.value = profile.value.copy(manualCarbFactorMgDlPerG = mgDlPerG)
    }

    override suspend fun setManualPoolKcalPerHour(kcalPerHour: Double?) {
        profile.value = profile.value.copy(manualPoolKcalPerHour = kcalPerHour)
    }

    override suspend fun setManualLiquidKcalPerHour(kcalPerHour: Double?) {
        profile.value = profile.value.copy(manualLiquidKcalPerHour = kcalPerHour)
    }

    override suspend fun setManualSolidLagMinutes(minutes: Double?) {
        profile.value = profile.value.copy(manualSolidLagMinutes = minutes)
    }

    override fun observeManualTimings(): Flow<List<ManualInsulinTiming>> = timings

    override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) {
        timings.value = timings.value.filter { it.insulinId != insulinId } +
            ManualInsulinTiming(insulinId, peakMinutes, durationMinutes, 1L)
    }

    override suspend fun clearManualTiming(insulinId: String) {
        timings.value = timings.value.filter { it.insulinId != insulinId }
    }
}

private class FakeCatalog(entries: List<InsulinCatalogEntry>) : InsulinCatalogRepository {
    val entries = MutableStateFlow(entries)

    override fun observeEntries(): Flow<List<InsulinCatalogEntry>> = entries

    override suspend fun insertCustom(entry: InsulinCatalogEntry) = Unit

    override suspend fun updateCustom(entry: InsulinCatalogEntry, changeCategory: Boolean) = Unit

    override suspend fun setHidden(id: String, hidden: Boolean) = Unit
}

private object NoInsulin : InsulinRangeReadRepository {
    override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> =
        flowOf(emptyList())
}

private fun entry(id: String, category: InsulinCategory = InsulinCategory.BOLUS, hidden: Boolean = false) =
    InsulinCatalogEntry(id, id.replaceFirstChar { it.uppercase() }, category, null, null, null, true, hidden)

class LiveModelParametersPortTest {
    private val profile = FakeModelProfile()
    private val catalog = FakeCatalog(
        listOf(
            entry("fiasp"),
            entry("novorapid", hidden = true),
            entry("lyumjev", hidden = true),
            entry("lantus", InsulinCategory.BASAL),
        ),
    )
    private val logging = CgmTestClock()
    private val port = LiveModelParametersPort(
        profile = profile,
        snapshots = ModelSnapshotService(
            NoInsulin, ShellFakeMealRepository(), noGlucoseRead, profile, CgmTestLogger(), CgmTestIds(),
        ),
        catalog = catalog,
        clock = logging,
        offsets = ZeroOffsets,
    )

    @Test
    fun withNothingStoredTheDefaultsShowAndOnlyVisibleBolusInsulinsListed() = runBlocking {
        val model = port.model.first()
        assertNull(model.bodyWeightKg)
        assertNull(model.isf)
        assertNull(model.carbFactor)
        assertEquals(listOf("fiasp"), model.timings.map { it.insulinId })
        val fiasp = model.timings.single()
        assertEquals(55.0, fiasp.peakMinutes, 0.0)
        assertEquals(300.0, fiasp.durationMinutes, 0.0)
        assertEquals(ModelOrigin.DEFAULT, fiasp.origin)
    }

    @Test
    fun aHiddenInsulinStaysWhileItHasAManualTiming() = runBlocking {
        profile.setManualTiming("lyumjev", 40.0, 240.0)
        val rows = port.model.first().timings
        assertEquals(listOf("fiasp", "lyumjev"), rows.map { it.insulinId })
        val manual = rows.last()
        assertEquals(40.0, manual.peakMinutes, 0.0)
        assertEquals(240.0, manual.durationMinutes, 0.0)
        assertEquals(55.0, manual.defaultPeakMinutes, 0.0)
        assertEquals(300.0, manual.defaultDurationMinutes, 0.0)
        assertEquals(ModelOrigin.MANUAL, manual.origin)
    }

    @Test
    fun bodyWeightGivesTheDefaultCarbFactorAndAManualValueKeepsItAsTheDefault() = runBlocking {
        profile.setBodyWeight(80.0)
        profile.setManualCarbFactor(5.0)
        val model = port.model.first()
        assertEquals(80.0, model.bodyWeightKg)
        assertEquals(5.0, model.carbFactor?.mgDl)
        assertEquals(ModelOrigin.MANUAL, model.carbFactor?.origin)
        assertEquals(274.0 / 80.0, model.carbFactorDefaultMgDl ?: Double.NaN, 1e-9)
        assertNull(model.isfDefaultMgDl)
    }

    @Test
    fun theModelIsRebuiltWhenTheProfileTheTimingsOrTheCatalogChange() = runBlocking {
        val seen = port.model.take(1).toList()
        profile.setBodyWeight(70.0)
        assertEquals(70.0, port.model.first().bodyWeightKg)
        profile.setManualTiming("fiasp", 50.0, 250.0)
        assertEquals(ModelOrigin.MANUAL, port.model.first().timings.single().origin)
        catalog.entries.value = catalog.entries.value + entry("humalog")
        assertEquals(listOf("fiasp", "humalog"), port.model.first().timings.map { it.insulinId })
        assertEquals(1, seen.size)
    }

    @Test
    fun withNothingStoredTheEmptyingRowsAreThePriorsWithDefaultOrigin() = runBlocking {
        val model = port.model.first()
        assertEquals(CoefficientRow(120.0, 120.0, ModelOrigin.DEFAULT), model.solidRate)
        assertEquals(CoefficientRow(180.0, 180.0, ModelOrigin.DEFAULT), model.liquidRate)
        assertEquals(CoefficientRow(30.0, 30.0, ModelOrigin.DEFAULT), model.solidLag)
    }

    @Test
    fun theEmptyingSettersStoreAndClearManualValuesThatWinOverThePriors() = runBlocking {
        port.setManualSolidRate(150.0)
        port.setManualLiquidRate(240.0)
        port.setManualSolidLag(0.0)
        val manual = port.model.first()
        assertEquals(CoefficientRow(150.0, 120.0, ModelOrigin.MANUAL), manual.solidRate)
        assertEquals(CoefficientRow(240.0, 180.0, ModelOrigin.MANUAL), manual.liquidRate)
        assertEquals(CoefficientRow(0.0, 30.0, ModelOrigin.MANUAL), manual.solidLag)

        port.setManualSolidRate(null)
        port.setManualLiquidRate(null)
        port.setManualSolidLag(null)
        val cleared = port.model.first()
        assertEquals(ModelOrigin.DEFAULT, cleared.solidRate.origin)
        assertEquals(120.0, cleared.solidRate.value, 0.0)
        assertEquals(ModelOrigin.DEFAULT, cleared.liquidRate.origin)
        assertEquals(ModelOrigin.DEFAULT, cleared.solidLag.origin)
    }
}
