package com.ddiary.mealai.cli

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Strict accessors over a decoded provider body: a missing or mistyped field is a decode failure. */
internal object DecisionJson {
    fun parseRoot(body: String): JsonObject {
        val element = try {
            Json.parseToJsonElement(body)
        } catch (e: SerializationException) {
            throw DecisionDecodeException("body is not JSON (${e::class.simpleName})")
        }
        return asObject(element, "body")
    }

    fun <T : Any> T?.orFail(message: String): T {
        if (this == null) throw DecisionDecodeException(message)
        return this
    }

    fun expect(condition: Boolean, message: String) {
        if (!condition) throw DecisionDecodeException(message)
    }

    fun asObject(element: JsonElement?, what: String): JsonObject =
        (element as? JsonObject).orFail("$what is not an object")

    fun JsonObject.obj(key: String): JsonObject = asObject(this[key], key)

    fun JsonObject.arr(key: String): JsonArray =
        (this[key] as? JsonArray).orFail("$key is not an array")

    fun JsonObject.str(key: String): String {
        val primitive = this[key] as? JsonPrimitive
        return primitive?.takeIf { it.isString }?.content.orFail("$key is not a string")
    }

    fun JsonObject.number(key: String): Double {
        val primitive = this[key] as? JsonPrimitive
        return primitive?.takeIf { !it.isString }?.doubleOrNull.orFail("$key is not a number")
    }

    fun JsonObject.probability(key: String): Double =
        number(key).also { expect(it in 0.0..1.0, "$key is not a probability") }

    /** The optional input-token count of a `usage` object; absent or mistyped means "not reported". */
    fun JsonObject.optionalLong(key: String): Long? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull
}
