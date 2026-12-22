package com.ddiary.diary

import com.ddiary.domain.DomainError
import com.ddiary.domain.meal.Macronutrients
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class FakeBarcodeFoodLookupTest {
    private val code = Barcode("5449000000996")

    private val base = RawFoodProduct("Cola", "Brand", 10.6, 0.0, 0.0, 330.0, "fake")

    private fun raw(
        name: String? = base.name,
        carbs: Double? = base.carbsGrams,
        protein: Double? = base.proteinGrams,
        fat: Double? = base.fatGrams,
    ) = base.copy(name = name, carbsGrams = carbs, proteinGrams = protein, fatGrams = fat)

    private suspend fun result(p: RawFoodProduct) = FakeBarcodeFoodLookup(mapOf(code to p)).lookup(code)

    @Test
    fun validProductIsFoundWithRecomputedKcal() = runTest {
        val found = assertIs<BarcodeLookupResult.Found>(result(raw(carbs = 10.0, protein = 2.0, fat = 1.0)))
        assertEquals(Macronutrients(10.0, 2.0, 1.0), found.product.per100g)
        assertEquals(57.0, found.product.per100g.kcal)
        assertEquals(330.0, found.product.servingSizeGrams)
    }

    @Test
    fun missingMacroIsIncompleteNeverZero() = runTest {
        assertEquals(BarcodeLookupResult.Incomplete, result(raw(fat = null)))
        assertEquals(BarcodeLookupResult.Incomplete, result(raw(carbs = null, protein = null, fat = null)))
    }

    @Test
    fun negativeOrNonFiniteValueIsAnError() = runTest {
        for (bad in listOf(-0.1, Double.NaN, Double.POSITIVE_INFINITY)) {
            val error = assertIs<BarcodeLookupResult.Error>(result(raw(protein = bad)))
            assertIs<DomainError.Validation>(error.error)
        }
    }

    @Test
    fun invalidValueWinsOverMissingMacro() = runTest {
        assertIs<BarcodeLookupResult.Error>(result(raw(carbs = -1.0, fat = null)))
    }

    @Test
    fun sumAboveHundredGramsIsAnErrorButExactlyHundredIsFound() = runTest {
        assertIs<BarcodeLookupResult.Error>(result(raw(carbs = 60.0, protein = 30.0, fat = 10.1)))
        assertIs<BarcodeLookupResult.Found>(result(raw(carbs = 60.0, protein = 30.0, fat = 10.0)))
    }

    @Test
    fun nameIsSanitizedAndKeptAsPlainText() = runTest {
        val name = "  \u202EEvil\u0000 <script>alert(1)</script> '; DROP TABLE meals;--\n "
        val found = assertIs<BarcodeLookupResult.Found>(result(raw(name = name)))
        assertEquals("Evil <script>alert(1)</script> '; DROP TABLE meals;--", found.product.name)
    }

    @Test
    fun longNameIsCappedWithoutSplittingASurrogatePair() = runTest {
        val name = "a".repeat(FOOD_PRODUCT_NAME_MAX_LENGTH - 1) + "\uD83C\uDF55"
        val found = assertIs<BarcodeLookupResult.Found>(result(raw(name = name)))
        assertEquals(FOOD_PRODUCT_NAME_MAX_LENGTH - 1, found.product.name.length)
    }

    @Test
    fun emptyNameUsesBrandAndNoNameNorBrandIsIncomplete() = runTest {
        val named = assertIs<BarcodeLookupResult.Found>(result(raw(name = " \u202E ")))
        assertEquals("Brand", named.product.name)
        assertEquals(BarcodeLookupResult.Incomplete, result(raw(name = null).copy(brand = " ")))
        assertEquals(BarcodeLookupResult.Incomplete, result(raw(name = "").copy(brand = null)))
        assertIs<BarcodeLookupResult.Error>(result(raw(name = "", carbs = -1.0)))
    }

    @Test
    fun blankBrandAndBadServingAreDropped() = runTest {
        val found = assertIs<BarcodeLookupResult.Found>(result(base.copy(brand = " ", servingSizeGrams = -5.0)))
        assertNull(found.product.brand)
        assertNull(found.product.servingSizeGrams)
    }

    private suspend fun sugarsOf(sugars: Double?, carbs: Double = 10.0): Double? =
        assertIs<BarcodeLookupResult.Found>(result(raw(carbs = carbs).copy(sugarsGrams = sugars)))
            .product.sugarsPer100g

    @Test
    fun sugarsComeThroughAndAreUnknownWhenMissing() = runTest {
        assertEquals(4.5, sugarsOf(4.5))
        assertEquals(0.0, sugarsOf(0.0))
        assertEquals(10.0, sugarsOf(10.0))
        assertNull(sugarsOf(null))
    }

    @Test
    fun badSugarsBecomeUnknownAndNeverBlockTheProduct() = runTest {
        for (bad in listOf(-0.1, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertNull(sugarsOf(bad), bad.toString())
        }
    }

    @Test
    fun sugarsAboveCarbsAreUnknownBeyondHalfAGramAndCappedWithin() = runTest {
        assertNull(sugarsOf(10.6))
        assertEquals(10.0, sugarsOf(10.5))
        assertEquals(10.0, sugarsOf(10.3))
        assertNull(sugarsOf(0.6, carbs = 0.0))
        assertEquals(0.0, sugarsOf(0.4, carbs = 0.0))
    }

    @Test
    fun unknownBarcodeIsNotFoundAndConfiguredFailureIsAnError() = runTest {
        assertEquals(BarcodeLookupResult.NotFound, FakeBarcodeFoodLookup().lookup(code))
        val failure = DomainError.Unavailable(IllegalStateException("down"))
        assertEquals(BarcodeLookupResult.Error(failure), FakeBarcodeFoodLookup(failure = failure).lookup(code))
    }

    @Test
    fun barcodeRejectsNonDigitsAndHidesItsValue() {
        assertFailsWith<IllegalArgumentException> { Barcode("12 34567890") }
        assertFailsWith<IllegalArgumentException> { Barcode("1234567") }
        assertNull(Barcode.parseOrNull("abc"))
        assertEquals(code, Barcode.parseOrNull(" 5449000000996 "))
        assertEquals("Barcode(***)", code.toString())
    }
}
