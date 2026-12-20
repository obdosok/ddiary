package com.ddiary.model

import com.ddiary.dataf.ManualInsulinTiming
import com.ddiary.dataf.ModelProfile
import com.ddiary.domain.insulin.InsulinCategory
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ModelSnapshotServiceTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val offsetSeconds = 5 * 3_600
    private val now = 20 * day + 10 * hour
    private val tolerance = 1e-9

    private val insulin = FakeInsulinRange()
    private val meals = FakeMeals()
    private val profile = FakeProfile()
    private val service = ModelSnapshotService(
        insulin, meals, profile, RecordingLogger(), CountingIdGenerator(),
    )

    private fun localDayStart(index: Long) = index * day - 5 * hour

    private fun defaultCurve(id: String) =
        assertIs<ExponentialInsulinCurve>(DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS))

    private suspend fun snapshot() = service.snapshotAt(now, offsetSeconds)

    @Test
    fun airShotsAndBasalNeverEnterBolusDosesOrIob() = runTest {
        insulin.records = listOf(
            insulinRecord(now - hour, 4.0),
            insulinRecord(now - hour, 2.0, isAirShot = true),
            insulinRecord(now - hour, 20.0, "lantus", InsulinCategory.BASAL),
        )
        val result = snapshot()
        assertEquals(listOf(BolusDose(now - hour, 4.0, "novorapid")), result.bolusDoses)
        val expected = 4.0 * result.curveFor("novorapid").remaining(60.0)
        assertEquals(expected, result.iobUnits, tolerance)
    }

    @Test
    fun aFutureDoseCountsFullyInIob() = runTest {
        insulin.records = listOf(insulinRecord(now + 2 * hour, 5.0))
        assertEquals(5.0, snapshot().iobUnits, tolerance)
    }

    @Test
    fun aDoseBeyond24HoursAheadIsNotRead() = runTest {
        insulin.records = listOf(insulinRecord(now + day, 5.0))
        assertEquals(0.0, snapshot().iobUnits, tolerance)
        assertTrue(snapshot().bolusDoses.isEmpty())
    }

    @Test
    fun basalIsCountedInTheTotalDailyDoseButAirShotsAreNot() = runTest {
        insulin.records = (17L..19L).flatMap { d ->
            val start = localDayStart(d) + hour
            listOf(
                insulinRecord(start, 10.0),
                insulinRecord(start, 20.0, "lantus", InsulinCategory.BASAL),
                insulinRecord(start, 50.0, isAirShot = true),
            )
        }
        val isf = snapshot().parameters.isf
        assertEquals(1960.0 / 30.0, isf?.value ?: Double.NaN, tolerance)
        assertEquals(ParameterOrigin.DEFAULT, isf?.origin)
    }

    @Test
    fun theWindowStartsAtLocalMidnightSevenDaysBeforeTheEvaluationDay() = runTest {
        insulin.records = listOf(
            insulinRecord(localDayStart(13) - 1, 100.0),
            insulinRecord(localDayStart(13), 10.0),
            insulinRecord(localDayStart(14), 10.0),
            insulinRecord(localDayStart(15), 10.0),
        )
        val result = snapshot()
        assertEquals(listOf(localDayStart(13) until now + day), insulin.requests)
        assertEquals(1960.0 / 10.0, result.parameters.isf?.value ?: Double.NaN, tolerance)
        assertEquals(3, result.bolusDoses.size)
    }

    @Test
    fun aManualTimingReplacesOnlyItsOwnInsulin() = runTest {
        profile.timings = listOf(ManualInsulinTiming("novorapid", 60.0, 240.0, 1L))
        val result = snapshot()
        val manual = assertIs<ExponentialInsulinCurve>(result.curveFor("novorapid"))
        assertEquals(60.0, manual.peakMinutes, tolerance)
        assertEquals(240.0, manual.durationMinutes, tolerance)
        assertEquals(0.0, manual.delayMinutes, tolerance)
        val other = assertIs<ExponentialInsulinCurve>(result.curveFor("humalog"))
        assertEquals(defaultCurve("humalog").peakMinutes, other.peakMinutes, tolerance)
        assertEquals(defaultCurve("humalog").durationMinutes, other.durationMinutes, tolerance)
        val ultra = assertIs<ExponentialInsulinCurve>(result.curveFor("fiasp"))
        assertEquals(defaultCurve("fiasp").peakMinutes, ultra.peakMinutes, tolerance)
        assertEquals(defaultCurve("fiasp").durationMinutes, ultra.durationMinutes, tolerance)
    }

    @Test
    fun anUnknownInsulinIdGetsTheRapidDefault() = runTest {
        val curve = assertIs<ExponentialInsulinCurve>(snapshot().curveFor("custom-unknown"))
        assertEquals(defaultCurve("novorapid").peakMinutes, curve.peakMinutes, tolerance)
    }

    @Test
    fun aBolusRecordCountsAsBolusWhateverItsInsulinId() = runTest {
        insulin.records = listOf(insulinRecord(now - hour, 4.0, "custom-1"))
        val result = snapshot()
        assertEquals(listOf(BolusDose(now - hour, 4.0, "custom-1")), result.bolusDoses)
        val curve = assertIs<ExponentialInsulinCurve>(result.curveFor("custom-1"))
        assertEquals(defaultCurve("novorapid").peakMinutes, curve.peakMinutes, tolerance)
        assertTrue(result.iobUnits > 0.0)
    }

    @Test
    fun curveForNeverThrowsForABasalInsulinId() = runTest {
        val curve = assertIs<ExponentialInsulinCurve>(snapshot().curveFor("lantus"))
        assertEquals(defaultCurve("novorapid").peakMinutes, curve.peakMinutes, tolerance)
    }

    @Test
    fun manualIsfAndCarbFactorWinOverDefaults() = runTest {
        profile.profile = ModelProfile(
            bodyWeightKg = 70.0,
            manualIsfMgDlPerU = 45.0,
            manualCarbFactorMgDlPerG = 3.0,
            updatedAtMs = 1L,
        )
        insulin.records = (17L..19L).map { insulinRecord(localDayStart(it) + hour, 10.0) }
        val parameters = snapshot().parameters
        assertEquals(45.0, parameters.isf?.value ?: Double.NaN, tolerance)
        assertEquals(ParameterOrigin.MANUAL, parameters.isf?.origin)
        assertEquals(3.0, parameters.carbFactor?.value ?: Double.NaN, tolerance)
        assertEquals(ParameterOrigin.MANUAL, parameters.carbFactor?.origin)
    }

    @Test
    fun defaultsKeepTheDefaultValuesWhileTheParametersAreManual() = runTest {
        profile.profile = ModelProfile(80.0, 45.0, 3.0, 1L)
        insulin.records = (17L..19L).map { insulinRecord(localDayStart(it) + hour, 10.0) }
        val result = snapshot()
        assertEquals(ParameterOrigin.MANUAL, result.parameters.isf?.origin)
        assertEquals(ParameterOrigin.DEFAULT, result.defaults.isf?.origin)
        assertEquals(196.0, result.defaults.isf?.value ?: Double.NaN, tolerance)
        assertEquals(274.0 / 80.0, result.defaults.carbFactor?.value ?: Double.NaN, tolerance)
    }

    @Test
    fun withoutBodyWeightTheCarbFactorDefaultIsNull() = runTest {
        profile.profile = ModelProfile(null, null, 3.0, 1L)
        assertNull(snapshot().defaults.carbFactor)
    }

    @Test
    fun bodyWeightGivesTheDefaultCarbFactorAndNoWeightGivesNone() = runTest {
        assertNull(snapshot().parameters.carbFactor)
        profile.profile = ModelProfile(80.0, null, null, 1L)
        val carbFactor = snapshot().parameters.carbFactor
        assertEquals(274.0 / 80.0, carbFactor?.value ?: Double.NaN, tolerance)
        assertEquals(ParameterOrigin.DEFAULT, carbFactor?.origin)
    }

    @Test
    fun cobCountsOnlyMealsOfTheLastSixHoursAndSkipsUnknownCarbs() = runTest {
        meals.readings = listOf(
            mealReading(now - 6 * hour - 1, 100.0),
            mealReading(now - 6 * hour, 30.0),
            mealReading(now - hour, null),
            mealReading(now, 20.0),
            mealReading(now + 1, 50.0),
        )
        val result = snapshot()
        val expected = CarbsOnBoard.at(now, listOf(MealCarbs(now - 6 * hour, 30.0), MealCarbs(now, 20.0)))
        assertEquals(expected, result.cobGrams, tolerance)
        assertEquals(listOf((now - 6 * hour) until (now + 1)), meals.requests)
    }

    @Test
    fun theSnapshotCarriesTheMealsThatFeedCobWithTheDefaultAbsorptionTime() = runTest {
        meals.readings = listOf(
            mealReading(now - 6 * hour - 1, 100.0),
            mealReading(now - 6 * hour, 30.0),
            mealReading(now - hour, null),
            mealReading(now, 20.0),
            mealReading(now + 1, 50.0),
        )
        val result = snapshot()
        assertEquals(listOf(MealCarbs(now - 6 * hour, 30.0), MealCarbs(now, 20.0)), result.meals)
        assertEquals(CarbsOnBoard.at(now, result.meals), result.cobGrams, tolerance)
    }

    @Test
    fun aMappedAbsorptionTimeChangesCobAndTheMealOnlyForItsOwnMeal() = runTest {
        val mapped = ModelSnapshotService(
            insulin, meals, profile, RecordingLogger(), CountingIdGenerator(),
            absorptionTauFor = { reading -> if (reading.eventTime.utcEpochMs == now - hour) 80.0 else null },
        )
        meals.readings = listOf(mealReading(now - hour, 50.0), mealReading(now, 20.0))
        val result = mapped.snapshotAt(now, offsetSeconds)
        assertEquals(listOf(MealCarbs(now - hour, 50.0, 80.0), MealCarbs(now, 20.0, null)), result.meals)
        assertEquals(CarbsOnBoard.at(now, result.meals), result.cobGrams, tolerance)
        val defaultTau = CarbsOnBoard.at(now, listOf(MealCarbs(now - hour, 50.0), MealCarbs(now, 20.0)))
        assertTrue(abs(result.cobGrams - defaultTau) > 1e-3)
    }

    @Test
    fun theDefaultMappingKeepsTheFortyMinuteAbsorptionTime() = runTest {
        meals.readings = listOf(mealReading(now - hour, 50.0))
        val result = snapshot()
        assertEquals(listOf(MealCarbs(now - hour, 50.0)), result.meals)
        assertEquals(CarbsOnBoard.at(now, listOf(MealCarbs(now - hour, 50.0))), result.cobGrams, tolerance)
    }

    @Test
    fun theSnapshotCarriesTheEvaluationTimeFromTheArgument() = runTest {
        assertEquals(now, snapshot().timeMs)
    }
}
