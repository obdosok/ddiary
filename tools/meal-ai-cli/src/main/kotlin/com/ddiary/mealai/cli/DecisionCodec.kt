package com.ddiary.mealai.cli

import kotlinx.serialization.json.JsonObject

/** Encodes the provider-neutral questions into one provider's request body and decodes its answers. */
internal interface DecisionCodec {
    fun encode(input: DecisionInput, questions: List<DecisionQuestion>): JsonObject

    /** Throws [DecisionDecodeException] on a body that does not match the documented shape. */
    fun decode(body: String, questions: List<DecisionQuestion>): DecisionAnswers
}
