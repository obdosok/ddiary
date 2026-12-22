package com.ddiary.domain.meal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FoodDefaultItemTest {
    @Test
    fun sugarsShareDefaultsToUnknownAndAcceptsZeroToOne() {
        assertNull(item().sugarsShare)
        for (share in listOf(0.0, 0.4, 1.0)) assertEquals(share, item(share).sugarsShare)
    }

    @Test
    fun rejectsSugarsShareOutsideZeroToOneOrNonFinite() {
        for (share in listOf(-0.1, 1.1, Double.NaN)) {
            assertFailsWith<IllegalArgumentException>("$share") { item(share) }
        }
    }

    private fun item(sugarsShare: Double? = null) = FoodDefaultItem(
        name = "Date",
        naturalUnit = NaturalUnit.PIECE,
        unitGrams = 8.0,
        carbsPerUnitGrams = 6.0,
        proteinPerUnitGrams = 0.1,
        fatPerUnitGrams = 0.0,
        source = "test",
        sugarsShare = sugarsShare,
    )
}
