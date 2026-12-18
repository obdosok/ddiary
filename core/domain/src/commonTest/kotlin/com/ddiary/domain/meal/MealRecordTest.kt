package com.ddiary.domain.meal

import com.ddiary.domain.SourceId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MealRecordTest {

    @Test
    fun allowsManualMealWithZeroComponentsWhenTextIsNotBlankAndCarbsStayUnknown() {
        val record = MealRecord(text = "beet soup", components = emptyList())

        assertFalse(record.isImported)
        assertNull(record.carbsGrams)
        assertNull(record.kcal)
    }

    @Test
    fun rejectsManualMealWithZeroComponentsAndBlankText() {
        assertFailsWith<IllegalArgumentException> { MealRecord(text = "", components = emptyList()) }
        assertFailsWith<IllegalArgumentException> {
            MealRecord(text = "  ", components = emptyList(), source = SourceId.MANUAL)
        }
    }

    @Test
    fun allowsImportedMealWithZeroComponentsAndNoCarbsWithoutReportingZeroGrams() {
        val record = MealRecord(
            text = "beet soup",
            components = emptyList(),
            source = SourceId.LOCAL_COMPANION,
        )

        assertTrue(record.isImported)
        assertNull(record.reportedCarbsGrams)
        assertNull(record.carbsSource)
        assertNull(record.carbsGrams)
        assertEquals(Macronutrients(carbsGrams = 0.0, proteinGrams = 0.0, fatGrams = 0.0), record.totalMacros)
    }

    @Test
    fun allowsImportedMealWithZeroComponentsAndReportedCarbsOnlyWithoutKcal() {
        val record = MealRecord(
            text = "beet soup",
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            carbsSource = CarbsSource.MANUAL,
            reportedProteinGrams = 12.0,
            source = SourceId.LOCAL_COMPANION,
        )

        assertEquals(41.0, record.reportedCarbsGrams)
        assertEquals(12.0, record.reportedProteinGrams)
        assertNull(record.reportedFatGrams)
        assertEquals(41.0, record.carbsGrams)
        assertEquals(CarbsSource.MANUAL, record.carbsSource)
        assertNull(record.kcal)
    }

    @Test
    fun computesKcalFromReportedGramsOnlyWhenAllThreeAreReported() {
        val complete = MealRecord(
            text = "beet soup",
            components = emptyList(),
            reportedCarbsGrams = 41.0,
            reportedProteinGrams = 12.5,
            reportedFatGrams = 3.0,
            source = SourceId.LOCAL_COMPANION,
        )
        val missingFat = complete.copy(reportedFatGrams = null)

        // kcal = 41*4 + 12.5*4 + 3*9 = 164 + 50 + 27 = 241
        assertEquals(241.0, requireNotNull(complete.kcal), 1e-9)
        assertNull(missingFat.kcal)
        assertNull(
            MealRecord(
                text = "beet soup",
                components = emptyList(),
                source = SourceId.LOCAL_COMPANION,
            ).kcal,
        )
    }

    @Test
    fun allowsImportedMealWithZeroComponentsAndProteinOrFatWithoutCarbs() {
        val record = MealRecord(
            text = "beet soup",
            components = emptyList(),
            reportedProteinGrams = 12.0,
            reportedFatGrams = 3.0,
            source = SourceId.LOCAL_COMPANION,
        )

        assertNull(record.carbsGrams)
        assertNull(record.kcal)
        assertEquals(12.0, record.reportedProteinGrams)
        assertEquals(3.0, record.reportedFatGrams)
    }

    @Test
    fun rejectsCarbsSourceWithoutReportedCarbsWithComponents() {
        val component = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        )
        assertFailsWith<IllegalArgumentException> {
            MealRecord(
                text = "toast",
                components = listOf(component),
                carbsSource = CarbsSource.MANUAL,
            )
        }
    }

    @Test
    fun keepsAbsentAnalysisApartFromEmptyAnalysis() {
        val absent = MealRecord(
            text = "beet soup",
            components = emptyList(),
            source = SourceId.LOCAL_COMPANION,
        )
        val empty = absent.copy(analysis = "")
        val text = absent.copy(analysis = "Beet soup\nNAME: Beet soup")

        assertNull(absent.analysis)
        assertEquals("", empty.analysis)
        assertEquals("Beet soup\nNAME: Beet soup", text.analysis)
    }

    @Test
    fun carbsSourceCodesRoundTripAndUnknownCodesReturnNull() {
        assertEquals(
            listOf("manual", "preset", "llm", "anchor"),
            CarbsSource.entries.map { it.code },
        )
        CarbsSource.entries.forEach { source ->
            assertEquals(source, CarbsSource.fromCode(source.code))
        }
        assertEquals(CarbsSource.ANCHOR, CarbsSource.fromCode(" ANCHOR "))
        assertNull(CarbsSource.fromCode("portion-scaled"))
        assertNull(CarbsSource.fromCode(""))
    }

    @Test
    fun computesTotalsAndKcalFromComponentsAndPreservesReportedCarbs() {
        val component = MealComponent(
            name = "Beet soup",
            naturalUnit = NaturalUnit.G,
            unitCount = 250.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.12, proteinGrams = 0.02, fatGrams = 0.01),
            gramsPerUnit = 1.0,
        )
        val record = MealRecord(
            text = "beet soup",
            components = listOf(component),
            reportedCarbsGrams = 31.0,
            carbsSource = CarbsSource.LLM,
            analysis = "",
            source = SourceId.LOCAL_COMPANION,
        )

        assertEquals(30.0, record.totalMacros.carbsGrams, 1e-9)
        assertEquals(5.0, record.totalMacros.proteinGrams, 1e-9)
        assertEquals(2.5, record.totalMacros.fatGrams, 1e-9)
        // kcal = 30*4 + 5*4 + 2.5*9 = 120 + 20 + 22.5 = 162.5
        assertEquals(162.5, record.totalMacros.kcal, 1e-9)
        assertEquals(31.0, record.reportedCarbsGrams)
        assertEquals(31.0, requireNotNull(record.carbsGrams))
        assertEquals(CarbsSource.LLM, record.carbsSource)
        assertTrue(record.isImported)
    }

    @Test
    fun kcalUsesReportedGramsWhenAllThreeAreReportedEvenWithComponents() {
        val component = MealComponent(
            name = "Beet soup",
            naturalUnit = NaturalUnit.G,
            unitCount = 250.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.12, proteinGrams = 0.02, fatGrams = 0.01),
            gramsPerUnit = 1.0,
        )
        val record = MealRecord(
            text = "beet soup",
            components = listOf(component),
            reportedCarbsGrams = 41.0,
            reportedProteinGrams = 12.5,
            reportedFatGrams = 3.0,
            source = SourceId.LOCAL_COMPANION,
        )

        // Reported: 41*4 + 12.5*4 + 3*9 = 241; components would give 162.5.
        assertEquals(241.0, requireNotNull(record.kcal), 1e-9)
        assertEquals(41.0, requireNotNull(record.carbsGrams), 1e-9)
    }

    @Test
    fun mealWithComponentsAndNoReportedCarbsReturnsComponentTotal() {
        val component = MealComponent(
            name = "Beet soup",
            naturalUnit = NaturalUnit.G,
            unitCount = 250.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.12, proteinGrams = 0.02, fatGrams = 0.01),
            gramsPerUnit = 1.0,
        )
        val record = MealRecord(
            text = "beet soup",
            components = listOf(component),
            source = SourceId.LOCAL_COMPANION,
        )

        assertNull(record.reportedCarbsGrams)
        assertEquals(30.0, requireNotNull(record.carbsGrams), 1e-9)
        assertEquals(30.0, record.totalMacros.carbsGrams, 1e-9)
    }

    @Test
    fun manualMealComputesCarbsFromComponents() {
        val component = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        )
        val record = MealRecord(
            text = "toast",
            components = listOf(component),
        )

        assertFalse(record.isImported)
        assertEquals(30.0, record.carbsGrams)
        assertEquals(30.0, record.totalMacros.carbsGrams, 1e-9)
    }

    @Test
    fun rejectsInvalidReportedCarbs() {
        val component = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        )
        for (bad in listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> {
                MealRecord(text = "toast", components = listOf(component), reportedCarbsGrams = bad)
            }
        }
    }

    @Test
    fun rejectsInvalidReportedProteinAndFat() {
        val badValues = listOf(-1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)
        for (bad in badValues) {
            assertFailsWith<IllegalArgumentException> {
                MealRecord(
                    text = "beet soup",
                    components = emptyList(),
                    reportedProteinGrams = bad,
                    source = SourceId.LOCAL_COMPANION,
                )
            }
            assertFailsWith<IllegalArgumentException> {
                MealRecord(
                    text = "beet soup",
                    components = emptyList(),
                    reportedFatGrams = bad,
                    source = SourceId.LOCAL_COMPANION,
                )
            }
        }
    }

    @Test
    fun portionFactorMultipliesComponentCarbsAndKcalWhileKeepingComponentsUnscaled() {
        val toast = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 2.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
            gramsPerUnit = 30.0,
        )
        val record = MealRecord(
            text = "toast",
            components = listOf(toast),
            portionFactor = 1.5,
            duration = MealDuration.ABOUT_30,
        )

        // Base: carbs 30, protein 6, fat 2; kcal 30*4 + 6*4 + 2*9 = 162.
        // ×1.5: carbs 45, protein 9, fat 3; kcal 45*4 + 9*4 + 3*9 = 243.
        assertEquals(45.0, record.totalMacros.carbsGrams, 1e-9)
        assertEquals(9.0, record.totalMacros.proteinGrams, 1e-9)
        assertEquals(3.0, record.totalMacros.fatGrams, 1e-9)
        assertEquals(243.0, requireNotNull(record.kcal), 1e-9)
        assertEquals(45.0, requireNotNull(record.carbsGrams), 1e-9)
        assertEquals(listOf(toast), record.components)
        assertEquals(1.5, record.portionFactor)
        assertEquals(MealDuration.ABOUT_30, record.duration)
    }

    @Test
    fun importedReportedGramsAreNeverMultipliedByPortionFactor() {
        val component = MealComponent(
            name = "Beet soup",
            naturalUnit = NaturalUnit.G,
            unitCount = 250.0,
            macrosPerUnit = Macronutrients(carbsGrams = 0.12, proteinGrams = 0.02, fatGrams = 0.01),
            gramsPerUnit = 1.0,
        )
        val record = MealRecord(
            text = "beet soup",
            components = listOf(component),
            reportedCarbsGrams = 41.0,
            reportedProteinGrams = 12.5,
            reportedFatGrams = 3.0,
            source = SourceId.LOCAL_COMPANION,
            portionFactor = 1.5,
        )

        assertEquals(41.0, requireNotNull(record.carbsGrams), 1e-9)
        // Reported kcal = 41*4 + 12.5*4 + 3*9 = 241, never multiplied.
        assertEquals(241.0, requireNotNull(record.kcal), 1e-9)
        // Components still scale with the factor: carbs 30 * 1.5 = 45.
        assertEquals(45.0, record.totalMacros.carbsGrams, 1e-9)
    }

    @Test
    fun rejectsInvalidPortionFactor() {
        val component = MealComponent(
            name = "Toast",
            naturalUnit = NaturalUnit.SLICE,
            unitCount = 1.0,
            macrosPerUnit = Macronutrients(carbsGrams = 15.0, proteinGrams = 3.0, fatGrams = 1.0),
        )
        for (bad in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> {
                MealRecord(text = "toast", components = listOf(component), portionFactor = bad)
            }
        }
    }
}
