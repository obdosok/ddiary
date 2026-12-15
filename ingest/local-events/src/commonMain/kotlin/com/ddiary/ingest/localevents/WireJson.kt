package com.ddiary.ingest.localevents

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object WireJson {
    fun fail(message: String): Nothing = throw WireFormatException(message)

    fun JsonObject.requireString(name: String): String {
        val primitive = primitiveOrNull(name) ?: fail("Missing required field")
        if (!primitive.isString) fail("Invalid string field")
        return primitive.content
    }

    fun JsonObject.optionalString(name: String): String? {
        val primitive = primitiveOrNull(name) ?: return null
        if (!primitive.isString) fail("Invalid string field")
        return primitive.content
    }

    fun JsonObject.requireLong(name: String): Long {
        val primitive = primitiveOrNull(name) ?: fail("Missing required field")
        if (primitive.isString) fail("Invalid integer field")
        return primitive.content.toLongOrNull() ?: fail("Invalid integer field")
    }

    fun JsonObject.requireNonNegativeLong(name: String): Long {
        val value = requireLong(name)
        if (value < 0L) fail("Invalid negative value")
        return value
    }

    fun JsonObject.requireDouble(name: String): Double =
        optionalDouble(name) ?: fail("Missing required field")

    fun JsonObject.optionalDouble(name: String): Double? {
        val primitive = primitiveOrNull(name) ?: return null
        if (primitive.isString) fail("Invalid number field")
        val value = primitive.content.toDoubleOrNull() ?: fail("Invalid number field")
        if (!value.isFinite()) fail("Invalid number field")
        return value
    }

    fun JsonObject.requireBoolean(name: String): Boolean =
        optionalBoolean(name) ?: fail("Invalid boolean field")

    fun JsonObject.optionalBoolean(name: String): Boolean? {
        val primitive = primitiveOrNull(name) ?: return null
        if (primitive.isString) fail("Invalid boolean field")
        return when (primitive.content) {
            "true" -> true
            "false" -> false
            else -> fail("Invalid boolean field")
        }
    }

    private fun JsonObject.primitiveOrNull(name: String): JsonPrimitive? {
        val element = this[name]
        return if (element == null || element is JsonNull) {
            null
        } else {
            element as? JsonPrimitive ?: fail("Invalid field type")
        }
    }
}
