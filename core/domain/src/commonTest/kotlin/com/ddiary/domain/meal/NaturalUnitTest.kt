package com.ddiary.domain.meal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NaturalUnitTest {

    @Test
    fun exposesAllNineBuiltInCodes() {
        val builtIns = listOf(
            NaturalUnit.G,
            NaturalUnit.ML,
            NaturalUnit.PIECE,
            NaturalUnit.SLICE,
            NaturalUnit.PORTION,
            NaturalUnit.CUP,
            NaturalUnit.BOWL,
            NaturalUnit.TSP,
            NaturalUnit.TBSP,
        )
        assertEquals(
            listOf("g", "ml", "piece", "slice", "portion", "cup", "bowl", "tsp", "tbsp"),
            builtIns.map { it.code },
        )
        assertTrue(builtIns.all { it.isBuiltIn })
    }

    @Test
    fun parsesBuiltInCodesCaseInsensitivelyAndTrimmed() {
        assertEquals(NaturalUnit.G, NaturalUnit.fromCode("g"))
        assertEquals(NaturalUnit.G, NaturalUnit.fromCode(" G "))
        assertEquals(NaturalUnit.ML, NaturalUnit.fromCode("mL"))
        assertEquals(NaturalUnit.TSP, NaturalUnit.fromCode("  TSP\t"))
        assertEquals(NaturalUnit.TBSP, NaturalUnit.fromCode("Tbsp"))
        assertEquals(NaturalUnit.CUP, NaturalUnit.fromCode("cup"))
        assertEquals(NaturalUnit.PIECE, NaturalUnit.fromCode("PIECE"))
        assertEquals(NaturalUnit.SLICE, NaturalUnit.fromCode(" Slice "))
        assertEquals(NaturalUnit.BOWL, NaturalUnit.fromCode("bowl"))
        assertEquals(NaturalUnit.PORTION, NaturalUnit("Portion"))
        assertEquals(NaturalUnit.PIECE, NaturalUnit(" PIECE "))
    }

    @Test
    fun keepsUserUnitsAsTypedButTrimmed() {
        val handful = NaturalUnit.fromCode(" handful ")
        val capital = NaturalUnit("Handful")

        assertEquals("handful", handful.code)
        assertEquals("Handful", capital.code)
        assertFalse(handful.isBuiltIn)
        assertFalse(capital.isBuiltIn)
        assertEquals(handful, NaturalUnit("handful"))
        assertEquals("handful", handful.code)
    }

    @Test
    fun rejectsBlankCodes() {
        for (blank in listOf("", "   ", "\t\n")) {
            assertFailsWith<IllegalArgumentException>("Expected rejection of '$blank'") {
                NaturalUnit.fromCode(blank)
            }
            assertFailsWith<IllegalArgumentException>("Expected rejection of '$blank'") {
                NaturalUnit(blank)
            }
        }
    }
}
