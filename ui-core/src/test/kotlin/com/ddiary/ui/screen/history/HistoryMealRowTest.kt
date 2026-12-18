package com.ddiary.ui.screen.history

import com.ddiary.diary.HistoryRecord
import com.ddiary.diary.MealReading
import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HistoryMealRowTest {
    @Test
    fun manualMealShowsTextFactorAndKcalAndIsEditable() {
        val row = mapMealRow(manual(text = "Porridge", factor = 1.5), historyDisplay())

        assertEquals("33 g carbs", row.title)
        assertEquals("Porridge ×1.5 · 132 kcal", row.subtitle)
        assertTrue(row.editable)
    }

    @Test
    fun factorOneIsHiddenAndBlankTextFallsBackToComponentNames() {
        val row = mapMealRow(manual(text = " ", factor = 1.0, names = listOf("Oats", "Milk")), historyDisplay())

        assertEquals("22 g carbs", row.title)
        assertEquals("Oats, Milk · 88 kcal", row.subtitle)
    }

    @Test
    fun theFactorUsesTheLocaleDecimalSeparator() {
        val row = mapMealRow(manual(text = "Каша", factor = 1.5), historyDisplay(Locale.forLanguageTag("ru")))

        assertEquals("Каша ×1,5 · 132 kcal", row.subtitle)
    }

    @Test
    fun kcalIsRoundedForDisplayOnly() {
        val row = mapMealRow(manual(text = "Toast", carbsPerUnit = 10.3, factor = 1.0), historyDisplay())

        assertEquals("Toast · 41 kcal", row.subtitle)
    }

    @Test
    fun importedMealWithoutKcalOrCarbsShowsNoKcalAndNeverZero() {
        val row = mapMealRow(imported(carbs = null), historyDisplay())

        assertEquals("Carbs not set", row.title)
        assertEquals("beet soup · Companion", row.subtitle)
        assertTrue(row.editable)
    }

    @Test
    fun manualTitleOnlyMealShowsCarbsNotSetAndNeverZero() {
        val row = mapMealRow(reading(MealRecord(text = "beet soup", components = emptyList())), historyDisplay())

        assertEquals("Carbs not set", row.title)
        assertEquals("beet soup", row.subtitle)
        assertTrue(row.editable)
    }

    @Test
    fun importedMealWithAllReportedMacrosShowsKcalThenTheSource() {
        val row = mapMealRow(imported(carbs = 41.0, protein = 10.0, fat = 5.0), historyDisplay())

        assertEquals("41 g carbs", row.title)
        assertEquals("beet soup · 249 kcal · Companion", row.subtitle)
    }

    @Test
    fun importedMealWithBlankTextShowsOnlyTheSource() {
        val row = mapMealRow(imported(text = "", carbs = 41.0), historyDisplay())

        assertEquals("Companion", row.subtitle)
    }

    private fun manual(
        text: String,
        factor: Double,
        names: List<String> = listOf("Oats"),
        carbsPerUnit: Double = 22.0,
    ): HistoryRecord.Meal {
        val components = names.mapIndexed { index, name ->
            MealComponent(
                name = name,
                naturalUnit = NaturalUnit.SLICE,
                unitCount = 1.0,
                macrosPerUnit = Macronutrients(
                    carbsGrams = if (index == 0) carbsPerUnit else 0.0,
                    proteinGrams = 0.0,
                    fatGrams = 0.0,
                ),
                gramsPerUnit = null,
                texture = MealTexture.SOFT,
                isDish = true,
                macroSource = MacroSource.MANUAL,
            )
        }
        return reading(MealRecord(text = text, components = components, portionFactor = factor))
    }

    private fun imported(
        text: String = "beet soup",
        carbs: Double?,
        protein: Double? = null,
        fat: Double? = null,
    ) = reading(
        MealRecord(
            text = text,
            components = emptyList(),
            reportedCarbsGrams = carbs,
            reportedProteinGrams = protein,
            reportedFatGrams = fat,
            source = SourceId.LOCAL_COMPANION,
        ),
    )

    private fun reading(meal: MealRecord) = HistoryRecord.Meal(
        MealReading(
            id = "meal",
            meal = meal,
            eventTime = EventTime(historyEpochMs(2026, 12, 14, 12, 30), 0),
            externalId = null,
            updatedAtMs = 1L,
        ),
    )
}
