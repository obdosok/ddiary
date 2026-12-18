package com.ddiary.mealai.cli

import com.ddiary.llm.LlmImage
import com.ddiary.mealai.cli.DecisionJson.arr
import com.ddiary.mealai.cli.DecisionJson.asObject
import com.ddiary.mealai.cli.DecisionJson.expect
import com.ddiary.mealai.cli.DecisionJson.obj
import com.ddiary.mealai.cli.DecisionJson.optionalLong
import com.ddiary.mealai.cli.DecisionJson.orFail
import com.ddiary.mealai.cli.DecisionJson.probability
import com.ddiary.mealai.cli.DecisionJson.str
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.Base64

/**
 * `POST /v1/decisions` wire format of the OpenAI decision endpoint, from the official reference
 * (https://developers.openai.com/api/reference/resources/decisions/methods/create, read 2026-12-18).
 */
internal object OpenAiDecisionCodec : DecisionCodec {
    const val URL: String = "https://api.openai.com/v1/decisions"
    const val MODEL: String = "gpt-6-luna"

    override fun encode(input: DecisionInput, questions: List<DecisionQuestion>): JsonObject = buildJsonObject {
        put("model", MODEL)
        put("input", encodeInput(input))
        put("questions", JsonArray(questions.map(::encodeQuestion)))
    }

    private fun encodeInput(input: DecisionInput): JsonElement {
        val image = input.image ?: return JsonPrimitive(input.text.orEmpty())
        return buildJsonArray {
            add(
                buildJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        input.text?.takeIf { it.isNotBlank() }?.let { text ->
                            add(buildJsonObject { put("type", "input_text"); put("text", text) })
                        }
                        add(
                            buildJsonObject {
                                put("type", "input_image")
                                put("image_url", dataUrl(image))
                                put("detail", "low")
                            },
                        )
                    }
                },
            )
        }
    }

    private fun dataUrl(image: LlmImage): String =
        "data:${image.mimeType};base64,${Base64.getEncoder().encodeToString(image.bytes)}"

    private fun encodeQuestion(question: DecisionQuestion): JsonObject = buildJsonObject {
        when (question) {
            is DecisionQuestion.YesNo -> put("type", "predicate")
            is DecisionQuestion.Choice -> put("type", "choice")
            is DecisionQuestion.Score -> put("type", "score")
        }
        put("name", question.name)
        put("instructions", question.instructions)
        when (question) {
            is DecisionQuestion.YesNo -> Unit
            is DecisionQuestion.Choice -> putJsonArray("choices") {
                question.options.forEach { (value, description) ->
                    add(buildJsonObject { put("value", value); put("description", description) })
                }
            }
            is DecisionQuestion.Score -> putJsonArray("levels") {
                question.levels.forEach { (label, description) ->
                    add(buildJsonObject { put("label", label); put("description", description) })
                }
            }
        }
    }

    override fun decode(body: String, questions: List<DecisionQuestion>): DecisionAnswers {
        val root = DecisionJson.parseRoot(body)
        val answers = root.arr("answers")
        expect(answers.size == questions.size, "expected ${questions.size} answers, got ${answers.size}")
        val decoded = questions.zip(answers).associate { (question, element) ->
            question.name to decodeAnswer(question, asObject(element, "answer"))
        }
        val tokens = (root["usage"] as? JsonObject)?.optionalLong("input_tokens")
        return DecisionAnswers(decoded, tokens)
    }

    private fun decodeAnswer(question: DecisionQuestion, answer: JsonObject): DecisionAnswer {
        val type = answer.str("type")
        expect(answer.str("name") == question.name, "answer out of order for ${question.name}")
        return when {
            type == "refusal" -> DecisionAnswer.Refusal
            question is DecisionQuestion.YesNo && type == "predicate" ->
                DecisionAnswer.YesNo(answer.probability("probability"))
            question is DecisionQuestion.Choice && type == "choice" ->
                DecisionAnswer.Options(
                    definedOption(question, answer.str("choice")),
                    optionProbabilities(question, answer.arr("probabilities"), "value"),
                )
            question is DecisionQuestion.Score && type == "score" -> {
                val probabilities = optionProbabilities(question, answer.arr("probabilities"), "label")
                val top = probabilities.maxByOrNull { it.value }?.key.orFail("no score probabilities")
                DecisionAnswer.Options(top, probabilities)
            }
            else -> unexpectedType(question)
        }
    }

    private fun unexpectedType(question: DecisionQuestion): DecisionAnswer {
        throw DecisionDecodeException("unexpected answer type for ${question.name}")
    }

    private fun optionProbabilities(
        question: DecisionQuestion,
        items: JsonArray,
        keyField: String,
    ): Map<String, Double> =
        items.associate { item ->
            val entry = asObject(item, "probability entry")
            definedOption(question, entry.str(keyField)) to entry.probability("probability")
        }
}
