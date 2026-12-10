package com.ddiary.mealai

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class FoodDefaultItem(
    val name: String,
    val naturalUnit: NaturalUnit,
    val unitGrams: Double,
    val carbsPerUnitGrams: Double,
    val proteinPerUnitGrams: Double,
    val fatPerUnitGrams: Double,
    val source: String,
)

data class PortionConversion(
    val food: String,
    val unit: NaturalUnit,
    val gramsPerUnit: Double,
    val source: String,
)

/**
 * Read-only port supplying sourced food defaults and portion conversions (see docs/specs/0002-meal-ai.md).
 * Exposes zero diary, glucose, or PII data; no hardcoded food tables live in Kotlin main code.
 */
interface FoodDefaultsSource {
    fun lookup(query: String): List<FoodDefaultItem>
    fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion?
}

object EmptyFoodDefaultsSource : FoodDefaultsSource {
    override fun lookup(query: String): List<FoodDefaultItem> = emptyList()
    override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? = null
}

data class ToolExecutionResult(
    val output: String,
    val isError: Boolean,
)

class RegisteredTool(
    val definition: LlmToolDefinition,
    val executor: (argumentsJson: String) -> ToolExecutionResult,
)

/**
 * Allowlist-only, read-only tool registry for `MealVisionAnalyzer` (see docs/specs/0002-meal-ai.md).
 * Exposes zero diary, glucose, or PII data and validates all tool arguments locally before execution.
 */
