package com.ddiary.mealai

import com.ddiary.domain.meal.FoodDefaultItem
import com.ddiary.domain.meal.FoodDefaultsSource
import com.ddiary.domain.meal.NaturalUnit
import com.ddiary.domain.meal.PortionConversion
import com.ddiary.llm.LlmToolCall
import com.ddiary.llm.LlmToolDefinition
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MealToolRegistryTest {

    private val fixtureSource = object : FoodDefaultsSource {
        private val items = listOf(
            FoodDefaultItem(
                name = "Chicken egg (large)",
                naturalUnit = NaturalUnit.PIECE,
                unitGrams = 50.0,
                carbsPerUnitGrams = 0.36,
                proteinPerUnitGrams = 6.3,
                fatPerUnitGrams = 4.8,
                source = "USDA FoodData Central SR Legacy, FDC ID 171287",
            ),
            FoodDefaultItem(
                name = "Rye bread",
                naturalUnit = NaturalUnit.SLICE,
                unitGrams = 32.0,
                carbsPerUnitGrams = 15.5,
                proteinPerUnitGrams = 2.7,
                fatPerUnitGrams = 1.1,
                source = "USDA FoodData Central SR Legacy, FDC ID 172684",
            ),
        )

        override fun lookup(query: String): List<FoodDefaultItem> =
            items.filter { it.name.contains(query.trim(), ignoreCase = true) }

        override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? =
            items.firstOrNull { it.name.contains(food.trim(), ignoreCase = true) && it.naturalUnit == unit }
                ?.let {
                    PortionConversion(
                        food = it.name,
                        unit = it.naturalUnit,
                        gramsPerUnit = it.unitGrams,
                        source = it.source,
                    )
                }
    }

    @Test
    fun definitionsExposeOnlyReadOnlyAllowlistedTools() {
        val registry = MealToolRegistry.forFoodDefaults(fixtureSource)

        val names = registry.definitions.map { it.name }.toSet()

        assertEquals(setOf("lookup_food_defaults", "convert_portion"), names)
        assertTrue(registry.definitions.all { it.parametersJsonSchema.contains("\"additionalProperties\":false") })
    }

    @Test
    fun lookupFoodDefaultsQueriesPortAndIncludesSource() {
        val registry = MealToolRegistry.forFoodDefaults(fixtureSource)

        val result = registry.execute(
            LlmToolCall(
                id = "call_1",
                name = "lookup_food_defaults",
                argumentsJson = """{"query":"egg"}""",
            ),
        )

        assertFalse(result.isError)
        assertTrue(result.output.contains("Chicken egg", ignoreCase = true))
        assertTrue(result.output.contains("171287"))
    }

    @Test
    fun convertPortionUsesFoodDefaultsSourceOnly() {
        val registry = MealToolRegistry.forFoodDefaults(fixtureSource)

        val result = registry.execute(
            LlmToolCall(
                id = "call_2",
                name = "convert_portion",
                argumentsJson = """{"food":"bread","amount":2,"unit":"slice"}""",
            ),
        )

        assertFalse(result.isError)
        assertTrue(result.output.contains("64"))
        assertTrue(result.output.contains("172684"))
    }

    @Test
    fun convertPortionReturnsToolErrorForUnknownFoodOrUnit() {
        val registry = MealToolRegistry.forFoodDefaults(fixtureSource)

        val unknownPair = registry.execute(
            LlmToolCall(
                id = "call_2b",
                name = "convert_portion",
                argumentsJson = """{"food":"soup","amount":1,"unit":"bowl"}""",
            ),
        )
        val nonCanonicalUnit = registry.execute(
            LlmToolCall(
                id = "call_2c",
                name = "convert_portion",
                argumentsJson = """{"food":"egg","amount":1,"unit":"handful"}""",
            ),
        )

        assertTrue(unknownPair.isError, "Unknown food/unit must return a tool error, not a generic guess")
        assertTrue(nonCanonicalUnit.isError)
    }

    @Test
    fun unknownToolReturnsStructuredErrorWithoutCrashing() {
        val registry = MealToolRegistry.forFoodDefaults(fixtureSource)

        val result = registry.execute(
            LlmToolCall(
                id = "call_3",
                name = "read_glucose_history",
                argumentsJson = """{}""",
            ),
        )

        assertTrue(result.isError)
        assertTrue(result.output.contains("Unknown tool", ignoreCase = true))
        assertTrue(result.output.contains("read_glucose_history"))
    }

    @Test
    fun invalidArgumentsReturnStructuredValidationError() {
        val registry = MealToolRegistry.forFoodDefaults(fixtureSource)

        val malformedJson = registry.execute(
            LlmToolCall(id = "call_4", name = "lookup_food_defaults", argumentsJson = "{not-json"),
        )
        val blankQuery = registry.execute(
            LlmToolCall(id = "call_5", name = "lookup_food_defaults", argumentsJson = """{"query":"   "}"""),
        )
        val negativeAmount = registry.execute(
            LlmToolCall(
                id = "call_6",
                name = "convert_portion",
                argumentsJson = """{"food":"egg","amount":-2,"unit":"piece"}""",
            ),
        )
        val extraField = registry.execute(
            LlmToolCall(
                id = "call_7",
                name = "lookup_food_defaults",
                argumentsJson = """{"query":"egg","unexpected":"field"}""",
            ),
        )

        assertTrue(malformedJson.isError)
        assertTrue(blankQuery.isError)
        assertTrue(negativeAmount.isError)
        assertTrue(extraField.isError)
    }

    @Test
    fun toolOutputIsTruncatedToMaxOutputChars() {
        val longResult = "x".repeat(MealToolRegistry.MAX_OUTPUT_CHARS + 200)
        val registry = MealToolRegistry(
            tools = listOf(
                RegisteredTool(
                    definition = LlmToolDefinition(
                        name = "long_tool",
                        description = "Test tool returning long output",
                        parametersJsonSchema = """
                            {"type":"object","properties":{},"required":[],"additionalProperties":false}
                        """.trimIndent(),
                    ),
                    executor = { ToolExecutionResult(output = longResult, isError = false) },
                ),
            ),
        )

        val result = registry.execute(LlmToolCall(id = "call_8", name = "long_tool", argumentsJson = "{}"))

        assertFalse(result.isError)
        assertTrue(result.output.length <= MealToolRegistry.MAX_OUTPUT_CHARS)
        assertTrue(result.output.endsWith("...[truncated]"))
    }
}
