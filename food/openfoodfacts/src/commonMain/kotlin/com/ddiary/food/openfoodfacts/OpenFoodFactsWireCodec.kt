package com.ddiary.food.openfoodfacts

import com.ddiary.diary.RawFoodProduct
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal const val OFF_PROVIDER = "Open Food Facts"
internal const val OFF_FIELDS = "product_name,brands,nutriments,serving_quantity"

internal class MalformedProductException(message: String) : Exception(message)

/** Strict boundary parsing of the Open Food Facts v2 product body; the provider's energy value is never read. */
internal object OpenFoodFactsWireCodec {
    /** Returns `null` when the provider says the product does not exist. */
    fun decode(body: String): RawFoodProduct? {
        val root = try {
            Json.parseToJsonElement(body)
        } catch (_: SerializationException) {
            malformed("Body is not JSON")
        }
        val obj = root as? JsonObject ?: malformed("Body is not an object")
        if (obj["status"].asNumber() == 0.0) return null
        val product = obj["product"]
        if (product == null || product is JsonNull) malformed("Product missing")
        val fields = product as? JsonObject ?: malformed("Product is not an object")
        val nutriments = when (val n = fields["nutriments"]) {
            null, is JsonNull -> JsonObject(emptyMap())
            is JsonObject -> n
            else -> malformed("Nutriments is not an object")
        }
        return RawFoodProduct(
            name = fields.text("product_name"),
            brand = fields.text("brands")?.substringBefore(',')?.ifBlank { null },
            carbsGrams = nutriments.macro("carbohydrates_100g"),
            proteinGrams = nutriments.macro("proteins_100g"),
            fatGrams = nutriments.macro("fat_100g"),
            servingSizeGrams = fields.optionalNumber("serving_quantity"),
            provider = OFF_PROVIDER,
            // Sugars never block a product: a value that is not a number is unknown, not a malformed body (T04.60).
            sugarsGrams = nutriments["sugars_100g"].asNumber(),
        )
    }

    private fun malformed(message: String): Nothing = throw MalformedProductException(message)

    /** Absent or null is missing; a present value that is not a JSON string is a malformed body. */
    private fun JsonObject.text(key: String): String? {
        val element = this[key]
        if (element == null || element is JsonNull) return null
        val primitive = element as? JsonPrimitive
        return if (primitive != null && primitive.isString) primitive.content else malformed("$key is not a string")
    }

    /** Like [macro], but the provider also sends an empty string for an unknown serving, which is missing. */
    private fun JsonObject.optionalNumber(key: String): Double? {
        val element = this[key]
        if ((element as? JsonPrimitive)?.takeIf { it.isString }?.content?.isBlank() == true) return null
        return macro(key)
    }

    /** Absent or null is a missing value; a present value that is not a number is a malformed body. */
    private fun JsonObject.macro(key: String): Double? {
        val element = this[key]
        if (element == null || element is JsonNull) return null
        return element.asNumber() ?: malformed("Macro is not a number")
    }

    /** Accepts JSON numbers and numeric strings (the provider sends both); "NaN" and "Infinity" parse as non-finite. */
    private fun JsonElement?.asNumber(): Double? =
        (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toDoubleOrNull()
}
