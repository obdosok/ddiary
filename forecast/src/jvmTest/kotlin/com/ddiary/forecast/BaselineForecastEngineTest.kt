package com.ddiary.forecast

import com.ddiary.model.BolusDose
import com.ddiary.model.CarbsOnBoard
import com.ddiary.model.MealAbsorption
import com.ddiary.model.ModelVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MULTIPLIER = 1.2816

class BaselineForecastEngineTest {
    private val engine = BaselineForecastEngine()

    private fun width(result: ForecastResult, step: Int) = result.points[step].let { it.highMgDl - it.lowMgDl }

    @Test
    fun identityAndHorizonOf240MinutesGive49ValidPoints() {
        val result = engine.forecast(baselineContext())
        assertEquals("baseline-physiological", result.modelId)
        assertEquals(1, result.modelVersion)
        assertEquals(ForecastHealth.OK, result.health)
        assertEquals(120, result.lowConfidenceFromMinutes)
        assertEquals(49, result.points.size)
        assertEquals(NOW_MS, result.points.first().timeMs)
        assertEquals(NOW_MS + 240 * MINUTE_MS, result.points.last().timeMs)
        result.points.zipWithNext().forEach { (a, b) -> assertEquals(5 * MINUTE_MS, b.timeMs - a.timeMs) }
    }

    @Test
    fun shorterHorizonGivesFewerPoints() {
        assertEquals(13, engine.forecast(baselineContext(horizonMinutes = 60)).points.size)
    }

    @Test
    fun bandIsZeroWideAtStartAndWidensMonotonically() {
        val result = engine.forecast(baselineContext())
        assertEquals(0.0, width(result, 0))
        (1 until result.points.size).forEach { assertTrue(width(result, it) > width(result, it - 1)) }
    }

    @Test
    fun bandMatchesThePopulationTableOnAFlatSeries() {
        val result = engine.forecast(baselineContext())
        val sixty = result.points[12]
        assertEquals(120.0 + 32.0 * MULTIPLIER, sixty.highMgDl, 1e-6)
        assertEquals(120.0 - 32.0 * MULTIPLIER, sixty.lowMgDl, 1e-6)
    }

    @Test
    fun slowMealWidensTheBandByQuarter() {
        val base = width(engine.forecast(baselineContext()), 12)
        val slow = totalsMeal(NOW_MS - 3 * 60 * MINUTE_MS, 0.0, FORMER_SLOW_KCAL)
        val fast = totalsMeal(NOW_MS - 3 * 60 * MINUTE_MS, 0.0)
        assertEquals(base * 1.25, width(engine.forecast(baselineContext(meals = listOf(slow))), 12), 1e-6)
        assertEquals(base, width(engine.forecast(baselineContext(meals = listOf(fast))), 12), 1e-6)
    }

    @Test
    fun slowMealOlderThanFourHoursOrAfterTheWindowDoesNotWiden() {
        val base = width(engine.forecast(baselineContext()), 12)
        val old = totalsMeal(NOW_MS - 5 * 60 * MINUTE_MS, 0.0, FORMER_SLOW_KCAL)
        val late = totalsMeal(NOW_MS + 5 * 60 * MINUTE_MS, 0.0, FORMER_SLOW_KCAL)
        assertEquals(base, width(engine.forecast(baselineContext(meals = listOf(old, late))), 12), 1e-6)
    }

    @Test
    fun readingAbove300WidensByQuarterAndBothFactorsMultiply() {
        val high = flatReadings(310.0)
        val slow = listOf(totalsMeal(NOW_MS, 0.0, FORMER_SLOW_KCAL))
        val expected = 2.0 * 32.0 * MULTIPLIER
        assertEquals(expected * 1.25, width(engine.forecast(baselineContext(readings = high)), 12), 1e-6)
        val both = engine.forecast(baselineContext(readings = high, meals = slow))
        assertEquals(expected * 1.5625, width(both, 12), 1e-6)
        assertEquals(expected, width(engine.forecast(baselineContext(readings = flatReadings(300.0))), 12), 1e-6)
    }

    @Test
    fun bandIsClampedToTheBoundsAndKeepsCentralInside() {
        val result = engine.forecast(baselineContext(readings = flatReadings(40.0)))
        result.points.forEach {
            assertTrue(it.lowMgDl >= MIN_FORECAST_MG_DL && it.highMgDl <= MAX_FORECAST_MG_DL)
            assertTrue(it.lowMgDl <= it.mgDl && it.mgDl <= it.highMgDl)
        }
        assertEquals(MIN_FORECAST_MG_DL, result.points.last().lowMgDl)
    }

    @Test
    fun parameterVersionsListWhatWasUsedWithoutDuplicates() {
        val snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS - 60 * MINUTE_MS, 2.0, "novorapid")))
        val hypothetical = listOf(HypotheticalDose(NOW_MS, 1.0, "novorapid"))
        val result = engine.forecast(baselineContext(snapshot = snapshot, hypotheticalDoses = hypothetical))
        val expected = listOf(
            ModelVersion("isf-test", 1),
            ModelVersion("kcarb-test", 1),
            CarbsOnBoard.version,
            MealAbsorption.version,
            novorapid.version,
            BandTable.population.version,
        )
        assertEquals(expected, result.parameterVersions)
    }

    @Test
    fun nonOkResultsHaveNoPointsButListKnownVersions() {
        val noCarbFactor = engine.forecast(baselineContext(snapshot = baselineSnapshot(carbFactor = null)))
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, noCarbFactor.health)
        assertTrue(noCarbFactor.points.isEmpty())
        assertEquals(listOf(ModelVersion("isf-test", 1)), noCarbFactor.parameterVersions)
        val stale = engine.forecast(baselineContext(readings = listOf(ForecastReading(NOW_MS - 30 * MINUTE_MS, 100.0))))
        assertEquals(ForecastHealth.STALE, stale.health)
        assertTrue(stale.points.isEmpty())
        val none = engine.forecast(baselineContext(readings = emptyList()))
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, none.health)
    }

    @Test
    fun equalContextsGiveEqualResults() {
        val context = baselineContext(
            snapshot = baselineSnapshot(listOf(BolusDose(NOW_MS - 20 * MINUTE_MS, 3.0, "novorapid"))),
            meals = listOf(totalsMeal(NOW_MS - 10 * MINUTE_MS, 40.0, FORMER_SLOW_KCAL)),
        )
        assertEquals(engine.forecast(context), BaselineForecastEngine().forecast(context.copy()))
    }

    @Test
    fun whatIfDoseLowersTheCurveAndChangesNothingElse() {
        val live = engine.forecast(baselineContext())
        val dose = HypotheticalDose(NOW_MS, 2.0, "novorapid")
        val whatIf = engine.forecast(baselineContext(hypotheticalDoses = listOf(dose)))
        assertTrue(whatIf.points[24].mgDl < live.points[24].mgDl)
        assertEquals(live.points[0], whatIf.points[0])
    }
}
