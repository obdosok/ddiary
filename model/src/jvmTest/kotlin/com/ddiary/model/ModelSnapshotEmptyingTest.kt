package com.ddiary.model

import com.ddiary.dataf.ModelProfile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ModelSnapshotEmptyingTest {
    private val minute = 60_000L
    private val now = 20 * 24 * 60 * minute + 600 * minute
    private val meals = FakeMeals()
    private val profile = FakeProfile()
    private val service = ModelSnapshotService(
        FakeInsulinRange(), meals, FakeGlucose()::between, profile, RecordingLogger(), CountingIdGenerator(),
    )

    private suspend fun snapshot() = service.snapshotAt(now, 0)

    @Test
    fun withoutManualValuesTheSnapshotReportsThePriorsAsDefaults() = runTest {
        val parameters = snapshot().parameters.gastricEmptying

        assertEquals(GastricEmptyingCoefficients.PRIORS, parameters.coefficients())
        assertEquals(ParameterOrigin.DEFAULT, parameters.poolKcalPerHour.origin)
    }

    @Test
    fun aManualPoolRateChangesTheCobAndTheCurveAndIsReportedAsManual() = runTest {
        val mealTime = now - 60 * minute
        meals.readings = listOf(mealReading(mealTime, 60.0))
        val before = snapshot()

        profile.profile = ModelProfile(null, null, null, 1L, manualPoolKcalPerHour = 400.0)
        val after = snapshot()

        assertTrue(after.cobGrams < before.cobGrams)
        val later = now + 60 * minute
        assertNotEquals(before.carbAppearance.rateAt(later), after.carbAppearance.rateAt(later))
        assertEquals(
            ParameterValue(400.0, ParameterOrigin.MANUAL, ModelVersion("manual", 1)),
            after.parameters.gastricEmptying.poolKcalPerHour,
        )
        val expected = GastricEmptying.appearanceOf(
            listOf(GastricEmptying.inputOf(mealTime, mealReading(mealTime, 60.0).meal, null)),
            now + 240 * minute,
            GastricEmptyingCoefficients(400.0, 180.0, 30.0),
        )
        assertEquals(expected.onBoardAt(now), after.cobGrams, 1e-9)
    }

    @Test
    fun aManualZeroLagIsUsedAndTheDefaultsStayThePriors() = runTest {
        meals.readings = listOf(mealReading(now - 20 * minute, 60.0))
        val before = snapshot()

        profile.profile = ModelProfile(null, null, null, 1L, manualSolidLagMinutes = 0.0)
        val after = snapshot()

        assertEquals(ParameterOrigin.MANUAL, after.parameters.gastricEmptying.lagMinutes.origin)
        assertTrue(after.cobGrams < before.cobGrams)
        assertEquals(ParameterOrigin.DEFAULT, after.defaults.gastricEmptying.lagMinutes.origin)
        assertEquals(GastricEmptyingCoefficients.PRIORS, after.defaults.gastricEmptying.coefficients())
    }

    @Test
    fun clearingTheManualValuesReturnsToThePriors() = runTest {
        meals.readings = listOf(mealReading(now - 60 * minute, 60.0))
        val before = snapshot()
        profile.profile = ModelProfile(null, null, null, 1L, manualPoolKcalPerHour = 400.0)
        snapshot()

        profile.profile = ModelProfile(null, null, null, 2L)

        assertEquals(before.cobGrams, snapshot().cobGrams, 1e-9)
    }
}
