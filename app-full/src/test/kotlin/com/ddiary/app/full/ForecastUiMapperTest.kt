package com.ddiary.app.full

import com.ddiary.forecast.ForecastBasis
import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastPoint
import com.ddiary.forecast.ForecastResult
import com.ddiary.forecast.InsulinCurveOrigin
import com.ddiary.ui.full.forecast.ForecastUiPoint
import com.ddiary.ui.full.forecast.ForecastUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class ForecastUiMapperTest {
    private fun result(
        health: ForecastHealth,
        points: List<ForecastPoint> = emptyList(),
        basis: ForecastBasis = ForecastBasis(InsulinCurveOrigin.DEFAULT, null),
    ) = ForecastResult(
        points = points,
        modelId = "baseline-physiological",
        modelVersion = 1,
        parameterVersions = emptyList(),
        health = health,
        lowConfidenceFromMinutes = LOW_CONFIDENCE_MINUTES,
        basis = basis,
    )

    @Test
    fun loadingIsHiddenAndAFailedRunIsUnavailable() {
        assertEquals(ForecastUiState.Hidden, ForecastState.Loading.toForecastUiState())
        assertEquals(ForecastUiState.Unavailable, ForecastState.Failed.toForecastUiState())
    }

    @Test
    fun aReadyStateMapsItsResult() {
        val ready = ForecastState.Ready(result(ForecastHealth.INSUFFICIENT_DATA))
        assertEquals(ForecastUiState.InsufficientData, ready.toForecastUiState())
    }

    @Test
    fun aStaleResultShowsTheRealReadingAge() {
        val stale = result(ForecastHealth.STALE, basis = ForecastBasis(InsulinCurveOrigin.DEFAULT, 25))
        assertEquals(ForecastUiState.Stale(minutes = 25), stale.toForecastUiState())
    }

    @Test
    fun theCaveatShowsOnlyForTheDefaultCurve() {
        val points = listOf(ForecastPoint(1_000L, 100.0, 90.0, 118.0))
        val manual = result(ForecastHealth.OK, points, ForecastBasis(InsulinCurveOrigin.MANUAL, 2))
        assertNull(assertIs<ForecastUiState.Success>(manual.toForecastUiState()).defaultInsulinCurveHours)
        val default = result(ForecastHealth.OK, points, ForecastBasis(InsulinCurveOrigin.DEFAULT, 2))
        val shown = assertIs<ForecastUiState.Success>(default.toForecastUiState())
        assertEquals(DEFAULT_CURVE_HOURS, shown.defaultInsulinCurveHours)
    }

    @Test
    fun anOkResultCarriesPointsModelAndTheDefaultCurveCaveat() {
        val state = result(ForecastHealth.OK, listOf(ForecastPoint(1_000L, 100.0, 90.0, 118.0))).toForecastUiState()

        val success = assertIs<ForecastUiState.Success>(state)
        assertEquals(listOf(ForecastUiPoint(1_000L, 100.0, 90.0, 118.0)), success.points)
        assertEquals("baseline-physiological", success.modelId)
        assertEquals(1, success.modelVersion)
        assertEquals(LOW_CONFIDENCE_MINUTES, success.lowConfidenceFromMinutes)
        assertEquals(DEFAULT_CURVE_HOURS, success.defaultInsulinCurveHours)
    }

    @Test
    fun anOkResultWithoutPointsShowsNothing() {
        assertEquals(ForecastUiState.Hidden, result(ForecastHealth.OK).toForecastUiState())
    }

    @Test
    fun insufficientDataAndStaleMapToTheirOwnStates() {
        assertEquals(ForecastUiState.InsufficientData, result(ForecastHealth.INSUFFICIENT_DATA).toForecastUiState())
            }

    private companion object {
        const val LOW_CONFIDENCE_MINUTES = 120
        const val DEFAULT_CURVE_HOURS = 5
    }
}
