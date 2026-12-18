package com.ddiary.mealai.cli

import com.ddiary.llm.LlmImage
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Shared bodies of the decision tests: small question lists and the documented answer shapes. */
internal object DecisionFixtures {
    val miniQuestions: List<DecisionQuestion> = listOf(
        DecisionQuestion.YesNo("is_food", "Is it food?", "Food.", "Not food."),
        DecisionQuestion.Choice("kind", "What kind?", listOf("plate" to "A dish.", "package" to "A package.")),
        DecisionQuestion.Score("items", "How many?", listOf("one" to "One item.", "many" to "Many items.")),
    )

    val image = LlmImage(byteArrayOf(1, 2, 3), "image/jpeg")
    const val IMAGE_BASE64 = "AQID"

    fun json(text: String): JsonElement = Json.parseToJsonElement(text)

    const val OPENAI_ANSWERS = """{"model":"gpt-6-luna","answers":[
        {"type":"predicate","name":"is_food","probability":0.93},
        {"type":"choice","name":"kind","choice":"plate","confidence":0.8,
         "probabilities":[{"value":"plate","probability":0.8},{"value":"package","probability":0.2}]},
        {"type":"score","name":"items","score":0,"confidence":0.7,
         "probabilities":[{"label":"one","probability":0.7,"value":0},{"label":"many","probability":0.3,"value":1}]}
        ],"usage":{"input_tokens":321,"output_tokens":4,"total_tokens":325,"extra":{}}}"""

    const val GEMINI_ANSWERS = """{"answers":{
        "is_food":{"type":"noul","noul":0.93,"confidence":0.9},
        "kind":{"type":"choice","choice":"plate","probabilities":{"plate":0.8,"package":0.2},"confidence":0.8},
        "items":{"type":"score","score":1,"legend":{"0":"One item.","1":"Many items."},
                 "probabilities":{"0":0.3,"1":0.7},"confidence":0.7}},
        "usage":{"total_input_tokens":210,"input_tokens_by_modality":[{"modality":"text","tokens":210}],
                 "total_output_tokens":0,"total_tokens":210}}"""
}
