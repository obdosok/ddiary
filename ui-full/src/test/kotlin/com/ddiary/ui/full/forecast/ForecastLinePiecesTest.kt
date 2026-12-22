package com.ddiary.ui.full.forecast

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ForecastLinePiecesTest {
    @Test
    fun theLineSplitsAtTheLowConfidenceMinuteAndSharesTheCutPoint() {
        val pieces = forecastLinePieces(forecastPoints(), lowConfidenceFromMinutes = 120)

        assertEquals(FORECAST_NOW_MS + 120 * 60_000L, pieces.confident.last().timeMs)
        assertEquals(pieces.confident.last(), pieces.uncertain.first())
        assertEquals(forecastPoints().size + 1, pieces.confident.size + pieces.uncertain.size)
    }

    @Test
    fun theDottedPartRunsFromTwoHoursToTheFourHourEnd() {
        val pieces = forecastLinePieces(forecastPoints(), lowConfidenceFromMinutes = 120)

        assertEquals(FORECAST_NOW_MS + 240 * 60_000L, pieces.uncertain.last().timeMs)
        assertEquals(25, pieces.uncertain.size)
    }

    @Test
    fun withoutALowConfidenceMinuteTheWholeLineIsConfident() {
        val pieces = forecastLinePieces(forecastPoints(), lowConfidenceFromMinutes = null)

        assertEquals(forecastPoints(), pieces.confident)
        assertTrue(pieces.uncertain.isEmpty())
    }

    @Test
    fun noPointsGiveNoPieces() {
        val pieces = forecastLinePieces(emptyList(), lowConfidenceFromMinutes = 120)

        assertTrue(pieces.confident.isEmpty() && pieces.uncertain.isEmpty())
    }
}