class MealToolRegistry(
    tools: List<RegisteredTool>,
    private val maxOutputChars: Int = MAX_OUTPUT_CHARS,
) {
    init {
        require(maxOutputChars > TRUNCATION_SUFFIX.length) {
            "maxOutputChars must exceed truncation suffix length"
        }
    }

    private val toolsByName: Map<String, RegisteredTool> = tools.associateBy { it.definition.name }

    val definitions: List<LlmToolDefinition> = tools.map { it.definition }

    fun execute(call: LlmToolCall): ToolExecutionResult {
        val tool = toolsByName[call.name]
        return if (tool == null) {
            ToolExecutionResult(
                output = errorJson("Unknown tool '${call.name}'. Allowed tools: ${toolsByName.keys.joinToString()}"),
                isError = true,
            )
        } else {
            val raw = tool.executor(call.argumentsJson)
            raw.copy(output = truncate(raw.output))
        }
    }

    private fun truncate(text: String): String =
        if (text.length <= maxOutputChars) {
            text
        } else {
            text.take(maxOutputChars - TRUNCATION_SUFFIX.length) + TRUNCATION_SUFFIX
        }

    companion object {
        const val MAX_OUTPUT_CHARS: Int = 1024
        private const val TRUNCATION_SUFFIX: String = "...[truncated]"
        private const val MAX_QUERY_LENGTH: Int = 120
        private const val MAX_PORTION_AMOUNT: Double = 10_000.0

        private val strictJson = Json {
            ignoreUnknownKeys = false
            isLenient = false
        }

        private val LOOKUP_SCHEMA: String = """
            {"type":"object","properties":{"query":{"type":"string"}},
            "required":["query"],"additionalProperties":false}
        """.trimIndent().replace("\n", "")

        private val CONVERT_SCHEMA: String = """
            {"type":"object","properties":{"food":{"type":"string"},
            "amount":{"type":"number"},"unit":{"type":"string",
            "enum":["g","ml","tsp","tbsp","cup","piece","slice","bowl"]}},
            "required":["food","amount","unit"],"additionalProperties":false}
        """.trimIndent().replace("\n", "")

        fun forFoodDefaults(source: FoodDefaultsSource): MealToolRegistry = MealToolRegistry(
            tools = listOf(
                RegisteredTool(
                    definition = LlmToolDefinition(
                        name = "lookup_food_defaults",
                        description = "Look up sourced reference nutrition macros per canonical unit.",
                        parametersJsonSchema = LOOKUP_SCHEMA,
                    ),
                    executor = { argsJson -> executeLookupFoodDefaults(source, argsJson) },
                ),
                RegisteredTool(
                    definition = LlmToolDefinition(
                        name = "convert_portion",
                        description = "Convert a food portion in canonical units to grams using sourced data.",
                        parametersJsonSchema = CONVERT_SCHEMA,
                    ),
                    executor = { argsJson -> executeConvertPortion(source, argsJson) },
                ),
            ),
        )

        private fun executeLookupFoodDefaults(
            source: FoodDefaultsSource,
            argumentsJson: String,
        ): ToolExecutionResult {
            val args = parseArgs<LookupFoodArgs>(argumentsJson)
            val normalizedQuery = args?.query?.trim().orEmpty()
            return when {
                args == null -> ToolExecutionResult(
                    output = errorJson("Invalid arguments for lookup_food_defaults; expected non-empty query"),
                    isError = true,
                )
                normalizedQuery.isEmpty() || normalizedQuery.length > MAX_QUERY_LENGTH -> ToolExecutionResult(
                    output = errorJson("query must be non-blank and at most $MAX_QUERY_LENGTH characters"),
                    isError = true,
                )
                else -> buildLookupResponse(normalizedQuery, source.lookup(normalizedQuery))
            }
        }

        private fun buildLookupResponse(
            displayQuery: String,
            matches: List<FoodDefaultItem>,
        ): ToolExecutionResult {
            val payload = buildJsonObject {
                put("query", displayQuery)
                put(
                    "matches",
                    buildJsonArray {
                        for (item in matches) {
                            add(
                                buildJsonObject {
                                    put("name", item.name)
                                    put("natural_unit", item.naturalUnit.code)
                                    put("unit_grams", item.unitGrams)
                                    put("carbs_per_unit_g", item.carbsPerUnitGrams)
                                    put("protein_per_unit_g", item.proteinPerUnitGrams)
                                    put("fat_per_unit_g", item.fatPerUnitGrams)
                                    put("source", item.source)
                                },
                            )
                        }
                    },
                )
            }
            return ToolExecutionResult(output = payload.toString(), isError = false)
        }

        private fun executeConvertPortion(
            source: FoodDefaultsSource,
            argumentsJson: String,
        ): ToolExecutionResult {
            val args = parseArgs<ConvertPortionArgs>(argumentsJson)
            val unit = args?.let { NaturalUnit.fromCode(it.unit) }
            return when {
                args == null -> ToolExecutionResult(
                    output = errorJson("Invalid arguments for convert_portion; expected food, amount > 0, unit"),
                    isError = true,
                )
                !isValidPortionArgs(args) || unit == null -> ToolExecutionResult(
                    output = errorJson("food must be non-blank, amount in (0, $MAX_PORTION_AMOUNT], unit canonical"),
                    isError = true,
                )
                else -> buildConversionResponse(source, args.food.trim(), args.amount, unit)
            }
        }

        private fun isValidPortionArgs(args: ConvertPortionArgs): Boolean =
            args.food.isNotBlank() &&
                args.amount.isFinite() &&
                args.amount > 0.0 &&
                args.amount <= MAX_PORTION_AMOUNT

        private fun buildConversionResponse(
            source: FoodDefaultsSource,
            food: String,
            amount: Double,
            unit: NaturalUnit,
        ): ToolExecutionResult {
            val conversion = source.findPortionConversion(food, unit)
            return if (conversion == null) {
                ToolExecutionResult(
                    output = errorJson("No sourced conversion for food='$food', unit='${unit.code}'"),
                    isError = true,
                )
            } else {
                val payload = buildJsonObject {
                    put("food", conversion.food)
                    put("amount", amount)
                    put("unit", conversion.unit.code)
                    put("grams", amount * conversion.gramsPerUnit)
                    put("source", conversion.source)
                }
                ToolExecutionResult(output = payload.toString(), isError = false)
            }
        }

        private inline fun <reified T> parseArgs(rawJson: String): T? =
            try {
                strictJson.decodeFromString<T>(rawJson)
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }

        private fun errorJson(message: String): String =
            buildJsonObject { put("error", message) }.toString()
    }

    @Serializable
    private data class LookupFoodArgs(
        val query: String,
    )

    @Serializable
    private data class ConvertPortionArgs(
        val food: String,
        val amount: Double,
        val unit: String,
    )
}
