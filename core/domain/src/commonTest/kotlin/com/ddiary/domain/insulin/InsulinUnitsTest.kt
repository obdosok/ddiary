package com.ddiary.domain.insulin

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class InsulinUnitsTest {

    @Test
    fun acceptsZeroAndPositiveFiniteDoses() {
        assertEquals(0.0, InsulinUnits(0.0).units)
        assertEquals(0.5, InsulinUnits(0.5).units)
        assertEquals(12.0, InsulinUnits(12.0).units)
        assertEquals(Double.MAX_VALUE, InsulinUnits(Double.MAX_VALUE).units)
    }

    @Test
    fun rejectsNegativeAndNonFiniteDoses() {
        for (units in listOf(-0.1, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException>("Expected rejection of '$units'") {
                InsulinUnits(units)
            }
        }
    }

    @Test
    fun comparesByValue() {
        assertEquals(InsulinUnits(4.5), InsulinUnits(4.5))
        assertEquals(InsulinUnits(4.5).hashCode(), InsulinUnits(4.5).hashCode())
    }
}
