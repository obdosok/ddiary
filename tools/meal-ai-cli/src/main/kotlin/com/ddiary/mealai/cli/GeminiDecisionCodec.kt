package com.ddiary.mealai.cli

import com.ddiary.llm.LlmImage
import com.ddiary.mealai.cli.DecisionJson.expect
import com.ddiary.mealai.cli.DecisionJson.number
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
import java.util.Base64

/**
 * `POST /v1beta/decisions` wire format of the Gemini decision endpoint
 * (https://aistudio.google.com/docs/decisions-api, read 2026-12-18).
 */
internal object GeminiDecisionCodec : DecisionCodec {
    const val URL: String = "https://generativelanguage.googleapis.com/v1beta/decisions"
    const val MODEL: String = "gemini-decision-2"

    override fun encode(input: DecisionInput, questions: List<DecisionQuestion>): JsonObject = buildJsonObject {
        put("model", MODEL)
        put("input", encodeInput(input))
        put("questions", JsonObject(questions.associate { it.name to encodeQuestion(it) }))
    }

    private fun encodeInput(input: DecisionInput): JsonElement {
        val image = input.image ?: return JsonPrimitive(input.text.orEmpty())
        return buildJsonArray {
            input.text?.takeIf { it.isNotBlank() }?.let { text ->
                add(buildJsonObject { put("type", "text"); put("text", text) })
            }
            add(imageBlock(image))
        }
    }

    private fun imageBlock(image: LlmImage): JsonObject = buildJsonObject {
        put("type", "image")
        put("data", Base64.getEncoder().encodeToString(image.bytes))
        put("mime_type", image.mimeType)
        put("resolution", "low")
    }

    private fun encodeQuestion(question: DecisionQuestion): JsonObject = buildJsonObject {
        when (question) {
            is DecisionQuestion.YesNo -> put("type", "noul")
            is DecisionQuestion.Choice -> put("type", "choice")
            is DecisionQuestion.Score -> put("type", "score")
        }
        put("instructions", question.instructions)
        when (question) {
            is DecisionQuestion.YesNo -> put(
                "criteria",
                buildJsonObject {
                    put("true_description", question.yesDescription)
                    put("false_description", question.noDescription)
                },
            )
            is DecisionQuestion.Choice -> put(
                "criteria",
                JsonObject(question.options.associate { (value, description) -> value to JsonPrimitive(description) }),
            )
            is DecisionQuestion.Score -> put(
                "criteria",
                JsonArray(question.levels.map { JsonPrimitive(it.second) }),
            )
        }
    }

    override fun decode(body: String, questions: List<DecisionQuestion>): DecisionAnswers {
        val root = DecisionJson.parseRoot(body)
        val answers = root.obj("answers")
        val decoded = questions.associate { it.name to decodeAnswer(it, answers.obj(it.name)) }
        val tokens = (root["usage"] as? JsonObject)?.optionalLong("total_input_tokens")
        return DecisionAnswers(decoded, tokens)
    }

    private fun decodeAnswer(question: DecisionQuestion, answer: JsonObject): DecisionAnswer {
        val type = answer.str("type")
        return when {
            question is DecisionQuestion.YesNo && type == "noul" -> DecisionAnswer.YesNo(answer.probability("noul"))
            question is DecisionQuestion.Choice && type == "choice" ->
                DecisionAnswer.Options(
                    definedOption(question, answer.str("choice")),
                    probabilities(answer.obj("probabilities")) { definedOption(question, it) },
                )
            question is DecisionQuestion.Score && type == "score" -> decodeScore(question, answer)
            else -> unexpectedType(question)
        }
    }

    private fun unexpectedType(question: DecisionQuestion): DecisionAnswer {
        throw DecisionDecodeException("unexpected answer type for ${question.name}")
    }

    private fun decodeScore(question: DecisionQuestion.Score, answer: JsonObject): DecisionAnswer {
        val labels = question.levels.map { it.first }
        val label = { index: String -> labels.getOrNull(index.toIntOrNull() ?: -1).orFail("bad score index") }
        // `score` is an expected level index (e.g. 1.97), not a level: the top level is the probabilities' argmax.
        if ("score" in answer) expect(answer.number("score").isFinite(), "score is not finite")
        val distribution = probabilities(answer.obj("probabilities"), label)
        val top = distribution.maxByOrNull { it.value }?.key.orFail("no score probabilities")
        return DecisionAnswer.Options(top, distribution)
    }

    private fun probabilities(items: JsonObject, key: (String) -> String): Map<String, Double> =
        items.keys.associate { name -> key(name) to items.probability(name) }
}
