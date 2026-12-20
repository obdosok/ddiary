package com.ddiary.forecast

import kotlin.test.Test
import kotlin.test.assertEquals

class ForecastHealthTest {
    @Test
    fun hasExactlyTheThreeValuesOfTheModuleSpec() {
        assertEquals(
            listOf(ForecastHealth.OK, ForecastHealth.STALE, ForecastHealth.INSUFFICIENT_DATA),
            ForecastHealth.entries,
        )
    }
}
