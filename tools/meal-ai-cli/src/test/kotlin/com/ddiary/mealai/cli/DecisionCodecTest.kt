package com.ddiary.mealai.cli

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DecisionCodecTest {
    private val questions = DecisionFixtures.miniQuestions
    private val text = DecisionInput("A plate of rice", null)
    private val withImage = DecisionInput("A plate of rice", DecisionFixtures.image)

    private val plateKind = DecisionAnswer.Options("plate", mapOf("plate" to 0.8, "package" to 0.2))

    private val openAiQuestions = """[
        {"type":"predicate","name":"is_food","instructions":"Is it food?"},
        {"type":"choice","name":"kind","instructions":"What kind?",
         "choices":[{"value":"plate","description":"A dish."},{"value":"package","description":"A package."}]},
        {"type":"score","name":"items","instructions":"How many?",
         "levels":[{"label":"one","description":"One item."},{"label":"many","description":"Many items."}]}]"""

    private val geminiQuestions = """{
        "is_food":{"type":"noul","instructions":"Is it food?",
                   "criteria":{"true_description":"Food.","false_description":"Not food."}},
        "kind":{"type":"choice","instructions":"What kind?","criteria":{"plate":"A dish.","package":"A package."}},
        "items":{"type":"score","instructions":"How many?","criteria":["One item.","Many items."]}}"""

    @Test
    fun openAiEncodesTextAndImageInputExactly() {
        val textBody = """{"model":"gpt-6-luna","input":"A plate of rice","questions":$openAiQuestions}"""
        assertEquals(DecisionFixtures.json(textBody), OpenAiDecisionCodec.encode(text, questions))

        val imageInput = """[{"role":"user","content":[{"type":"input_text","text":"A plate of rice"},
            {"type":"input_image","image_url":"data:image/jpeg;base64,${DecisionFixtures.IMAGE_BASE64}",
             "detail":"low"}]}]"""
        val imageBody = """{"model":"gpt-6-luna","input":$imageInput,"questions":$openAiQuestions}"""
        assertEquals(DecisionFixtures.json(imageBody), OpenAiDecisionCodec.encode(withImage, questions))
    }

    @Test
    fun geminiEncodesTextAndImageInputExactly() {
        val textBody = """{"model":"gemini-decision-2","input":"A plate of rice","questions":$geminiQuestions}"""
        assertEquals(DecisionFixtures.json(textBody), GeminiDecisionCodec.encode(text, questions))

        val imageInput = """[{"type":"text","text":"A plate of rice"},
            {"type":"image","data":"${DecisionFixtures.IMAGE_BASE64}","mime_type":"image/jpeg","resolution":"low"}]"""
        val imageBody = """{"model":"gemini-decision-2","input":$imageInput,"questions":$geminiQuestions}"""
        assertEquals(DecisionFixtures.json(imageBody), GeminiDecisionCodec.encode(withImage, questions))
    }

    @Test
    fun imageOnlyInputOmitsTheTextPart() {
        val imageOnly = DecisionInput(null, DecisionFixtures.image)
        val openAi = OpenAiDecisionCodec.encode(imageOnly, questions).toString()
        val gemini = GeminiDecisionCodec.encode(imageOnly, questions).toString()
        assertTrue(!openAi.contains("input_text"), openAi)
        assertTrue(!gemini.contains("\"type\":\"text\""), gemini)
    }

    @Test
    fun openAiDecodesEveryAnswerTypeAndUsage() {
        val decoded = OpenAiDecisionCodec.decode(DecisionFixtures.OPENAI_ANSWERS, questions)

        assertEquals(321L, decoded.inputTokens)
        assertEquals(DecisionAnswer.YesNo(0.93), decoded.byQuestion["is_food"])
        assertEquals(plateKind, decoded.byQuestion["kind"])
        assertEquals(DecisionAnswer.Options("one", mapOf("one" to 0.7, "many" to 0.3)), decoded.byQuestion["items"])
    }

    @Test
    fun openAiDecodesARefusalAndKeepsTheOtherAnswers() {
        val body = """{"answers":[{"type":"refusal","name":"is_food"},
            {"type":"choice","name":"kind","choice":"package","probabilities":[{"value":"package","probability":0.6}]},
            {"type":"refusal","name":"items"}]}"""

        val decoded = OpenAiDecisionCodec.decode(body, questions)

        assertEquals(DecisionAnswer.Refusal, decoded.byQuestion["is_food"])
        assertEquals("package", (decoded.byQuestion["kind"] as DecisionAnswer.Options).top)
        assertEquals(DecisionAnswer.Refusal, decoded.byQuestion["items"])
        assertEquals(null, decoded.inputTokens)
    }

    @Test
    fun geminiDecodesEveryAnswerTypeAndUsage() {
        val decoded = GeminiDecisionCodec.decode(DecisionFixtures.GEMINI_ANSWERS, questions)

        assertEquals(210L, decoded.inputTokens)
        assertEquals(DecisionAnswer.YesNo(0.93), decoded.byQuestion["is_food"])
        assertEquals(plateKind, decoded.byQuestion["kind"])
        assertEquals(DecisionAnswer.Options("many", mapOf("one" to 0.3, "many" to 0.7)), decoded.byQuestion["items"])
    }

    @Test
    fun geminiScoreTopLevelIsTheArgmaxNotTheExpectedIndex() {
        val threeLevels = listOf(
            DecisionQuestion.Score("items", "How many?", listOf("one" to "One.", "two" to "Two.", "three" to "Three.")),
        )
        val body = """{"answers":{"items":{"type":"score","score":1.97,
            "probabilities":{"0":0.01,"1":0.02,"2":0.97}}}}"""

        val decoded = GeminiDecisionCodec.decode(body, threeLevels)

        assertEquals(
            DecisionAnswer.Options("three", mapOf("one" to 0.01, "two" to 0.02, "three" to 0.97)),
            decoded.byQuestion["items"],
        )
    }

    @Test
    fun malformedBodiesAreDecodeFailures() {
        val bad = listOf(
            "not json",
            "[]",
            """{"answers":[]}""",
            """{"answers":[{"type":"predicate","name":"other","probability":0.5}]}""",
            DecisionFixtures.OPENAI_ANSWERS.replace("0.93", "1.5"),
            DecisionFixtures.OPENAI_ANSWERS.replace("\"predicate\"", "\"choice\""),
            DecisionFixtures.OPENAI_ANSWERS.replace("\"probability\":0.93", "\"probability\":\"high\""),
        )
        bad.forEach { body ->
            assertFailsWith<DecisionDecodeException>(body) { OpenAiDecisionCodec.decode(body, questions) }
        }

        val badGemini = listOf(
            """{"answers":{}}""",
            DecisionFixtures.GEMINI_ANSWERS.replace("\"noul\":0.93", "\"noul\":-0.1"),
            DecisionFixtures.GEMINI_ANSWERS.replace("\"type\":\"noul\"", "\"type\":\"choice\""),
        )
        badGemini.forEach { body ->
            assertFailsWith<DecisionDecodeException>(body) { GeminiDecisionCodec.decode(body, questions) }
        }
    }
}
