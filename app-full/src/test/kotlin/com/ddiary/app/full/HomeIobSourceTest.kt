package com.ddiary.app.full

import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfile
import com.ddiary.dataf.ModelProfileRepository
import com.ddiary.diary.InsulinRangeReadRepository
import com.ddiary.diary.InsulinRecord
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.domain.insulin.InsulinUnits
import com.ddiary.domain.meal.MealRecord
import com.ddiary.model.ModelSnapshotService
import com.ddiary.ui.full.home.HomeIobState
import com.ddiary.ui.full.home.IobCurveOrigin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

private class IobProfile(timings: List<ManualInsulinTiming> = emptyList()) : ModelProfileRepository {
    private val timings = MutableStateFlow(timings)

    override fun observe(): Flow<ModelProfile> = flowOf(ModelProfile(null, null, null, null))

    override suspend fun setBodyWeight(kg: Double?) = Unit

    override suspend fun setManualIsf(mgDlPerU: Double?) = Unit

    override suspend fun setManualCarbFactor(mgDlPerG: Double?) = Unit

    override suspend fun setManualPoolKcalPerHour(kcalPerHour: Double?) = Unit

    override suspend fun setManualLiquidKcalPerHour(kcalPerHour: Double?) = Unit

    override suspend fun setManualSolidLagMinutes(minutes: Double?) = Unit

    override fun observeManualTimings(): Flow<List<ManualInsulinTiming>> = timings

    override suspend fun setManualTiming(insulinId: String, peakMinutes: Double, durationMinutes: Double) = Unit

    override suspend fun clearManualTiming(insulinId: String) = Unit
}

private class IobInsulin(initial: List<InsulinRecord> = emptyList()) : InsulinRangeReadRepository {
    val doses = MutableStateFlow(initial)

    override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> = doses
}

class HomeIobSourceTest {
    private val clock = CgmTestClock()
    private val logger = CgmTestLogger()

    private fun dose(insulinId: String, minutesAgo: Long, units: Double = 4.0) = InsulinRecord(
        id = "$insulinId-$minutesAgo",
        insulinId = insulinId,
        category = InsulinCategory.BOLUS,
        dose = InsulinUnits(units),
        eventTime = EventTime(clock.nowMs - minutesAgo * 60_000L, 0),
        injectionSite = null,
        injectionSide = null,
        isAirShot = false,
        source = SourceId.LOCAL_COMPANION,
        externalId = null,
        updatedAtMs = 0L,
    )

    private fun source(
        insulin: InsulinRangeReadRepository,
        profile: ModelProfileRepository = IobProfile(),
    ) = HomeIobSource(
        snapshots = ModelSnapshotService(
            insulin, ShellFakeMealRepository(), noGlucoseRead, profile, logger, CgmTestIds(),
        ),
        changes = diaryChanges(insulin, ShellFakeMealRepository(), clock),
        clock = clock,
        offsets = ZeroOffsets,
        logger = logger,
        idGenerator = CgmTestIds(),
    )

    private fun measured(state: HomeIobState) = assertIs<HomeIobState.Measured>(state)

    @Test
    fun anInsulinChangeEmitsTheNewIob() = runBlocking {
        val insulin = IobInsulin()
        var changed = false
        val state = withTimeout(TIMEOUT_MS) {
            source(insulin).states(ONE_HOUR_MS)
                .onEach {
                    if (!changed) {
                        changed = true
                        assertEquals(0.0, measured(it).units, 0.0)
                        insulin.doses.value = listOf(dose("fiasp", minutesAgo = 30))
                    }
                }
                .first { it is HomeIobState.Measured && it.units > 0.0 }
        }
        assertTrue(measured(state).units > 0.0)
    }

    @Test
    fun theIobIsRefreshedAfterTheRefreshInterval() = runBlocking {
        val insulin = IobInsulin(listOf(dose("fiasp", minutesAgo = 30)))
        var first: Double? = null
        val state = withTimeout(TIMEOUT_MS) {
            source(insulin).states(refreshMs = 20L)
                .onEach {
                    if (first == null) {
                        first = measured(it).units
                        clock.nowMs += 60 * 60_000L
                    }
                }
                .first { it is HomeIobState.Measured && it.units < (first ?: 0.0) }
        }
        assertTrue(measured(state).units < requireNotNull(first))
    }

