package com.ddiary.domain.meal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MealComponentTest {

    @Test
    fun computesTotalMacrosAndDeterministicKcalFromUnitCount() {
        val eggs = MealComponent(
            name = "Boiled egg",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.5, proteinGrams = 6.0, fatGrams = 5.0),
            gramsPerUnit = 50.0,
        )

        assertEquals(Macronutrients(carbsGrams = 1.0, proteinGrams = 12.0, fatGrams = 10.0), eggs.totalMacros)
        // 1*4 + 12*4 + 10*9 = 4 + 48 + 90 = 142
        assertEquals(142.0, eggs.totalMacros.kcal)
    }

    @Test
    fun scalesUnitCountProportionallyWhilePreservingMacrosPerUnitAndGramsPerUnit() {
        val perSlice = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0)
        val bread = MealComponent(
            name = "Whole wheat bread",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 2.0,
            macrosPerUnit = perSlice,
            gramsPerUnit = 30.0,
        )

        val scaled = bread.scale(1.5)

        assertEquals(3.0, scaled.unitCount)
        assertEquals(30.0, scaled.gramsPerUnit)
        assertEquals(perSlice, scaled.macrosPerUnit)
        assertEquals(Macronutrients(carbsGrams = 45.0, proteinGrams = 9.0, fatGrams = 3.0), scaled.totalMacros)
        // 45*4 + 9*4 + 3*9 = 180 + 36 + 27 = 243
        assertEquals(243.0, scaled.totalMacros.kcal)
    }

    @Test
    fun scalesComponentWithNullGramsPerUnitKeepingItNull() {
        val apple = MealComponent(
            name = "Apple",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 20.0, proteinGrams = 0.5, fatGrams = 0.2),
            gramsPerUnit = null,
        )

        val half = apple.scale(0.5)

        assertEquals(0.5, half.unitCount)
        assertNull(half.gramsPerUnit)
        assertEquals(Macronutrients(carbsGrams = 10.0, proteinGrams = 0.25, fatGrams = 0.1), half.totalMacros)
    }

    @Test
    fun keepsOptionalTextureDishMarkAndMacroSource() {
        val defaults = MealComponent(
            name = "Apple",
            naturalUnit = NaturalUnit.PIECE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 20.0, proteinGrams = 0.5, fatGrams = 0.2),
        )
        val soup = defaults.copy(
            name = "Beet soup",
            naturalUnit = NaturalUnit("handful"),
            macrosPerUnit = Macronutrients(carbsGrams = 10.0, proteinGrams = 2.0, fatGrams = 1.0),
            gramsPerUnit = 200.0,
            texture = MealTexture.LIQUID,
            isDish = true,
            macroSource = MacroSource.MANUAL,
        )

        assertNull(defaults.texture)
        assertFalse(defaults.isDish)
        assertNull(defaults.macroSource)
        assertEquals(MealTexture.LIQUID, soup.texture)
        assertTrue(soup.isDish)
        assertEquals(MacroSource.MANUAL, soup.macroSource)
        assertEquals("handful", soup.naturalUnit.code)
    }

    @Test
    fun acceptsNullAndInRangeSugarsShareAndKeepsItOnScale() {
        val base = dateComponent()

        assertNull(base.sugarsShare)
        for (share in listOf(0.0, 0.4, 1.0)) {
            assertEquals(share, base.copy(sugarsShare = share).sugarsShare)
        }
        assertEquals(0.4, base.copy(sugarsShare = 0.4).scale(0.5).sugarsShare)
    }

    @Test
    fun rejectsSugarsShareOutsideZeroToOneOrNonFinite() {
        val base = dateComponent()

        for (share in listOf(-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException>("$share") { base.copy(sugarsShare = share) }
        }
    }

    @Test
    fun rejectsNonPositiveOrNonFiniteScaleFactor() {
        val component = component(
            name = "Oats",
            unit = NaturalUnit.G,
            unitCount = 50.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.66, proteinGrams = 0.17, fatGrams = 0.07),
            gramsPerUnit = 1.0,
        )

        assertFailsWith<IllegalArgumentException> { component.scale(0.0) }
        assertFailsWith<IllegalArgumentException> { component.scale(-1.0) }
        assertFailsWith<IllegalArgumentException> { component.scale(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { component.scale(Double.POSITIVE_INFINITY) }
    }

    @Test
    fun rejectsBlankName() {
        val macros = Macronutrients(carbsGrams = 10.0, proteinGrams = 2.0, fatGrams = 1.0)
        assertFailsWith<IllegalArgumentException> {
            MealComponent(name = "", naturalUnit = NaturalUnit.PIECE, unitCount = 1.0, macrosPerUnit = macros)
        }
        assertFailsWith<IllegalArgumentException> {
            MealComponent(name = "   ", naturalUnit = NaturalUnit.PIECE, unitCount = 1.0, macrosPerUnit = macros)
        }
    }

    @Test
    fun rejectsNonPositiveOrNonFiniteUnitCount() {
        val macros = Macronutrients(carbsGrams = 10.0, proteinGrams = 2.0, fatGrams = 1.0)
        for (invalid in listOf(0.0, -2.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> {
                MealComponent(
                    name = "Bread",
                    naturalUnit = NaturalUnit.SLICE,
                    unitCount = invalid,
                    macrosPerUnit = macros,
                )
            }
        }
    }

    @Test
    fun rejectsNonPositiveOrNonFiniteGramsPerUnit() {
        val macros = Macronutrients(carbsGrams = 0.0, proteinGrams = 0.0, fatGrams = 0.0)
        for (invalid in listOf(0.0, -10.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> {
                MealComponent(
                    name = "Water",
                    naturalUnit = NaturalUnit.ML,
                    unitCount = 200.0,
                    macrosPerUnit = macros,
                    gramsPerUnit = invalid,
                )
            }
        }
    }

    @Test
    fun enforcesPerUnitMacrosDoNotExceedGramsPerUnitBeyondTolerance() {
        val exact = MealComponent(
            name = "Olive oil",
            naturalUnit = NaturalUnit.TBSP,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.0, proteinGrams = 0.0, fatGrams = 14.0),
            gramsPerUnit = 14.0,
        )
        assertEquals(14.0, exact.totalMacros.fatGrams)

        val withinTolerance = MealComponent(
            name = "Sugar",
            naturalUnit = NaturalUnit.TSP,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(
                carbsGrams = 4.0 + GRAMS_TOLERANCE / 2.0,
                proteinGrams = 0.0,
                fatGrams = 0.0,
            ),
            gramsPerUnit = 4.0,
        )
        assertEquals(4.0, withinTolerance.gramsPerUnit)

        assertFailsWith<IllegalArgumentException> {
            MealComponent(
                name = "Impossible bar",
                naturalUnit = NaturalUnit.PIECE,
                unitCount = 2.0,
                macrosPerUnit = Macronutrients(carbsGrams = 20.0, proteinGrams = 10.0, fatGrams = 5.0),
                gramsPerUnit = 30.0, // per-unit macros = 35g > 30g
            )
        }
    }

    @Test
    fun enforcesPerGramMacroCapForGramUnitWithAndWithoutGramsPerUnit() {
        val pureFat = MealComponent(
            name = "Olive oil",
            naturalUnit = NaturalUnit.G,
            unitCount = 15.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.0, proteinGrams = 0.0, fatGrams = 1.0),
            gramsPerUnit = null,
        )
        assertEquals(15.0, pureFat.totalMacros.fatGrams)

        val withinTolerance = MealComponent(
            name = "Pure starch",
            naturalUnit = NaturalUnit.G,
            unitCount = 10.0,
            macrosPerUnit = Macronutrients(
                carbsGrams = 1.0 + GRAMS_TOLERANCE / 2.0,
                proteinGrams = 0.0,
                fatGrams = 0.0,
            ),
            gramsPerUnit = null,
        )
        assertEquals(10.0, withinTolerance.unitCount)

        assertFailsWith<IllegalArgumentException> {
            MealComponent(
                name = "Impossible powder (null gramsPerUnit)",
                naturalUnit = NaturalUnit.G,
                unitCount = 10.0,
                macrosPerUnit = Macronutrients(carbsGrams = 0.6, proteinGrams = 0.3, fatGrams = 0.2),
                gramsPerUnit = null,
            )
        }

        assertFailsWith<IllegalArgumentException> {
            MealComponent(
                name = "Impossible powder (with gramsPerUnit)",
                naturalUnit = NaturalUnit.G,
                unitCount = 10.0,
                macrosPerUnit = Macronutrients(carbsGrams = 0.6, proteinGrams = 0.3, fatGrams = 0.2),
                gramsPerUnit = 2.0,
            )
        }
    }

    @Test
    fun allowsMacrosPerMlAboveOneGramForDenseLiquids() {
        val honeyNoGrams = MealComponent(
            name = "Honey",
            naturalUnit = NaturalUnit.ML,
            unitCount = 10.0,
            macrosPerUnit = Macronutrients(carbsGrams = 1.15, proteinGrams = 0.0, fatGrams = 0.0),
            gramsPerUnit = null,
        )
        assertEquals(11.5, honeyNoGrams.totalMacros.carbsGrams, 1e-9)

        val honeyWithGrams = MealComponent(
            name = "Honey",
            naturalUnit = NaturalUnit.ML,
            unitCount = 10.0,
            macrosPerUnit = Macronutrients(carbsGrams = 1.15, proteinGrams = 0.0, fatGrams = 0.0),
            gramsPerUnit = 1.4,
        )
        assertEquals(11.5, honeyWithGrams.totalMacros.carbsGrams, 1e-9)
    }

    private fun dateComponent(): MealComponent = component(
        name = "Date",
        unit = NaturalUnit.PIECE,
        unitCount = 2.0,
        macrosPerUnit = Macronutrients(carbsGrams = 5.0, proteinGrams = 0.0, fatGrams = 0.0),
        gramsPerUnit = null,
    )

    private fun component(
        name: String,
        unit: NaturalUnit,
        unitCount: Double,
        macrosPerUnit: Macronutrients,
        gramsPerUnit: Double?,
    ): MealComponent = MealComponent(
        name = name,
        naturalUnit = unit,
        unitCount = unitCount,
        macrosPerUnit = macrosPerUnit,
        gramsPerUnit = gramsPerUnit,
    )
}
