package com.ddiary.app.full

import com.ddiary.forecast.ForecastHealth
import com.ddiary.forecast.ForecastPoint
import com.ddiary.forecast.ForecastResult
import com.ddiary.ui.full.forecast.ForecastUiPoint
import com.ddiary.ui.full.forecast.ForecastUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ForecastUiMapperTest {
    private fun result(health: ForecastHealth, points: List<ForecastPoint> = emptyList()) = ForecastResult(
        points = points,
        modelId = "baseline-physiological",
        modelVersion = 1,
        parameterVersions = emptyList(),
        health = health,
        lowConfidenceFromMinutes = LOW_CONFIDENCE_MINUTES,
    )

    @Test
    fun noResultIsHiddenWhileLoadingOrAfterAFailedRun() {
        assertEquals(ForecastUiState.Hidden, null.toForecastUiState())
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
        assertEquals(ForecastUiState.Stale(minutes = null), result(ForecastHealth.STALE).toForecastUiState())
    }

    private companion object {
        const val LOW_CONFIDENCE_MINUTES = 120
        const val DEFAULT_CURVE_HOURS = 5
    }
}
