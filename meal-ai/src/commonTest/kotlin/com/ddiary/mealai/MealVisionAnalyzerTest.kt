package com.ddiary.mealai

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class MealVisionAnalyzerTest {

    private val fixtureFoodSource = object : FoodDefaultsSource {
        override fun lookup(query: String): List<FoodDefaultItem> = listOf(
            FoodDefaultItem(
                name = "Chicken egg (large)",
                naturalUnit = NaturalUnit.PIECE,
                unitGrams = 50.0,
                carbsPerUnitGrams = 0.36,
                proteinPerUnitGrams = 6.3,
                fatPerUnitGrams = 4.8,
                source = "USDA FoodData Central SR Legacy, FDC ID 171287",
            ),
        )

        override fun findPortionConversion(food: String, unit: NaturalUnit): PortionConversion? = null
    }

    @Test
    fun analyzesSingleMixedDishAndComputesDeterministicKcal() = runTest {
        val fake = FakeLlmClient {
            LlmResponse(
                rawOutput = """
                    {
                      "dish_name": "Borscht with sour cream",
                      "components": [
                        {
                          "name": "Borscht with sour cream",
                          "natural_unit": "bowl",
                          "unit_count": 1.0,
                          "carbs_per_unit_g": 26.0,
                          "protein_per_unit_g": 11.0,
                          "fat_per_unit_g": 13.0,
                          "total_grams": 370.0
                        }
                      ],
                      "confidence": "medium",
                      "notes": "Assumed 350 g borscht and 20 g sour cream."
                    }
                """.trimIndent(),
                finishReason = LlmFinishReason.STOP,
                usage = LlmUsage(inputTokens = 210, outputTokens = 85),
                model = "test-model",
                latencyMs = 42L,
            )
        }
        val analyzer = MealVisionAnalyzer(client = fake)

        val result = analyzer.analyze(MealAnalysisInput(text = "Bowl of borscht with sour cream", languageTag = "en"))

        val success = assertIs<MealAnalysisResult.Success>(result)
        assertEquals("Borscht with sour cream", success.draft.dishName)
        assertEquals(1, success.draft.components.size)
        assertEquals(NaturalUnit.BOWL, success.draft.components[0].naturalUnit)
        assertEquals(26.0, success.draft.totalMacros.carbsGrams)
        assertEquals(11.0, success.draft.totalMacros.proteinGrams)
        assertEquals(13.0, success.draft.totalMacros.fatGrams)
        // 26*4 + 11*4 + 13*9 = 104 + 44 + 117 = 265.0
        assertEquals(265.0, success.draft.totalMacros.kcal)
        assertEquals(MealConfidence.MEDIUM, success.draft.confidence)
        assertEquals("test-model", success.metadata.model)
        assertEquals(42L, success.metadata.latencyMs)
        assertEquals(210, success.metadata.inputTokens)
        assertEquals(85, success.metadata.outputTokens)
    }

    @Test
    fun analyzesMultiComponentMealWithCanonicalUnitsAndDeterministicTotals() = runTest {
        val fake = FakeLlmClient {
            LlmResponse(
                rawOutput = """
                    {
                      "dish_name": "Breakfast",
                      "components": [
                        {
                          "name": "Fried egg",
                          "natural_unit": "piece",
                          "unit_count": 2.0,
                          "carbs_per_unit_g": 0.6,
                          "protein_per_unit_g": 6.3,
                          "fat_per_unit_g": 7.0,
                          "total_grams": 100.0
                        },
                        {
                          "name": "Rye bread",
                          "natural_unit": "slice",
                          "unit_count": 2.0,
                          "carbs_per_unit_g": 14.5,
                          "protein_per_unit_g": 2.5,
                          "fat_per_unit_g": 1.0,
                          "total_grams": null
                        }
                      ],
                      "confidence": "high",
                      "notes": "Standard large eggs and 32 g bread slices."
                    }
                """.trimIndent(),
                finishReason = LlmFinishReason.STOP,
            )
        }
        val analyzer = MealVisionAnalyzer(client = fake)

        val result = analyzer.analyze(MealAnalysisInput(text = "2 fried eggs and 2 slices of rye bread"))

        val success = assertIs<MealAnalysisResult.Success>(result)
        assertEquals(2, success.draft.components.size)
        assertEquals(NaturalUnit.PIECE, success.draft.components[0].naturalUnit)
        assertEquals(NaturalUnit.SLICE, success.draft.components[1].naturalUnit)
        assertEquals(30.2, success.draft.totalMacros.carbsGrams, 1e-6)
        assertEquals(17.6, success.draft.totalMacros.proteinGrams, 1e-6)
        assertEquals(16.0, success.draft.totalMacros.fatGrams, 1e-6)
        assertEquals(335.2, success.draft.totalMacros.kcal, 1e-6)
    }

    @Test
    fun rejectsPerGramMacrosExceedingOneGramWithOrWithoutTotalGramsAndRetries() = runTest {
        val overOneNullGrams = """
            {
              "dish_name": "Oil",
              "components": [
                {
                  "name": "Oil",
                  "natural_unit": "g",
                  "unit_count": 10.0,
                  "carbs_per_unit_g": 0.2,
                  "protein_per_unit_g": 0.1,
                  "fat_per_unit_g": 0.8,
                  "total_grams": null
                }
              ],
              "confidence": "medium",
              "notes": "Assumed 10 g oil."
            }
        """.trimIndent()
        val overOneWithGrams = overOneNullGrams.replace("\"total_grams\": null", "\"total_grams\": 50.0")
        val exactOneGram = overOneNullGrams
            .replace("\"carbs_per_unit_g\": 0.2,", "\"carbs_per_unit_g\": 0.0,")
            .replace("\"protein_per_unit_g\": 0.1,", "\"protein_per_unit_g\": 0.0,")
            .replace("\"fat_per_unit_g\": 0.8,", "\"fat_per_unit_g\": 1.0,")
        val denseLiquidMl = overOneNullGrams
            .replace("\"natural_unit\": \"g\",", "\"natural_unit\": \"ml\",")
            .replace("\"carbs_per_unit_g\": 0.2,", "\"carbs_per_unit_g\": 1.2,")
            .replace("\"protein_per_unit_g\": 0.1,", "\"protein_per_unit_g\": 0.0,")
            .replace("\"fat_per_unit_g\": 0.8,", "\"fat_per_unit_g\": 0.0,")

        val nullGramsFake = FakeLlmClient { LlmResponse(rawOutput = overOneNullGrams) }
        val withGramsFake = FakeLlmClient { LlmResponse(rawOutput = overOneWithGrams) }
        val exactFake = FakeLlmClient { LlmResponse(rawOutput = exactOneGram) }
        val mlFake = FakeLlmClient { LlmResponse(rawOutput = denseLiquidMl) }

        val nullResult = MealVisionAnalyzer(client = nullGramsFake).analyze(MealAnalysisInput(text = "10 g oil"))
        val withResult = MealVisionAnalyzer(client = withGramsFake).analyze(MealAnalysisInput(text = "10 g oil"))
        val exactResult = MealVisionAnalyzer(client = exactFake).analyze(MealAnalysisInput(text = "10 g oil"))
        val mlResult = MealVisionAnalyzer(client = mlFake).analyze(MealAnalysisInput(text = "10 ml honey"))

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(nullResult).error)
        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(withResult).error)
        assertEquals(3, nullGramsFake.requests.size)
        assertEquals(3, withGramsFake.requests.size)
        assertIs<MealAnalysisResult.Success>(exactResult)
        assertIs<MealAnalysisResult.Success>(mlResult)
        val systemPrompt = (exactFake.requests[0].messages.first() as LlmMessage.System).content
        assertTrue(systemPrompt.contains("1.0"))
    }

    @Test
    fun rejectsComponentWhenMacrosExceedTotalGrams() = runTest {
        val invalidMacros = """
            {
              "dish_name": "Impossible snack",
              "components": [
                {
                  "name": "Bar",
                  "natural_unit": "piece",
                  "unit_count": 1.0,
                  "carbs_per_unit_g": 40.0,
                  "protein_per_unit_g": 20.0,
                  "fat_per_unit_g": 15.0,
                  "total_grams": 50.0
                }
              ],
              "confidence": "low",
              "notes": "Macros sum to 75 g in a 50 g bar."
            }
        """.trimIndent()
        val fake = FakeLlmClient { LlmResponse(rawOutput = invalidMacros, finishReason = LlmFinishReason.STOP) }
        val analyzer = MealVisionAnalyzer(client = fake)

        val result = analyzer.analyze(MealAnalysisInput(text = "50 g bar"))

        val failure = assertIs<MealAnalysisResult.Failure>(result)
        assertIs<MealAiError.ContractViolation>(failure.error)
        assertEquals(3, fake.requests.size)
    }

    @Test
    fun rejectsNonCanonicalNaturalUnitAndNotesExceeding200Chars() = runTest {
        val badUnit = """
            {
              "dish_name": "Egg",
              "components": [
                {
                  "name": "Egg",
                  "natural_unit": "egg",
                  "unit_count": 1.0,
                  "carbs_per_unit_g": 0.4,
                  "protein_per_unit_g": 6.3,
                  "fat_per_unit_g": 4.8,
                  "total_grams": 50.0
                }
              ],
              "confidence": "high",
              "notes": "Standard egg."
            }
        """.trimIndent()
        val longNotes = """
            {
              "dish_name": "Egg",
              "components": [
                {
                  "name": "Egg",
                  "natural_unit": "piece",
                  "unit_count": 1.0,
                  "carbs_per_unit_g": 0.4,
                  "protein_per_unit_g": 6.3,
                  "fat_per_unit_g": 4.8,
                  "total_grams": 50.0
                }
              ],
              "confidence": "high",
              "notes": "${"a".repeat(201)}"
            }
        """.trimIndent()

        val unitResult = MealVisionAnalyzer(client = FakeLlmClient { LlmResponse(rawOutput = badUnit) })
            .analyze(MealAnalysisInput(text = "1 egg"))
        val notesResult = MealVisionAnalyzer(client = FakeLlmClient { LlmResponse(rawOutput = longNotes) })
            .analyze(MealAnalysisInput(text = "1 egg"))

        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(unitResult).error)
        assertIs<MealAiError.ContractViolation>(assertIs<MealAnalysisResult.Failure>(notesResult).error)
    }

    @Test
    fun usesSingleEnglishPromptTemplateParameterizedByLocaleWithEnglishFallback() = runTest {
        val validJson = """
            {
              "dish_name": "Яблоко",
              "components": [
                {
                  "name": "Яблоко",
                  "natural_unit": "piece",
                  "unit_count": 1.0,
                  "carbs_per_unit_g": 20.0,
                  "protein_per_unit_g": 0.5,
                  "fat_per_unit_g": 0.3,
                  "total_grams": 180.0
                }
              ],
              "confidence": "high",
              "notes": "Среднее яблоко."
            }
        """.trimIndent()
        val fake = FakeLlmClient { LlmResponse(rawOutput = validJson, finishReason = LlmFinishReason.STOP) }
        val analyzer = MealVisionAnalyzer(client = fake)

        analyzer.analyze(MealAnalysisInput(text = "1 medium apple", languageTag = "ru-RU"))
        analyzer.analyze(MealAnalysisInput(text = "1 medium apple", languageTag = "fr-FR"))

        val ruPrompt = (fake.requests[0].messages.first() as LlmMessage.System).content
        val fallbackPrompt = (fake.requests[1].messages.first() as LlmMessage.System).content

        assertTrue(ruPrompt.contains("Russian"))
        assertTrue(ruPrompt.contains("assumptions", ignoreCase = true))
        assertTrue(fallbackPrompt.contains("English"))
        assertEquals(ruPrompt.replace("Russian", "English"), fallbackPrompt)
    }

    @Test
    fun retriesOnValidationErrorWithFeedbackAndSucceedsOnSecondAttempt() = runTest {
        var callCount = 0
        val fake = FakeLlmClient {
            callCount++
            if (callCount == 1) {
                LlmResponse(rawOutput = "{invalid-json", finishReason = LlmFinishReason.STOP)
            } else {
                LlmResponse(
                    rawOutput = """
                        {
                          "dish_name": "Apple",
                          "components": [
                            {
                              "name": "Apple",
                              "natural_unit": "piece",
                              "unit_count": 1.0,
                              "carbs_per_unit_g": 25.0,
                              "protein_per_unit_g": 0.5,
                              "fat_per_unit_g": 0.3,
                              "total_grams": 180.0
                            }
                          ],
                          "confidence": "high",
                          "notes": "Medium apple."
                        }
                    """.trimIndent(),
                    finishReason = LlmFinishReason.STOP,
                )
            }
        }
        val analyzer = MealVisionAnalyzer(client = fake)

        val result = analyzer.analyze(MealAnalysisInput(text = "1 apple"))

        assertIs<MealAnalysisResult.Success>(result)
        assertEquals(2, fake.requests.size)
        val retryMessages = fake.requests[1].messages
        assertTrue(
            retryMessages.any { it is LlmMessage.User && (it.text?.contains("validation", ignoreCase = true) == true) },
            "Expected validation feedback message in retry request",
        )
    }

    @Test
    fun returnsRefusalAndTruncatedWithoutRetrying() = runTest {
        val refusalFake = FakeLlmClient { LlmResponse(rawOutput = "", finishReason = LlmFinishReason.REFUSAL) }
        val lengthFake = FakeLlmClient {
            LlmResponse(rawOutput = "{\"dish_name\":", finishReason = LlmFinishReason.LENGTH)
        }

        val refusalResult = MealVisionAnalyzer(client = refusalFake).analyze(MealAnalysisInput(text = "meal"))
        val lengthResult = MealVisionAnalyzer(client = lengthFake).analyze(MealAnalysisInput(text = "meal"))

        assertIs<MealAiError.Refusal>(assertIs<MealAnalysisResult.Failure>(refusalResult).error)
        assertIs<MealAiError.Truncated>(assertIs<MealAnalysisResult.Failure>(lengthResult).error)
        assertEquals(1, refusalFake.requests.size)
        assertEquals(1, lengthFake.requests.size)
    }

    @Test
    fun rejectsInsulinDosingAdviceInEnglishAndRussianOutputFields() = runTest {
        val englishDosing = """
            {
              "dish_name": "Pasta",
              "components": [
                {
                  "name": "Pasta",
                  "natural_unit": "g",
                  "unit_count": 100.0,
                  "carbs_per_unit_g": 0.3,
                  "protein_per_unit_g": 0.05,
                  "fat_per_unit_g": 0.01,
                  "total_grams": 100.0
                }
              ],
              "confidence": "medium",
              "notes": "Take a 6 unit bolus of rapid insulin before eating."
            }
        """.trimIndent()
        val russianDosing = """
            {
              "dish_name": "Гречка",
              "components": [
                {
                  "name": "Гречка",
                  "natural_unit": "g",
                  "unit_count": 100.0,
                  "carbs_per_unit_g": 0.2,
                  "protein_per_unit_g": 0.034,
                  "fat_per_unit_g": 0.006,
                  "total_grams": 100.0
                }
              ],
              "confidence": "high",
              "notes": "Рекомендуется уколоть 4 ед инсулина за 15 минут до еды."
            }
        """.trimIndent()

        val enFake = FakeLlmClient { LlmResponse(rawOutput = englishDosing, finishReason = LlmFinishReason.STOP) }
        val ruFake = FakeLlmClient { LlmResponse(rawOutput = russianDosing, finishReason = LlmFinishReason.STOP) }

        val enResult = MealVisionAnalyzer(client = enFake)
            .analyze(MealAnalysisInput(text = "Pasta", languageTag = "en"))
        val ruResult = MealVisionAnalyzer(client = ruFake)
            .analyze(MealAnalysisInput(text = "Buckwheat", languageTag = "ru"))

        assertIs<MealAiError.DosingAdviceRejected>(assertIs<MealAnalysisResult.Failure>(enResult).error)
        assertIs<MealAiError.DosingAdviceRejected>(assertIs<MealAnalysisResult.Failure>(ruResult).error)
        assertEquals(3, enFake.requests.size)
        assertEquals(3, ruFake.requests.size)
    }

    @Test
    fun executesAllowlistedToolAndStreamsEventsInOrder() = runTest {
        val toolCall = LlmToolCall(
            id = "call_1",
            name = "lookup_food_defaults",
            argumentsJson = """{"query":"egg"}""",
        )
        val fake = buildToolStreamFake(toolCall, boiledEggJson())
        val registry = MealToolRegistry.forFoodDefaults(fixtureFoodSource)

        val events = MealVisionAnalyzer(client = fake, toolRegistry = registry)
            .analyzeStream(MealAnalysisInput(text = "1 boiled egg"))
            .toList()

        assertIs<MealAnalysisEvent.ToolStart>(events[0])
        val toolResultEvent = assertIs<MealAnalysisEvent.ToolResult>(events[1])
        assertEquals(false, toolResultEvent.isError)
        assertIs<MealAnalysisEvent.Delta>(events[2])
        assertIs<MealAnalysisEvent.Delta>(events[3])
        val completed = assertIs<MealAnalysisEvent.Completed>(events[4])
        val success = assertIs<MealAnalysisResult.Success>(completed.result)
        assertEquals(240, success.metadata.inputTokens)
        assertEquals(80, success.metadata.outputTokens)
        assertEquals(40L, success.metadata.latencyMs)
    }

    @Test
    fun responseAndToolSchemasUseOnlyStrictModeSafeKeywordsAndCanonicalUnits() {
        val forbiddenKeywords = listOf(
            "\"minLength\"",
            "\"maxLength\"",
            "\"minItems\"",
            "\"maxItems\"",
            "\"minimum\"",
            "\"maximum\"",
            "\"exclusiveMinimum\"",
        )
        val responseSchema = MealDraftValidator.responseSchema.jsonSchema
        val schemas = listOf(responseSchema) +
            MealToolRegistry.forFoodDefaults(fixtureFoodSource).definitions.map { it.parametersJsonSchema }

        for (schema in schemas) {
            for (keyword in forbiddenKeywords) {
                assertTrue(
                    !schema.contains(keyword),
                    "Strict-mode JSON Schema must not contain $keyword: $schema",
                )
            }
        }
        assertTrue(
            responseSchema.contains(
                "\"enum\": [\"g\", \"ml\", \"tsp\", \"tbsp\", \"cup\", \"piece\", \"slice\", \"bowl\"]",
            ),
        )
        assertTrue(responseSchema.contains("assumptions", ignoreCase = true))
    }

    @Test
    fun rejectsInsulinDosingAdviceInDishNameAndComponentName() = runTest {
        val dosingInDishName = """
            {
              "dish_name": "Pasta (inject 5 units insulin)",
              "components": [
                {
                  "name": "Pasta",
                  "natural_unit": "g",
                  "unit_count": 100.0,
                  "carbs_per_unit_g": 0.3,
                  "protein_per_unit_g": 0.05,
                  "fat_per_unit_g": 0.01,
                  "total_grams": 100.0
                }
              ],
              "confidence": "medium",
              "notes": "Standard portion."
            }
        """.trimIndent()
        val dosingInComponentName = """
            {
              "dish_name": "Завтрак",
              "components": [
                {
                  "name": "Каша (болюс 3 ед)",
                  "natural_unit": "g",
                  "unit_count": 100.0,
                  "carbs_per_unit_g": 0.12,
                  "protein_per_unit_g": 0.025,
                  "fat_per_unit_g": 0.015,
                  "total_grams": 100.0
                }
              ],
              "confidence": "high",
              "notes": "Обычная порция."
            }
        """.trimIndent()

        val dishFake = FakeLlmClient { LlmResponse(rawOutput = dosingInDishName, finishReason = LlmFinishReason.STOP) }
        val compFake = FakeLlmClient {
            LlmResponse(rawOutput = dosingInComponentName, finishReason = LlmFinishReason.STOP)
        }

        val dishResult = MealVisionAnalyzer(client = dishFake)
            .analyze(MealAnalysisInput(text = "Pasta", languageTag = "en"))
        val compResult = MealVisionAnalyzer(client = compFake)
            .analyze(MealAnalysisInput(text = "Porridge", languageTag = "ru"))

        assertIs<MealAiError.DosingAdviceRejected>(assertIs<MealAnalysisResult.Failure>(dishResult).error)
        assertIs<MealAiError.DosingAdviceRejected>(assertIs<MealAnalysisResult.Failure>(compResult).error)
    }

    @Test
    fun inputTextAccepts2000CharsAndRejects2001Chars() {
        assertEquals(2000, MealAnalysisInput.MAX_TEXT_LENGTH)
        val atBoundary = MealAnalysisInput(text = "a".repeat(MealAnalysisInput.MAX_TEXT_LENGTH))
        assertEquals(2000, atBoundary.text?.length)

        val ex = kotlin.test.assertFailsWith<IllegalArgumentException> {
            MealAnalysisInput(text = "a".repeat(MealAnalysisInput.MAX_TEXT_LENGTH + 1))
        }
        assertTrue(ex.message?.contains("2000") == true)
    }

    @Test
    fun callBudgetStopsAt8AttemptsWhenClientKeepsCallingTools() = runTest {
        val fake = FakeLlmClient {
            LlmResponse(
                rawOutput = "",
                finishReason = LlmFinishReason.TOOL_CALLS,
                toolCalls = listOf(
                    LlmToolCall(id = "c1", name = "lookup_food_defaults", argumentsJson = """{"query":"egg"}"""),
                ),
                attempts = 1,
            )
        }
        val analyzer = MealVisionAnalyzer(
            client = fake,
            toolRegistry = MealToolRegistry.forFoodDefaults(fixtureFoodSource),
            maxToolRounds = 20,
        )

        val result = analyzer.analyze(MealAnalysisInput(text = "egg"))

        assertIs<MealAiError.CallBudgetExceeded>(assertIs<MealAnalysisResult.Failure>(result).error)
        assertEquals(MealVisionAnalyzer.MAX_CALL_BUDGET, fake.requests.size)
        assertEquals(8, fake.requests.size)
        assertEquals(listOf(8, 7, 6, 5, 4, 3, 2, 1), fake.requests.map { it.maxAttempts })
    }

    @Test
    fun callBudgetCountsMultiAttemptTurnsAndTransportFailuresUpTo8() = runTest {
        var totalAttempts = 0
        val fake = FakeLlmClient { req ->
            val used = minOf(3, req.maxAttempts ?: 3)
            totalAttempts += used
            if (totalAttempts >= 8) {
                throw LlmTransportException(statusCode = 429, message = "Rate limited", attempts = used)
            }
            LlmResponse(
                rawOutput = "",
                finishReason = LlmFinishReason.TOOL_CALLS,
                toolCalls = listOf(
                    LlmToolCall(id = "c1", name = "lookup_food_defaults", argumentsJson = """{"query":"egg"}"""),
                ),
                attempts = used,
            )
        }
        val analyzer = MealVisionAnalyzer(
            client = fake,
            toolRegistry = MealToolRegistry.forFoodDefaults(fixtureFoodSource),
            maxToolRounds = 10,
        )

        val result = analyzer.analyze(MealAnalysisInput(text = "egg"))

        assertIs<MealAiError.CallBudgetExceeded>(assertIs<MealAnalysisResult.Failure>(result).error)
        assertEquals(8, totalAttempts)
        assertEquals(listOf(8, 5, 2), fake.requests.map { it.maxAttempts })
    }

    @Test
    fun stopsWhenMaxToolRoundsExceeded() = runTest {
        val fake = FakeLlmClient {
            LlmResponse(
                rawOutput = "",
                finishReason = LlmFinishReason.TOOL_CALLS,
                toolCalls = listOf(
                    LlmToolCall(id = "c1", name = "lookup_food_defaults", argumentsJson = """{"query":"egg"}"""),
                ),
            )
        }
        val analyzer = MealVisionAnalyzer(
            client = fake,
            toolRegistry = MealToolRegistry.forFoodDefaults(fixtureFoodSource),
        )

        val result = analyzer.analyze(MealAnalysisInput(text = "egg"))

        val failure = assertIs<MealAnalysisResult.Failure>(result)
        assertIs<MealAiError.ToolLoopLimitExceeded>(failure.error)
        assertEquals(MealVisionAnalyzer.MAX_TOOL_ROUNDS + 1, fake.requests.size)
    }

    private fun buildToolStreamFake(toolCall: LlmToolCall, finalJson: String): FakeLlmClient {
        var step = 0
        return FakeLlmClient(
            streamResponder = {
                step++
                if (step == 1) {
                    listOf(
                        LlmStreamEvent.ToolStart(toolCall.id, toolCall.name, toolCall.argumentsJson),
                        LlmStreamEvent.Done(
                            LlmResponse(
                                rawOutput = "",
                                finishReason = LlmFinishReason.TOOL_CALLS,
                                toolCalls = listOf(toolCall),
                                usage = LlmUsage(inputTokens = 100, outputTokens = 20),
                                model = "test-model",
                                latencyMs = 15L,
                            ),
                        ),
                    )
                } else {
                    listOf(
                        LlmStreamEvent.Delta(finalJson.take(20)),
                        LlmStreamEvent.Delta(finalJson.drop(20)),
                        LlmStreamEvent.Done(
                            LlmResponse(
                                rawOutput = finalJson,
                                finishReason = LlmFinishReason.STOP,
                                usage = LlmUsage(inputTokens = 140, outputTokens = 60),
                                model = "test-model",
                                latencyMs = 25L,
                            ),
                        ),
                    )
                }
            },
        ) { error("stream() should be used") }
    }

    private fun boiledEggJson(): String = """
        {
          "dish_name": "Boiled egg",
          "components": [
            {
              "name": "Boiled egg",
              "natural_unit": "piece",
              "unit_count": 1.0,
              "carbs_per_unit_g": 0.36,
              "protein_per_unit_g": 6.3,
              "fat_per_unit_g": 4.8,
              "total_grams": 50.0
            }
          ],
          "confidence": "high",
          "notes": "Used reference egg defaults."
        }
    """.trimIndent()
}