    @Test
    fun aSnapshotThatThrowsIsAFailedStateAndIsLogged() = runBlocking {
        var calls = 0
        val insulin = object : InsulinRangeReadRepository {
            override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> =
                if (calls++ == 0) flowOf(emptyList()) else flow { error("read failed") }
        }
        val state = withTimeout(TIMEOUT_MS) { source(insulin).state.first { it is HomeIobState.Failed } }
        assertEquals(HomeIobState.Failed, state)
        assertTrue(logger.codes.isNotEmpty() && logger.codes.all { it == "model.diary_read_failed" })
    }

    @Test
    fun aFailingChangeSignalIsLoggedAndTheRefreshKeepsGoing() = runBlocking {
        val failing = HomeIobSource(
            snapshots = ModelSnapshotService(
                IobInsulin(), ShellFakeMealRepository(), noGlucoseRead, IobProfile(), logger, CgmTestIds(),
            ),
            changes = flow { error("read failed") },
            clock = clock,
            offsets = ZeroOffsets,
            logger = logger,
            idGenerator = CgmTestIds(),
        )
        val states = withTimeout(TIMEOUT_MS) { failing.states(refreshMs = 20L).take(2).toList() }
        assertTrue(states.all { it is HomeIobState.Measured }, "states: $states")
        assertTrue("model.home_iob_failed" in logger.codes)
    }

    @Test
    fun theCurveIsDefaultWhileAnyContributingDoseUsesADefaultCurve() = runBlocking {
        val manual = IobProfile(listOf(ManualInsulinTiming("novorapid", 40.0, 240.0, 1L)))
        val mixed = IobInsulin(listOf(dose("novorapid", 30), dose("fiasp", 30)))
        assertEquals(IobCurveOrigin.DEFAULT, measured(source(mixed, manual).state.first()).curve)
    }

    @Test
    fun theCurveIsManualWhenEveryContributingDoseUsesAManualTiming() = runBlocking {
        val manual = IobProfile(listOf(ManualInsulinTiming("novorapid", 40.0, 240.0, 1L)))
        val insulin = IobInsulin(listOf(dose("novorapid", 30), dose("fiasp", 600)))
        assertEquals(IobCurveOrigin.MANUAL, measured(source(insulin, manual).state.first()).curve)
    }

    @Test
    fun theTileCobEqualsTheSnapshotCobForTheSameMeals() = runBlocking {
        val meals = ShellFakeMealRepository()
        meals.insertManual(
            MealReading(
                id = "m1",
                meal = MealRecord(text = "bread", components = emptyList(), reportedCarbsGrams = 45.0),
                eventTime = EventTime(clock.nowMs - 30 * 60_000L, 0),
                externalId = null,
                updatedAtMs = clock.nowMs,
            ),
        )
        val service = ModelSnapshotService(IobInsulin(), meals, noGlucoseRead, IobProfile(), logger, CgmTestIds())
        val home = HomeIobSource(service, flowOf(Unit), clock, ZeroOffsets, logger, CgmTestIds())
        val expected = service.snapshotAt(clock.nowMs, 0).cobGrams
        assertTrue(expected > 0.0)
        assertEquals(expected, measured(home.state.first()).cobGrams)
    }

    @Test
    fun aFailedSnapshotGivesNoCobValue() = runBlocking {
        var calls = 0
        val insulin = object : InsulinRangeReadRepository {
            override fun observeDosesBetween(fromUtcEpochMs: Long, toUtcEpochMs: Long): Flow<List<InsulinRecord>> =
                if (calls++ == 0) flowOf(emptyList()) else flow { error("read failed") }
        }
        val state = withTimeout(TIMEOUT_MS) { source(insulin).state.first { it is HomeIobState.Failed } }
        assertEquals(HomeIobState.Failed, state)
    }

    private companion object {
        const val TIMEOUT_MS = 10_000L
        const val ONE_HOUR_MS = 3_600_000L
    }
}
