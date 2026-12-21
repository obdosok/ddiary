package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertFailsWith

class ForecastResultValidationTest {
    private fun rejects(block: () -> Unit) {
        assertFailsWith<IllegalArgumentException> { block() }
    }

    @Test
    fun pointsAreStrictlyAscending() {
        result(listOf(point(1), point(2)), ForecastHealth.OK)
        rejects { result(listOf(point(1), point(1)), ForecastHealth.OK) }
        rejects { result(listOf(point(2), point(1)), ForecastHealth.OK) }
    }

    @Test
    fun anOkResultMayBeEmpty() {
        result(emptyList(), ForecastHealth.OK)
    }

    @Test
    fun insufficientDataHasNoPoints() {
        result(emptyList(), ForecastHealth.INSUFFICIENT_DATA)
        rejects { result(listOf(point(1)), ForecastHealth.INSUFFICIENT_DATA) }
    }

    @Test
    fun staleHasNoPoints() {
        result(emptyList(), ForecastHealth.STALE)
        rejects { result(listOf(point(1)), ForecastHealth.STALE) }
    }

    @Test
    fun modelIdIsNotBlankAndVersionAtLeastOne() {
        result(modelId = "x", modelVersion = 1)
        rejects { result(modelId = " ") }
        rejects { result(modelVersion = 0) }
    }

    @Test
    fun lowConfidenceIsNullOrPositive() {
        result(lowConfidenceFromMinutes = null)
        result(lowConfidenceFromMinutes = 1)
        rejects { result(lowConfidenceFromMinutes = 0) }
        rejects { result(lowConfidenceFromMinutes = -5) }
    }
}
