package com.ddiary.forecast

import com.ddiary.domain.insulin.InsulinCategory
import com.ddiary.model.BolusDose
import com.ddiary.model.DefaultInsulinCurves
import com.ddiary.model.ExponentialInsulinCurve
import com.ddiary.model.InsulinActionCurve
import com.ddiary.model.ModelSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private const val MANUAL_PEAK = 90.0
private const val MANUAL_DURATION = 360.0
private const val AGE_MINUTES = 7

class ForecastBasisTest {
    private val engine = BaselineForecastEngine()

    /** Resolves like the real snapshot: a manual timing for one id, the built-in default for every other. */
    private fun snapshot(doses: List<BolusDose>, manualId: String?): ModelSnapshot {
        val base = baselineSnapshot(doses)
        val manual = ExponentialInsulinCurve(MANUAL_PEAK, MANUAL_DURATION, 0.0)
        val curveFor: (String) -> InsulinActionCurve = { id ->
            if (id == manualId) manual else DefaultInsulinCurves.forCatalogId(id, InsulinCategory.BOLUS)
        }
        return base.copy(curveFor = curveFor)
    }

    private fun origin(doses: List<BolusDose>, manualId: String?) =
        engine.forecast(baselineContext(snapshot = snapshot(doses, manualId))).basis.curveOrigin

    @Test
    fun aManualTimingForTheNewestBolusInsulinGivesManual() {
        val doses = listOf(BolusDose(NOW_MS - 30 * MINUTE_MS, 2.0, "novorapid"))
        assertEquals(InsulinCurveOrigin.MANUAL, origin(doses, manualId = "novorapid"))
    }

    @Test
    fun noManualTimingOrNoBolusGivesDefault() {
        val doses = listOf(BolusDose(NOW_MS - 30 * MINUTE_MS, 2.0, "novorapid"))
        assertEquals(InsulinCurveOrigin.DEFAULT, origin(doses, manualId = null))
        assertEquals(InsulinCurveOrigin.DEFAULT, origin(emptyList(), manualId = "novorapid"))
    }

    @Test
    fun theNewestBolusDecidesNotAnOlderOne() {
        val doses = listOf(
            BolusDose(NOW_MS - 90 * MINUTE_MS, 2.0, "novorapid"),
            BolusDose(NOW_MS - 30 * MINUTE_MS, 2.0, "fiasp"),
        )
        assertEquals(InsulinCurveOrigin.DEFAULT, origin(doses, manualId = "novorapid"))
        assertEquals(InsulinCurveOrigin.MANUAL, origin(doses, manualId = "fiasp"))
    }

    @Test
    fun theAgeIsTheNewestReadingInWholeMinutesForEveryHealth() {
        val newest = NOW_MS - AGE_MINUTES * MINUTE_MS - 30_000L
        val readings = flatReadings().filter { it.timeMs < newest } + ForecastReading(newest, 120.0)
        val ok = engine.forecast(baselineContext(readings = readings))
        assertEquals(ForecastHealth.OK, ok.health)
        assertEquals(AGE_MINUTES, ok.basis.newestReadingAgeMinutes)
        val stale = engine.forecast(baselineContext(readings = listOf(ForecastReading(NOW_MS - 25 * MINUTE_MS, 100.0))))
        assertEquals(ForecastHealth.STALE, stale.health)
        assertEquals(25, stale.basis.newestReadingAgeMinutes)
        val noFactor = baselineContext(
            readings = listOf(ForecastReading(NOW_MS - 3 * MINUTE_MS, 100.0)),
            snapshot = baselineSnapshot(carbFactor = null),
        )
        val insufficient = engine.forecast(noFactor)
        assertEquals(ForecastHealth.INSUFFICIENT_DATA, insufficient.health)
        assertEquals(3, insufficient.basis.newestReadingAgeMinutes)
    }

    @Test
    fun noReadingGivesNoAge() {
        val none = engine.forecast(baselineContext(readings = emptyList()))
        assertNull(none.basis.newestReadingAgeMinutes)
    }

    @Test
    fun aNegativeAgeIsRejected() {
        assertFailsWith<IllegalArgumentException> { ForecastBasis(InsulinCurveOrigin.DEFAULT, -1) }
        ForecastBasis(InsulinCurveOrigin.DEFAULT, 0)
    }
}
