package com.ddiary.diary

import com.ddiary.domain.EventTime
import com.ddiary.domain.SourceId
import com.ddiary.domain.meal.FoodDefaultItem
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.domain.meal.MacroSource
import com.ddiary.domain.meal.Macronutrients
import com.ddiary.domain.meal.MealComponent
import com.ddiary.domain.meal.MealDuration
import com.ddiary.domain.meal.MealRecord
import com.ddiary.domain.meal.MealTexture
import com.ddiary.domain.meal.NaturalUnit
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class SuggestMealsUseCaseTest {
    private val meals = FakeMealRepository()
    private val food = FakeFoodDefaultsSource()
    private val ioDispatcher = UnconfinedTestDispatcher()
    private val useCase = SuggestMealsUseCase(meals, food, ioDispatcher) { "en" }

    @Test
    fun suggestsMealsAndComponentsForTrimmedMixedCaseCyrillicAndLatinQueries() = runTest {
        val borscht = mealReading(
            id = "borscht",
            text = "Борщ Домашний",
            components = listOf(component("Свёкла")),
            timestamp = 1_000,
        ).meal.copy(portionFactor = 1.5, duration = MealDuration.ABOUT_30)
        val oats = mealReading(
            id = "oats",
            text = "Oats Bowl",
            components = listOf(component("Oats"), component("Banana")),
            timestamp = 2_000,
        ).meal.copy(portionFactor = 2.0, duration = MealDuration.OVER_45)
        meals.emitMeals(
            listOf(
                reading("borscht", borscht, 1_000),
                reading("oats", oats, 2_000),
            ),
        )

        val cyrillic = useCase.suggest("  БОРЩ  ")

        assertEquals(listOf(borscht), cyrillic.meals)
        assertEquals(listOf(component("Свёкла")), cyrillic.meals.single().components)
        assertEquals(1.5, cyrillic.meals.single().portionFactor)
        assertEquals(MealDuration.ABOUT_30, cyrillic.meals.single().duration)
        assertEquals("борщ" to 15, meals.searchMealCalls.first())

        val latin = useCase.suggest(" OaTs ")

        assertEquals("oats" to 15, meals.searchMealCalls.last())
        assertEquals("oats" to 3, meals.searchComponentCalls.last())
        assertEquals(listOf(oats), latin.meals)
        assertEquals(2.0, latin.meals.single().portionFactor)
        assertEquals(MealDuration.OVER_45, latin.meals.single().duration)
        assertEquals(listOf("Oats"), latin.components.map { it.name })
        assertEquals(MacroSource.HISTORY, latin.components.single().macroSource)

        val componentCyrillic = useCase.suggest("СВЁКЛА")

        assertEquals(listOf("Свёкла"), componentCyrillic.components.map { it.name })
        assertEquals(MacroSource.HISTORY, componentCyrillic.components.single().macroSource)
        assertTrue(componentCyrillic.meals.any { it.text == "Борщ Домашний" })
    }

    @Test
    fun suggestionNeedsTwoTrimmedCharactersAndLowercasesInKotlin() = runTest {
        meals.emitMeals(listOf(mealReading("borscht", "Борщ", listOf(component("Свёкла")), 1_000)))

        assertTrue(useCase.suggest("").meals.isEmpty())
        assertTrue(useCase.suggest("   ").meals.isEmpty())
        assertTrue(useCase.suggest(" б ").meals.isEmpty())
        assertTrue(useCase.suggest("o").meals.isEmpty())
        assertTrue(meals.searchMealCalls.isEmpty())
        assertTrue(meals.searchComponentCalls.isEmpty())
        assertTrue(food.queries.isEmpty())

        val twoChars = useCase.suggest("  БО ")

        assertEquals(listOf("Борщ"), twoChars.meals.map { it.text })
        assertEquals("бо" to 15, meals.searchMealCalls.single())
        assertEquals(listOf("бо"), food.queries)
    }

    @Test
    fun capsSuggestionsAtThreeMealsAndThreeComponentsAndComponentSearchAtFive() = runTest {
        val entries = (1..5).map { index ->
            mealReading(
                id = "meal-$index",
                text = "Oats $index",
                components = listOf(component("Oats $index")),
                timestamp = index * 1_000L,
            )
        }
        meals.emitMeals(entries)
        food.items = listOf(foodItem("Oats Library"))

        val suggested = useCase.suggest("OATS")

        assertEquals(listOf("Oats 5", "Oats 4", "Oats 3"), suggested.meals.map { it.text })
        assertEquals(listOf("Oats 5", "Oats 4", "Oats 3"), suggested.components.map { it.name })
        assertEquals("oats" to 15, meals.searchMealCalls.single())
        assertEquals(listOf("oats" to 3), meals.searchComponentCalls)
        assertTrue(food.queries.isEmpty())

        val searched = useCase.searchComponents(" OATS ")

        assertEquals(listOf("Oats 5", "Oats 4", "Oats 3", "Oats 2", "Oats 1"), searched.map { it.name })
        assertEquals("oats" to 5, meals.searchComponentCalls.last())
        assertTrue(food.queries.isEmpty())
        assertTrue(searched.all { it.macroSource == MacroSource.HISTORY })
    }

    @Test
    fun deduplicatesMealsByTextComponentsByNameAndLibraryByPastName() = runTest {
        meals.emitMeals(
            listOf(
                mealReading(
                    id = "new",
                    text = "Oats",
                    components = listOf(component("Oats", unitCount = 3.0)),
                    timestamp = 2_000,
                ),
                mealReading(
                    id = "old",
                    text = "oats",
                    components = listOf(component("Oats", unitCount = 1.0)),
                    timestamp = 1_000,
                ),
            ),
        )
        food.items = listOf(foodItem("Oats"), foodItem("Oat milk"), foodItem("Oat bran"))

        val duplicateComponents = object : MealRepository by meals {
            override suspend fun searchComponents(query: String, limit: Int): List<MealComponent> =
                listOf(component("Oats", unitCount = 2.0), component("oats", unitCount = 9.0), component("Oat bran"))
        }
        val dedupingUseCase = SuggestMealsUseCase(duplicateComponents, food, ioDispatcher) { "en" }

        val result = dedupingUseCase.suggest("OA")

        assertEquals(listOf("Oats"), result.meals.map { it.text })
        assertEquals(3.0, result.meals.single().components.single().unitCount)
        assertEquals(listOf("Oats", "Oat bran", "Oat milk"), result.components.map { it.name })
        assertEquals(2.0, result.components.first().unitCount)
        assertEquals(
            listOf(MacroSource.HISTORY, MacroSource.HISTORY, MacroSource.LIBRARY),
            result.components.map { it.macroSource },
        )
        assertEquals(listOf("oa"), food.queries)
    }

    @Test
    fun librarySuggestionsCarryLibrarySourceTextureAndUnitBasis() = runTest {
        val banana = foodItem(
            name = "Banana, raw (medium)",
            nameRu = "Банан",
            texture = MealTexture.SOFT,
        ).copy(
            naturalUnit = NaturalUnit.PIECE,
            unitGrams = 118.0,
            carbsPerUnitGrams = 26.9,
            proteinPerUnitGrams = 1.3,
            fatPerUnitGrams = 0.4,
        )
        val rice = foodItem(
            name = "Rice, white, long-grain, regular, cooked",
            nameRu = "Рис",
        ).copy(
            naturalUnit = NaturalUnit.G,
            unitGrams = 1.0,
            carbsPerUnitGrams = 0.2817,
            proteinPerUnitGrams = 0.0269,
            fatPerUnitGrams = 0.0028,
        )
        food.items = listOf(banana, rice)

        val piece = useCase.suggest("BA").components.single()

        assertEquals("Banana, raw (medium)", piece.name)
        assertEquals(NaturalUnit.PIECE, piece.naturalUnit)
        assertEquals(1.0, piece.unitCount)
        assertEquals(118.0, piece.gramsPerUnit)
        assertEquals(Macronutrients(26.9, 1.3, 0.4), piece.macrosPerUnit)
        assertEquals(MealTexture.SOFT, piece.texture)
        assertEquals(MacroSource.LIBRARY, piece.macroSource)

        val grams = useCase.suggest("RI").components.single()

        assertEquals("Rice, white, long-grain, regular, cooked", grams.name)
        assertEquals(NaturalUnit.G, grams.naturalUnit)
        assertEquals(100.0, grams.unitCount)
        assertEquals(1.0, grams.gramsPerUnit)
        assertEquals(Macronutrients(0.2817, 0.0269, 0.0028), grams.macrosPerUnit)
        assertEquals(MacroSource.LIBRARY, grams.macroSource)

        val searched = useCase.searchComponents(" BA ").single()

        assertEquals("Banana, raw (medium)", searched.name)
        assertEquals(MacroSource.LIBRARY, searched.macroSource)
    }

    @Test
    fun componentSearchReturnsNewestComponentsForEmptyQueryAndKeepsNewestUsePerName() = runTest {
        val entries = (1..6).map { index ->
            mealReading(
                id = "meal-$index",
                text = "Meal $index",
                components = listOf(component("Item $index", unitCount = index.toDouble())),
                timestamp = index * 1_000L,
            )
        }
        meals.emitMeals(entries)

        val emptyQuery = useCase.searchComponents("   ")

        assertEquals(
            listOf("Item 6", "Item 5", "Item 4", "Item 3", "Item 2"),
            emptyQuery.map { it.name },
        )
        assertEquals("" to 5, meals.searchComponentCalls.single())
        assertTrue(food.queries.isEmpty())

        val queried = useCase.searchComponents(" ITEM ")

        assertEquals(emptyQuery.map { it.name }, queried.map { it.name })
        assertEquals(listOf("item" to 5), meals.searchComponentCalls.takeLast(1))

        meals.emitMeals(
            entries + mealReading(
                id = "newest",
                text = "Meal newest",
                components = listOf(
                    component(
                        "Item 1",
                        unitCount = 9.0,
                        texture = MealTexture.LIQUID,
                        macroSource = MacroSource.MANUAL,
                    ),
                ),
                timestamp = 7_000,
            ),
        )

        val newestUse = useCase.searchComponents("item 1").single()

        assertEquals(9.0, newestUse.unitCount)
        assertEquals(MealTexture.LIQUID, newestUse.texture)
        assertEquals(MacroSource.HISTORY, newestUse.macroSource)
    }

    @Test
    fun importedMealsWithoutComponentsAreNeverSuggested() = runTest {
        meals.importBatch(
            listOf(
                MealImportWrite.Active(
                    importedReading(
                        id = "imported",
                        text = "Oats imported",
                        timestamp = 5_000,
                    ),
                ),
            ),
        )
        meals.insertManual(
            mealReading(
                id = "manual",
                text = "Oats manual",
                components = listOf(component("Oats")),
                timestamp = 4_000,
            ),
        )

        val suggested = useCase.suggest("oats")

        assertEquals(listOf("Oats manual"), suggested.meals.map { it.text })
        assertEquals(listOf("Oats"), suggested.components.map { it.name })
        assertEquals(listOf("Oats"), useCase.searchComponents("oats").map { it.name })
    }

    @Test
    fun duplicateNewestTextsDoNotStarveOlderDistinctMealSuggestions() = runTest {
        meals.emitMeals(
            listOf(
                mealReading("newest", "Oats", listOf(component("Oats")), 5_000),
                mealReading("duplicate", "oats", listOf(component("Oats")), 4_000),
                mealReading("third", "Oats hot", listOf(component("Oats hot")), 3_000),
                mealReading("older", "Oats cold", listOf(component("Oats cold")), 2_000),
            ),
        )

        val result = useCase.suggest("oats")

        assertEquals(listOf("Oats", "Oats hot", "Oats cold"), result.meals.map { it.text })
        assertEquals("oats" to 15, meals.searchMealCalls.single())
    }

    @Test
    fun libraryLookupRunsOnTheInjectedDispatcher() = runTest {
        val dispatcher = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val libraryFood = FakeFoodDefaultsSource().apply { items = listOf(foodItem("Oats")) }
        val dispatchedUseCase = SuggestMealsUseCase(FakeMealRepository(), libraryFood, dispatcher) { "en" }

        val result = dispatchedUseCase.suggest("oa")

        assertEquals(listOf("Oats"), result.components.map { it.name })
        assertTrue(dispatcher.dispatchCount > 0, "library lookup must run on the injected dispatcher")
    }

    @Test
    fun libraryPickIsNamedInTheAppLanguage() = runTest {
        food.items = listOf(
            foodItem("Bread, rye (regular slice)", nameRu = "Хлеб ржаной"),
            foodItem("Bread, plain", nameRu = " "),
        )
        val russian = SuggestMealsUseCase(meals, food, ioDispatcher) { "ru" }
        val english = SuggestMealsUseCase(meals, food, ioDispatcher) { "en" }

        assertEquals(
            listOf("Хлеб ржаной", "Bread, plain"),
            russian.searchComponents("bread").map { it.name },
        )
        assertEquals(
            listOf("Bread, rye (regular slice)", "Bread, plain"),
            english.searchComponents("bread").map { it.name },
        )
    }

    private fun component(
        name: String,
        unitCount: Double = 2.0,
        texture: MealTexture? = MealTexture.SOLID,
        macroSource: MacroSource? = MacroSource.MANUAL,
    ): MealComponent = MealComponent(
        name = name,
        naturalUnit = NaturalUnit.PIECE,
        unitCount = unitCount,
        macrosPerUnit = Macronutrients(carbsGrams = 10.0, proteinGrams = 2.0, fatGrams = 1.0),
        gramsPerUnit = 50.0,
        texture = texture,
        macroSource = macroSource,
    )

    private fun mealReading(
        id: String,
        text: String,
        components: List<MealComponent>,
        timestamp: Long,
    ): MealReading = MealReading(
        id = id,
        meal = MealRecord(
            text = text,
            components = components,
            source = SourceId.MANUAL,
        ),
        eventTime = EventTime(utcEpochMs = timestamp, utcOffsetSeconds = 0),
        externalId = null,
        updatedAtMs = timestamp,
    )

    private fun reading(id: String, meal: MealRecord, timestamp: Long): MealReading = MealReading(
        id = id,
        meal = meal,
        eventTime = EventTime(utcEpochMs = timestamp, utcOffsetSeconds = 0),
        externalId = null,
        updatedAtMs = timestamp,
    )

    private fun importedReading(id: String, text: String, timestamp: Long): MealReading = MealReading(
        id = id,
        meal = MealRecord(text = text, components = emptyList(), source = SourceId.LOCAL_COMPANION),
        eventTime = EventTime(utcEpochMs = timestamp, utcOffsetSeconds = 0),
        externalId = "ext-$id",
        updatedAtMs = timestamp,
        sourceRevision = 1,
    )

    private fun foodItem(
        name: String,
        nameRu: String? = null,
        texture: MealTexture? = null,
    ): FoodDefaultItem = FoodDefaultItem(
        name = name,
        naturalUnit = NaturalUnit.PIECE,
        unitGrams = 100.0,
        carbsPerUnitGrams = 20.0,
        proteinPerUnitGrams = 5.0,
        fatPerUnitGrams = 2.0,
        source = "test source",
        texture = texture,
        nameRu = nameRu,
    )

    private class FakeFoodDefaultsSource : FoodDefaultsSource {
        var items: List<FoodDefaultItem> = emptyList()
        val queries = mutableListOf<String>()

        override fun lookup(query: String): List<FoodDefaultItem> {
            queries += query
            val normalized = query.trim().lowercase()
            if (normalized.isEmpty()) return emptyList()
            return items.filter { item ->
                item.name.lowercase().contains(normalized) ||
                    item.nameRu?.lowercase()?.contains(normalized) == true
            }
        }

        override fun findPortionConversion(
            food: String,
            unit: NaturalUnit,
        ): com.ddiary.domain.meal.PortionConversion? = null
    }

    private class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
        var dispatchCount = 0

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatchCount++
            delegate.dispatch(context, block)
        }
    }
}
