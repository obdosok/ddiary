package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RepeatMealUseCaseTest {
    private val clock = FakeClock(epochMs = 9_000_000L, offsetSeconds = 7_200)
    private val useCase = RepeatMealUseCase(clock)

    @Test
    fun manualMealKeepsTextAndDurationAndMultipliesAmountsByTheFactorWithoutPhoto() {
        val source = manual(photo = "photo.jpg")
        val before = source.copy()

        val draft = useCase.repeat(source)

        assertEquals(EventTime(9_000_000L, 7_200), draft.eventTime)
        assertEquals("Sandwiches", draft.text)
        assertEquals(MealDuration.ABOUT_30, draft.duration)
        val first = draft.components.first()
        assertEquals("Bread", first.name)
        assertEquals(NaturalUnit.PIECE, first.naturalUnit)
        assertEquals(3.0, first.unitCount)
        assertEquals(10.0, first.carbsGramsPerUnit)
        assertEquals(2.0, first.proteinGramsPerUnit)
        assertEquals(1.0, first.fatGramsPerUnit)
        assertEquals(50.0, first.gramsPerUnit)
        assertEquals(MealTexture.SOLID, first.texture)
        assertEquals(0.4, first.sugarsShare)
        assertEquals(MacroSource.LIBRARY, first.macroSource)
        assertEquals(listOf("Bread", "Cheese"), draft.components.map { it.name })
        assertEquals(before, source)
    }

    @Test
    fun theDraftAmountsCarryTheFactorAndKeepTheSourceTotals() {
        for (factor in listOf(2.0, 0.75)) {
            val source = manual().let { it.copy(meal = it.meal.copy(portionFactor = factor)) }

            val components = useCase.repeat(source).components
            val totals = source.meal.totalMacros

            assertEquals(listOf(2.0 * factor, 2.0 * factor), components.map { it.unitCount })
            assertEquals(totals.carbsGrams, components.sumOf { it.unitCount * it.carbsGramsPerUnit!! })
            assertEquals(totals.proteinGrams, components.sumOf { it.unitCount * it.proteinGramsPerUnit!! })
            assertEquals(totals.fatGrams, components.sumOf { it.unitCount * it.fatGramsPerUnit!! })
        }
    }

    @Test
    fun repeatingTwiceGivesIndependentDraftsAndLeavesTheSourceUnchanged() {
        val source = manual()

        val first = useCase.repeat(source)
        clock.epochMs = 9_500_000L
        val second = useCase.repeat(source)

        assertEquals(first.copy(eventTime = second.eventTime), second)
        assertEquals(9_500_000L, second.eventTime.utcEpochMs)
        assertEquals(manual(), source)
    }

    @Test
    fun importedMealWithAllThreeMacrosGivesOnePortionComponentFromReportedGrams() {
        val draft = useCase.repeat(imported(carbs = 45.0, protein = 12.0, fat = 8.0))

        assertEquals("Pasta", draft.text)
        assertNull(draft.duration)
        val portion = draft.components.single()
        assertEquals("Pasta", portion.name)
        assertEquals(NaturalUnit.PORTION, portion.naturalUnit)
        assertEquals(1.0, portion.unitCount)
        assertEquals(45.0, portion.carbsGramsPerUnit)
        assertEquals(12.0, portion.proteinGramsPerUnit)
        assertEquals(8.0, portion.fatGramsPerUnit)
        assertEquals(MacroSource.HISTORY, portion.macroSource)
        assertEquals(EventTime(9_000_000L, 7_200), draft.eventTime)
    }

    @Test
    fun importedMealWithCarbsOnlyLeavesProteinAndFatAbsentNotZero() {
        val portion = useCase.repeat(imported(carbs = 30.0)).components.single()

        assertEquals(30.0, portion.carbsGramsPerUnit)
        assertNull(portion.proteinGramsPerUnit)
        assertNull(portion.fatGramsPerUnit)
    }

    @Test
    fun importedMealReportingZeroCarbsKeepsTheZeroAsReported() {
        val portion = useCase.repeat(imported(carbs = 0.0, protein = 5.0)).components.single()

        assertEquals(0.0, portion.carbsGramsPerUnit)
        assertEquals(5.0, portion.proteinGramsPerUnit)
        assertNull(portion.fatGramsPerUnit)
    }

    @Test
    fun importedMealWithoutCarbsGivesTheTextOnlyEvenWithOtherReportedMacros() {
        val draft = useCase.repeat(imported(protein = 12.0, fat = 8.0))

        assertEquals("Pasta", draft.text)
        assertTrue(draft.components.isEmpty())
    }

    @Test
    fun importedMealWithBlankTextAndCarbsStillGivesThePortion() {
        val draft = useCase.repeat(imported(text = "", carbs = 20.0))

        assertEquals("", draft.text)
        assertEquals(20.0, draft.components.single().carbsGramsPerUnit)
        assertEquals("portion", draft.components.single().name)
    }

    @Test
    fun importedMealComponentIsNamedAfterTheTrimmedText() {
        val draft = useCase.repeat(imported(text = "  Pasta carbonara \n", carbs = 20.0))

        assertEquals("Pasta carbonara", draft.components.single().name)
    }

    @Test
    fun importedMealWithWhitespaceOnlyTextFallsBackToPortion() {
        val draft = useCase.repeat(imported(text = "   ", carbs = 20.0))

        assertEquals("portion", draft.components.single().name)
    }

    private fun manual(photo: String? = null): MealReading = MealReading(
        id = "m1",
        meal = MealRecord(
            text = "Sandwiches",
            components = listOf(component("Bread"), component("Cheese")),
            portionFactor = 1.5,
            duration = MealDuration.ABOUT_30,
        ),
        eventTime = EventTime(1_000L, 3_600),
        externalId = null,
        updatedAtMs = 1_000L,
        photoRefs = listOfNotNull(photo),
    )

    private fun imported(
        text: String = "Pasta",
        carbs: Double? = null,
        protein: Double? = null,
        fat: Double? = null,
    ): MealReading = MealReading(
        id = "i1",
        meal = MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = carbs,
            reportedProteinGrams = protein,
            reportedFatGrams = fat,
            source = SourceId.LOCAL_COMPANION,
        ),
        eventTime = EventTime(1_000L, 0),
        externalId = "ext",
        updatedAtMs = 1_000L,
    )

    private fun component(name: String) = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.PIECE,
        unitCount = 2.0,
        macrosPerUnit = Macronutrients(carbsGrams = 10.0, proteinGrams = 2.0, fatGrams = 1.0),
        gramsPerUnit = 50.0,
        texture = MealTexture.SOLID,
        macroSource = MacroSource.LIBRARY,
        sugarsShare = 0.4,
    )
}
