package com.ddiary.domain.glucose

import io.kotest.property.Arb
import io.kotest.property.arbitrary.double
import io.kotest.property.checkAll
import kotlinx.coroutines.test.runTest
import kotlin.math.round
import kotlin.test.Test
import kotlin.test.assertEquals

class GlucoseValuePropertyTest {

    @Test
    fun mmolLDisplayRoundtripsAcrossPhysiologicalRange() = runTest {
        checkAll(
            iterations = 2000,
            Arb.double(min = 1.6, max = 27.8, includeNaNs = false),
        ) { mmolL ->
            val expected = round(mmolL * 10.0) / 10.0
            val actual = GlucoseValue.fromMmolL(mmolL).mmolL
            assertEquals(expected, actual, "Display roundtrip failed for mmol/L=$mmolL")
        }
    }

    @Test
    fun regressionMmolLDisplayRoundtripForCounterexample10_149() {
        assertEquals(10.1, GlucoseValue.fromMmolL(10.149).mmolL)
    }
}
