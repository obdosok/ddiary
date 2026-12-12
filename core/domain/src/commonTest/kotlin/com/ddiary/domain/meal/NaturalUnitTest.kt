package com.ddiary.domain.meal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NaturalUnitTest {

    @Test
    fun exposesAllEightCanonicalEnglishCodes() {
        val codes = NaturalUnit.entries.map { it.code }
        assertEquals(
            listOf("g", "ml", "tsp", "tbsp", "cup", "piece", "slice", "bowl"),
            codes,
        )
    }

    @Test
    fun parsesCanonicalCodesCaseInsensitivelyAndTrimmed() {
        assertEquals(NaturalUnit.G, NaturalUnit.fromCode("g"))
        assertEquals(NaturalUnit.G, NaturalUnit.fromCode(" G "))
        assertEquals(NaturalUnit.ML, NaturalUnit.fromCode("mL"))
        assertEquals(NaturalUnit.TSP, NaturalUnit.fromCode("  TSP\t"))
        assertEquals(NaturalUnit.TBSP, NaturalUnit.fromCode("Tbsp"))
        assertEquals(NaturalUnit.CUP, NaturalUnit.fromCode("cup"))
        assertEquals(NaturalUnit.PIECE, NaturalUnit.fromCode("PIECE"))
        assertEquals(NaturalUnit.SLICE, NaturalUnit.fromCode(" Slice "))
        assertEquals(NaturalUnit.BOWL, NaturalUnit.fromCode("bowl"))
    }

    @Test
    fun returnsNullForUnknownOrBlankCodes() {
        assertNull(NaturalUnit.fromCode(""))
        assertNull(NaturalUnit.fromCode("   "))
        assertNull(NaturalUnit.fromCode("oz"))
        assertNull(NaturalUnit.fromCode("grams"))
    }
}
